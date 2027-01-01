"""Builds app/src/main/assets/species.db from iNaturalist (and WoRMS for what lives in the sea). Re-run: python tools/build_species.py [--cache DIR]"""
import argparse, csv, hashlib, json, os, re, sqlite3, time, unicodedata, urllib.error, urllib.parse, urllib.request

API = "https://api.inaturalist.org/v1/"
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "species.db")
# Traits for "Am Bild suchen": columns of traits_de.csv and the letter each gets in species.traits
TRAITS = {"col": "c", "size": "s", "pat": "p", "wo": "o", "beak": "b", "legs": "l",
          "ears": "e", "tail": "t", "extra": "x", "body": "k", "skin": "h"}
GROUPS = {"s": "40151", "v": "3", "r": "26036", "a": "20978",
          # cnidarians, comb jellies, echinoderms, molluscs, crustaceans, horseshoe crabs, bristle worms, sea squirts,
          # sponges; collect() keeps only those of the sea
          "m": "47534,51508,47549,47115,85493,48309,47490,130868,48824"}
MINIMUM = {"s": 4000, "v": 9500, "r": 8000, "a": 4500, "m": 2000}
URCHINS = 47548
REGIONS = {c: {"place_id": p} for c, p in
           [("eu", 97391), ("as", 97395), ("af", 97392), ("na", 97394), ("sa", 97389), ("au", 97393)]}
# iNaturalist has no usable Antarctica place, so a bounding box south of 60 degrees
REGIONS["an"] = {"swlat": -90, "nelat": -60, "swlng": -180, "nelng": 180}
REGIONS["de"] = {"place_id": 7207}


def get(cache, name, url):
    path = cache and os.path.join(cache, name + ".json")
    if path and os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    for attempt in range(6):
        time.sleep(1.1)  # stay below 60 requests per minute
        try:
            request = urllib.request.Request(url if url.startswith("https:") else API + url, headers={"User-Agent": "species-dex-builder/0.1"})
            with urllib.request.urlopen(request, timeout=90) as response:
                data = json.loads(response.read().decode("utf-8"))
            break
        except (OSError, ValueError) as e:  # OSError covers URLError, timeouts, resets
            code = getattr(e, "code", None)
            if attempt == 5 or (code and code != 429 and code < 500):
                raise
            print("retry", name, e, flush=True)
            time.sleep(10 * 2 ** attempt)
    if path:
        with open(path + ".tmp", "w", encoding="utf-8") as f:
            json.dump(data, f)
        os.replace(path + ".tmp", path)
    return data


def query(cache, grp, region, max_pages=None):
    """All results for one group, worldwide (region None) or in one region, as {id: result}."""
    params = {"quality_grade": "research", "captive": "false", "locale": "de", "per_page": 500,
              "taxon_id": GROUPS[grp], **REGIONS.get(region, {})}
    found, page = {}, 1
    while True:
        data = get(cache, "%s_%s_p%d" % (grp, region or "world", page), 
                   "observations/species_counts?" + urllib.parse.urlencode({**params, "page": page}))
        found.update((r["taxon"]["id"], r) for r in data["results"])
        print(grp, region or "world", page, len(found), "/", data["total_results"], flush=True)
        if not data["results"] or page * 500 >= data["total_results"] or page == max_pages:
            break
        page += 1
    # guards against a paging cap or repeating pages; ties may shift a few between pages
    assert max_pages or len(found) >= 0.98 * data["total_results"], "pages repeat: %s %s" % (grp, region)
    return found


def families(cache, grp):
    """Taxon ids of all families in one group."""
    found, page = set(), 1
    while True:
        data = get(cache, "families_%s_p%d" % (grp, page), "taxa?" + urllib.parse.urlencode(
            {"rank": "family", "taxon_id": GROUPS[grp], "per_page": 200, "page": page}))
        found.update(t["id"] for t in data["results"])
        if not data["results"] or page * 200 >= data["total_results"]:
            return found
        page += 1


def by_family(taxa, families):
    """Keeps families together: the family of the first taxon comes first, the order within a family stays."""
    family = lambda t: next((a for a in t["ancestor_ids"] if a in families), t["id"])
    first = {}
    for t in taxa:
        first.setdefault(family(t), len(first))
    return sorted(taxa, key=lambda t: first[family(t)])


# ISO 3166 list comes from GBIF; where iNaturalist calls the country differently, the name to look for
ISO = "https://api.gbif.org/v1/enumeration/country"
ALIASES = {
    "AX": "Åland", "BO": "Bolivia", "BN": "Brunei", "CV": "Cape Verde", "CC": "Cocos Islands",
    "CD": "Democratic Republic of the Congo", "CG": "Republic of Congo", "FK": "Falkland Islands",
    "GM": "The Gambia", "VA": "Vatican City", "IR": "Iran", "KP": "North Korea", "KR": "South Korea",
    "LA": "Laos", "FM": "Federated States of Micronesia", "MD": "Moldova",
    "MP": "Commonwealth of the Northern Mariana Islands", "PS": "Palestine", "PN": "Pitcairn Islands",
    "RU": "Russia", "SH": "Saint Helena", "MF": "Saint Martin", "SX": "Sint Maarten", "SY": "Syria",
    "TW": "Taiwan", "TZ": "Tanzania", "TL": "East Timor", "GB": "United Kingdom", "US": "United States",
    "VE": "Venezuela", "VN": "Vietnam", "VG": "British Virgin Islands", "VI": "United States Virgin Islands",
}


def norm(name):
    name = unicodedata.normalize("NFKD", name.replace("&", " and ").replace("St.", "Saint"))
    return "".join(c for c in name.lower() if c.isalnum())


def places(cache):
    """{ISO code: iNaturalist place id}; only a country-level place with exactly the searched name counts."""
    found = {}
    for country in get(cache, "iso", ISO):
        code, name = country["iso2"], ALIASES.get(country["iso2"], country["title"])
        url = "places/autocomplete?" + urllib.parse.urlencode({"q": name, "per_page": 30})
        results = get(cache, "place_%s_%s" % (code, norm(name)), url)["results"]
        ids = [p["id"] for p in results if p.get("admin_level") == 0 and norm(p["name"]) == norm(name)]
        if code == "DE":
            assert ids == [REGIONS["de"]["place_id"]], ids
        if len(ids) == 1:
            found[code] = ids[0]
        else:
            print("no place for", code, name, ids,
                  [(p["id"], p["name"]) for p in results if p.get("admin_level") == 0], flush=True)
    assert len(set(found.values())) == len(found), "one place matched two countries"
    return found


def country_counts(cache):
    """{ISO code: {taxon id: observations}} for every country with data; Germany comes from the main queries."""
    counts = {}
    for code, place in places(cache).items():
        for name, groups in ("country", "svra"), ("water", "m"):  # apart, so older caches stay valid
            if code == "DE":
                continue
            params = {"quality_grade": "research", "captive": "false", "per_page": 500, "place_id": place,
                      "taxon_id": ",".join(GROUPS[g] for g in groups)}
            found, page = {}, 1
            while True:
                data = get(cache, "%s_%s_p%d" % (name, code, page),
                           "observations/species_counts?" + urllib.parse.urlencode({**params, "page": page}))
                found.update((r["taxon"]["id"], r["count"]) for r in data["results"])
                if not data["results"] or page * 500 >= data["total_results"]:
                    break
                page += 1
            assert len(found) >= 0.98 * data["total_results"], "pages repeat: " + code
            counts.setdefault(code, {}).update(found)
            print(name, code, len(found), flush=True)
    return counts


def credit(photo):
    """'© creator, licence', or None if the photo is not freely licensed."""
    code = photo.get("license_code")
    if not code or not photo.get("medium_url"):
        return None
    licence = "gemeinfrei" if code == "pd" else code.upper().replace("CC-", "CC ")
    text = photo.get("attribution") or ""
    match = (re.match(r"\(c\) (.*?), (?:some|all|no) rights reserved", text, re.S)
             or re.search(r"uploaded by (.+)", text))
    if not match:
        # only public-domain photos may go without a named creator
        return licence if code in ("cc0", "pd") else None
    creator = " ".join(match.group(1).split())
    if len(creator) > 60:
        creator = creator[:59].rstrip() + "…"
    return "© %s, %s" % (creator, licence)


def clean(name):
    """NFC with single plain spaces, so the app's search finds what is typed."""
    return " ".join(unicodedata.normalize("NFC", name).split())


def add_missing_photos(cache, rows):
    """Where the default photo is not free, takes the first free one from the taxon's other photos."""
    missing = [row[0] for row in rows if not row[6]]
    photos = {}
    for i in range(0, len(missing), 30):
        ids = ",".join(map(str, missing[i:i + 30]))
        data = get(cache, "taxa_" + hashlib.md5(ids.encode()).hexdigest(), "taxa/" + ids)
        for t in data["results"]:
            assert "taxon_photos" in t, "API no longer returns taxon_photos"
            for entry in t["taxon_photos"]:
                by = credit(entry["photo"])
                if by:
                    photos[t["id"]] = (entry["photo"]["medium_url"], by)
                    break
        print("photos", min(i + 30, len(missing)), "/", len(missing), "found", len(photos), flush=True)
    return [row[:6] + photos.get(row[0], row[6:]) for row in rows]


def usual(result, germany, europe):
    """Sea animals only if one can come across them without being a deep-sea diver."""
    taxon = result["taxon"]
    return (taxon["id"] in germany or europe.get(taxon["id"], {"count": 0})["count"] >= 5
            or result["count"] >= (50 if URCHINS in taxon["ancestor_ids"] else 500))


def habitats(cache, names):
    """{name: (lives in the sea or brackish water, lives in fresh water or on land)} according to WoRMS."""
    found = {}
    for i in range(0, len(names), 50):
        part = names[i:i + 50]
        url = ("https://www.marinespecies.org/rest/AphiaRecordsByNames?like=false&marine_only=false&"
               + urllib.parse.urlencode([("scientificnames[]", n) for n in part]))
        data = get(cache, "worms_" + hashlib.md5(url.encode()).hexdigest(), url)
        assert len(data) == len(part), "WoRMS no longer answers name by name"
        for name, records in zip(part, data):
            found[name] = (any(r["isMarine"] or r["isBrackish"] for r in records),
                           any(r["isFreshwater"] or r["isTerrestrial"] for r in records))
        print("sea", i + len(part), "/", len(names), flush=True)
    return found


def at_sea(cache, names):
    """Those of the species that live in the sea. WoRMS is slow, so it is asked species by species only for mixed or unclear genera."""
    genera = habitats(cache, sorted({n.split()[0] for n in names}))
    unclear = habitats(cache, sorted(n for n in names if genera[n.split()[0]] in ((True, True), (False, False))))
    return {n for n in names if unclear.get(n, genera[n.split()[0]])[0]}


def collect(cache, max_pages=None):
    rows, counts = [], {}  # counts: {region: {taxon id: observations}}
    for grp in GROUPS:
        world = query(cache, grp, None, max_pages)
        regions = {region: query(cache, grp, region, max_pages) for region in REGIONS}
        species = [r for r in world.values() if r["taxon"]["rank"] == "species"]
        if grp == "m":
            species = [r for r in species if usual(r, regions["de"], regions["eu"])]
            sea = at_sea(cache, [r["taxon"]["name"] for r in species])
            species = [r for r in species if r["taxon"]["name"] in sea]
        assert max_pages or len(species) >= MINIMUM[grp], "too few species in %s: %d" % (grp, len(species))
        for region, found in [("world", world), *regions.items()]:
            counts.setdefault("DE" if region == "de" else region, {}).update(
                (i, r["count"]) for i, r in found.items())
        german = regions.pop("de")
        species.sort(key=lambda r: (0, -german[r["taxon"]["id"]]["count"], r["taxon"]["id"])
                     if r["taxon"]["id"] in german else (1, -r["count"], r["taxon"]["id"]))
        for t in by_family([r["taxon"] for r in species], families(cache, grp)):
            name = next(clean(n) for n in (t.get("preferred_common_name"), t.get("english_common_name"), t["name"])
                        if n and n.strip())
            photo = t.get("default_photo") or {}
            by = credit(photo)
            rows.append((t["id"], len(rows) + 1, t["name"], name[0].upper() + name[1:], grp,
                         " ".join(c for c, ids in regions.items() if t["id"] in ids),
                         photo["medium_url"] if by else None, by))
    counts.update(country_counts(cache))
    ids = {row[0] for row in rows}
    table = sorted((region, i, n) for region, found in counts.items() for i, n in found.items() if i in ids and n > 0)
    return add_missing_photos(cache, rows), table


def write(path, rows, regions):
    if os.path.exists(path):
        os.remove(path)
    db = sqlite3.connect(path)
    db.execute("""CREATE TABLE species (
  id INTEGER PRIMARY KEY,
  nr INTEGER NOT NULL UNIQUE,
  sci TEXT NOT NULL,
  name TEXT NOT NULL,
  grp TEXT NOT NULL,
  continents TEXT NOT NULL,
  photo_url TEXT,
  photo_credit TEXT,
  traits TEXT
)""")
    db.executemany("INSERT INTO species VALUES (?,?,?,?,?,?,?,?,NULL)", rows)
    db.execute("""CREATE TABLE region (
  region TEXT NOT NULL,
  species_id INTEGER NOT NULL,
  count INTEGER NOT NULL,
  PRIMARY KEY (region, species_id)
) WITHOUT ROWID""")
    db.executemany("INSERT INTO region VALUES (?,?,?)", regions)
    db.commit()
    db.execute("VACUUM")
    db.close()


def add_traits(path):
    """Writes traits_de.csv into species.traits as tokens like "cN s2 bl": feature letter + value."""
    db = sqlite3.connect(path)
    with open(os.path.join(HERE, "traits_de.csv"), encoding="utf-8") as f:
        rows = [(" ".join(letter + v for column, letter in TRAITS.items() for v in row[column] if v != "-"), int(row["id"]))
                for row in csv.DictReader(f, delimiter=";")]
    db.executemany("UPDATE species SET traits = ? WHERE id = ?", rows)
    db.execute("UPDATE species SET traits = 'ow' WHERE grp = 'm'")
    db.commit()
    missing = db.execute("SELECT id, name FROM species JOIN region ON species_id = id "
                         "WHERE region = 'DE' AND traits IS NULL").fetchall()
    db.close()
    if missing:
        print("no traits, the filter will not find them:", missing, flush=True)


def add_profiles(path):
    """Writes profiles_de.txt into species.db: one text per species, in the line format the file explains."""
    db = sqlite3.connect(path)
    db.execute("DROP TABLE IF EXISTS profile")
    db.execute("CREATE TABLE profile (species_id INTEGER PRIMARY KEY, text TEXT NOT NULL)")
    german = dict(db.execute("SELECT name, id FROM species JOIN region ON species_id = id WHERE region = 'DE'"))
    with open(os.path.join(HERE, "profiles_de.txt"), encoding="utf-8") as f:
        entries = re.split(r"^# ", f.read(), flags=re.M)[1:]
    for entry in entries:
        head, *lines = entry.strip().split("\n")
        species, photo, name = head.split(" ", 2)
        url, credit = db.execute("SELECT photo_url, photo_credit FROM species WHERE id = ?", (species,)).fetchone()
        same = url and "/photos/%s/" % photo in url
        if not same:
            print("new photo, find the marks again:", name, flush=True)
        for i, line in enumerate(lines):
            if line.startswith("! "):  # the app opens that species, so it needs the id
                other, text = line[2:].split(" | ")
                lines[i] = "! %d | %s" % (german[other], text)
            elif line.startswith("+ ") and (not same or "-ND" in credit):  # width 0: whole photo; ND forbids cut-outs
                lines[i] = "+ 50 50 0 | " + line.split(" | ", 1)[1]
        db.execute("INSERT INTO profile VALUES (?, ?)", (species, "\n".join(lines)))
    db.commit()
    db.close()


def add_months(cache, path):
    """Writes how often each species was reported in Germany in each month, as twelve numbers."""
    counts = {}
    for month in range(12):
        page = 1
        while True:
            data = get(cache, "de_month%d_p%d" % (month + 1, page), "observations/species_counts?" + urllib.parse.urlencode(
                {"quality_grade": "research", "captive": "false", "per_page": 500, "page": page, "month": month + 1,
                 "taxon_id": ",".join(GROUPS.values()), **REGIONS["de"]}))
            for r in data["results"]:
                counts.setdefault(r["taxon"]["id"], [0] * 12)[month] = r["count"]
            if page * 500 >= data["total_results"]:
                break
            page += 1
        print("month", month + 1, len(counts), flush=True)
    db = sqlite3.connect(path)
    db.execute("DROP TABLE IF EXISTS months")
    db.execute("CREATE TABLE months (species_id INTEGER PRIMARY KEY, counts TEXT NOT NULL)")
    known = {i for i, in db.execute("SELECT id FROM species")}
    db.executemany("INSERT INTO months VALUES (?, ?)",
                   [(i, " ".join(map(str, c))) for i, c in sorted(counts.items()) if i in known])
    db.commit()
    db.close()


def check(path):
    db = sqlite3.connect(path)
    one = lambda sql, *args: db.execute(sql, args).fetchone()
    counts = dict(db.execute("SELECT grp, COUNT(*) FROM species GROUP BY grp"))
    assert all(counts.get(g, 0) >= MINIMUM[g] for g in GROUPS), counts
    total = sum(counts.values())
    assert one("SELECT MIN(nr), MAX(nr), COUNT(DISTINCT nr) FROM species") == (1, total, total)
    order = [r[0] for r in db.execute("SELECT grp FROM species ORDER BY nr")]
    assert order == sorted(order, key="svram".index)
    german = [r[0] for r in db.execute("SELECT sci FROM species JOIN region ON species_id = id WHERE region = 'DE' ORDER BY nr")]
    assert german[0] == "Sciurus vulgaris", german[0]
    for a, b in [("Passer domesticus", "Passer montanus"), ("Parus major", "Cyanistes caeruleus")]:  # families together
        assert german.index(b) == german.index(a) + 1, (a, b)
    for sci, grp, name in [("Vulpes vulpes", "s", "Rotfuchs"), ("Alcedo atthis", "v", "Eisvogel"),
                           ("Salamandra salamandra", "a", "Feuersalamander"),
                           ("Aurelia aurita", "m", "Ohrenqualle"), ("Mytilus edulis", "m", "Miesmuschel")]:
        row = one("SELECT grp, name, continents FROM species WHERE sci=?", sci)
        assert row and row[0] == grp and name in row[1] and "eu" in row[2].split(), (sci, row)
    assert not one("SELECT 1 FROM species WHERE sci IN ('Helix pomatia', 'Armadillidium vulgare')"), "land animals"
    assert one("SELECT COUNT(*) FROM species WHERE (photo_url IS NULL) != (photo_credit IS NULL) "
               "OR photo_credit = ''") == (0,)
    assert one("SELECT photo_url FROM species WHERE sci='Vulpes vulpes'")[0]
    unclean = [n for n, in db.execute("SELECT name FROM species") if n != clean(n)]
    assert not unclean, unclean
    assert "an" in one("SELECT continents FROM species WHERE sci='Aptenodytes forsteri'")[0].split()
    have = {r for r, in db.execute("SELECT DISTINCT region FROM region")}
    assert have >= {"DE", "ES", "AT", "KE", "world", "eu", "as", "af", "na", "sa", "au", "an"}, have
    assert one("SELECT COUNT(*) FROM region WHERE species_id NOT IN (SELECT id FROM species) OR count < 1") == (0,)
    de = one("SELECT COUNT(*) FROM region WHERE region='DE'")[0]
    assert 900 <= de <= 1200, de
    where = lambda sci: {r for r, in db.execute(
        "SELECT region FROM region JOIN species ON id = species_id WHERE sci = ?", (sci,))}
    assert {"DE", "ES", "eu", "world"} <= where("Vulpes vulpes")
    assert "KE" in where("Loxodonta africana") and "DE" not in where("Loxodonta africana")
    assert one("SELECT COUNT(*) FROM profile")[0] >= 120
    assert one("SELECT COUNT(*) FROM months JOIN region USING (species_id) WHERE region = 'DE'")[0] >= 0.95 * de
    db.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", help="folder for raw API responses; re-runs then need no network")
    cache = parser.parse_args().cache
    if cache:
        os.makedirs(cache, exist_ok=True)
    tmp = os.path.join(HERE, "species.db.tmp")  # outside assets, so a failed run ships nothing
    write(tmp, *collect(cache))
    add_traits(tmp)
    add_profiles(tmp)
    add_months(cache, tmp)
    check(tmp)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    os.replace(tmp, OUT)
    print("OK", os.path.abspath(OUT), os.path.getsize(OUT), "bytes")
