"""Draws the badges (sewn patches) into app/src/main/assets/badges, one WebP per badge and level.

Needs Edge or Chrome (renders the SVGs headless), otherwise only the standard library: python build_badges.py
<animal theme>-<0 to 3>.webp, 0 = nothing reached yet; <country code>-<1 to 3>.webp; XX = any other country.
The app lays rand-<level>.webp over a country's picture and writes its name on it. Countries: badge_countries*.py.
"""
import base64
import json
import math
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

import badge_countries
import badge_countries_1
import badge_countries_2

ROOT = Path(__file__).resolve().parent
OUT = ROOT.parent / "app/src/main/assets/badges"
FONT = ROOT.parent / "app/src/main/res/font/barlow_condensed_bold.ttf"
SIZE = 560  # shown at up to 190 dp
ANIMALS = json.loads((ROOT / "badge_animals.json").read_text(encoding="utf-8"))  # SVG on a 100 x 100 field
COUNTRIES = {}  # code -> (animal, three colours of the flag or None, its sight)
for part in (badge_countries, badge_countries_1, badge_countries_2):
    ANIMALS.update({name: svg for name, (svg, _) in part.ANIMALS.items()})
    COUNTRIES.update(part.COUNTRIES)
INK = "#14211B"
S = 'fill="none" stroke-linecap="round" stroke-linejoin="round"'

# id (as in animalBadges in Logic.kt), name on the patch, font size, animal
THEMES = [
    ("voegel", "VÖGEL", 27, "blaumeise"), ("saeuger", "SÄUGETIERE", 27, "fuchs"),
    ("reptil", "REPTILIEN", 27, "eidechse"), ("amphib", "AMPHIBIEN", 27, "laubfrosch"),
    ("meer", "MEERESTIERE", 24, "krake"),
    ("selten", "SELTENE FUNDE", 17.5, "luchs"), ("wasser", "AM WASSER", 21, "eisvogel"),
    ("nacht", "BEI NACHT", 24, "uhu"), ("ohren", "GUTE OHREN", 21, "stieglitz"), ("jahr", "GANZES JAHR", 22, "eich"),
]
# per level (morning, evening, night): sky, sun, hills, front hills, band, lettering
SCENES = [
    ("#BFE3E6", "#FFF3C4", "#8DBE84", "#4F8F5E", "#1F4D3A", "#F5EFD9"),
    ("#F7A94A", "#FFE2A0", "#C9613A", "#7E3A32", "#8C2F22", "#FFF0D2"),
    ("#1E2B5C", "#FFF1BF", "#2F5E7D", "#173A52", "#E0A313", INK),
]
BORDER = [("#163A2B", "#4C8468"), ("#6B2118", "#B65A48"), ("#F4C232", "#FFF0B0")]
SHIELD = "M26 16 H174 Q184 16 184 28 V104 Q184 158 100 190 Q16 158 16 104 V28 Q16 16 26 16Z"
HEXAGON = ("M58 12 H142 Q148 12 151 17 L190 94 Q193 100 190 106 L151 183 Q148 188 142 188 H58 Q52 188 49 183 "
           "L10 106 Q7 100 10 94 L49 17 Q52 12 58 12Z")
ARCH = "M100 10 Q182 16 182 100 V176 Q182 188 170 188 H30 Q18 188 18 176 V100 Q18 16 100 10Z"
CIRCLE = "M100 10 A90 90 0 1 1 99.9 10Z"
COUNTRY = "M26 30 Q100 2 174 30 Q186 34 186 46 V154 Q186 166 174 170 Q100 198 26 170 Q14 166 14 154 V46 Q14 34 26 30Z"
SHAPES = {"selten": HEXAGON, "jahr": HEXAGON, "nacht": ARCH, "wasser": CIRCLE, "ohren": CIRCLE}


def circle(x, y, r, fill):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{fill}"/>'


def star(cx, cy, r1, r2):
    return "M" + " L".join(
        f"{cx + (r2 if i % 2 else r1) * math.sin(i * math.pi / 5):.1f} {cy - (r2 if i % 2 else r1) * math.cos(i * math.pi / 5):.1f}"
        for i in range(10)) + "Z"


def spark(x, y, r, fill):
    return (f'<path d="M{x} {y - r} Q{x} {y} {x + r} {y} Q{x} {y} {x} {y + r} Q{x} {y} {x - r} {y} '
            f'Q{x} {y} {x} {y - r}Z" fill="{fill}"/>')


def animal(name, x, y, size, flat=None):
    svg = ANIMALS[name]
    if flat:
        svg = re.sub(r'(fill|stroke)="#[0-9A-Fa-f]{6}"', rf'\1="{flat}"', svg)
    return f'<g transform="translate({x} {y}) scale({size / 100})">{svg}</g>'


def waves(colour, dy):
    return f'<g transform="translate(0 {dy})">' + "".join(
        f'<path d="M{100 - r * .72:.1f} {100 - r * .69:.1f} A{r} {r} 0 0 0 {100 - r * .72:.1f} {100 + r * .69:.1f} '
        f'M{100 + r * .72:.1f} {100 - r * .69:.1f} A{r} {r} 0 0 1 {100 + r * .72:.1f} {100 + r * .69:.1f}" '
        f'{S} stroke="{colour}" stroke-width="5.5"/>' for r in (48, 60)) + "</g>"


def sewn(shape, level, inside):
    """Cuts [inside] to the patch and adds fabric, stitched border and nothing else."""
    dark, light = BORDER[level - 1]
    return (f'<clipPath id="c"><path d="{shape}"/></clipPath><pattern id="f" width="4" height="4" patternUnits="userSpaceOnUse" '
            f'patternTransform="rotate(35)"><rect width="1.3" height="4" fill="#FFFFFF" opacity=".16"/>'
            f'<rect x="2" width=".9" height="4" fill="#000000" opacity=".07"/></pattern>'
            f'<g clip-path="url(#c)">{inside}<rect width="200" height="200" fill="url(#f)"/></g>'
            f'<path d="{shape}" fill="none" stroke="{dark}" stroke-width="12" stroke-linejoin="round"/>'
            f'<path d="{shape}" fill="none" stroke="{light}" stroke-width="12" stroke-dasharray="1.5 2.6" opacity=".6"/>')


def stars(level, y, gap, size, fill, line):
    return "".join(
        f'<path d="{star(100 + (i - (level - 1) / 2) * gap, y, size, size * .45)}" fill="{fill}" stroke="{line}" '
        f'stroke-width="1.5" stroke-linejoin="round"/>' for i in range(level))


def theme(key, name, font, creature, level):
    shape = SHAPES.get(key, SHIELD)
    if level == 0:
        grey = "#B9C5BE"
        ears = key == "ohren"
        return (f'<path d="{shape}" fill="#DFE6E2"/><path d="{shape}" {S} stroke="#93A39A" stroke-width="3" stroke-dasharray="8 7"/>'
                + (waves(grey, 8) if ears else "") + (animal(creature, 64, 72, 72, grey) if ears else animal(creature, 54, 62, 92, grey)))
    sky, sun, hills, front, band, ink = SCENES[level - 1]
    bottom = 59 if shape == SHIELD else 65 if key == "nacht" else 63
    o = f'<rect width="200" height="200" fill="{sky}"/>'
    o += circle(100, 104, 52, sun) if level == 2 else circle(148, 92, 20, sun)
    if level == 3:
        o += circle(141, 86, 16, sky) + "".join(spark(x, y, r, sun) for x, y, r in ((40, 84, 6), (56, 112, 4), (166, 122, 4), (112, 72, 4)))
    if key in ("wasser", "meer"):
        for y, fill in ((132, ("#5FB4C8", "#B8553A", "#2F6E96")), (152, ("#2B8199", "#7E3A32", "#173A52"))):
            o += f'<path d="M0 {y} Q12 {y - 10} 25 {y} ' + " ".join(f"T{x} {y}" for x in range(50, 201, 25)) + f' V200 H0Z" fill="{fill[level - 1]}"/>'
    else:
        o += f'<path d="M0 126 Q46 88 92 120 Q140 84 200 124 V200 H0Z" fill="{hills}"/>'
        if key in ("saeuger", "selten", "nacht", "jahr"):
            o += (f'<path d="M22 138 L36 92 L50 138Z M44 142 L55 108 L66 142Z M146 138 L162 88 L178 138Z M134 142 L145 110 L156 142Z" '
                  f'fill="{front}"/>')
        o += f'<path d="M0 146 Q60 126 110 144 Q156 128 200 144 V200 H0Z" fill="{front}"/>'
    if key == "ohren":
        o += waves(("#2F7A5B", "#7E3A32", "#FFF1BF")[level - 1], 8) + animal(creature, 62, 68, 78)
    else:
        o += animal(creature, 58, 66, 84) if key == "selten" else animal(creature, 53, 62, 94)
    o += f'<rect width="200" height="{bottom}" fill="{band}"/>'
    return (sewn(shape, level, o)
            + f'<text x="100" y="{bottom - 7}" text-anchor="middle" font-family="B" font-size="{font}" letter-spacing="1" fill="{ink}">{name}</text>'
            + stars(level, 164 if shape == SHIELD else 166, 19, 9, "#FFC61A", BORDER[level - 1][0] if level < 3 else INK))


def country(creature, colours, sight, level):
    """Without fabric, border and stars: they are the same for all countries and lie on top, see [trim]."""
    sky, sun, hills, front, band, _ = SCENES[level - 1]
    wall, dark = (("#F3E6C4", "#55756A"), ("#F0CE95", "#8A4A3A"), ("#B9C3DA", "#4D5F8C"))[level - 1]
    o = f'<rect width="200" height="200" fill="{sky}"/>'
    o += circle(*((134, 52, 15), (100, 98, 48), (136, 50, 15))[level - 1], sun)
    if level == 3:
        o += circle(130, 45, 12.5, sky) + "".join(spark(x, y, r, sun) for x, y, r in ((34, 58, 5), (100, 36, 4), (160, 58, 5), (112, 62, 4)))
    o += f'<path d="M0 112 Q50 92 100 108 Q150 90 200 112 V200 H0Z" fill="{hills}"/>'
    o += f'<g transform="translate(22 35) scale(.9)">{sight.replace("WALL", wall).replace("SHADE", dark)}</g>'
    o += f'<path d="M0 124 Q60 112 110 121 Q160 112 200 122 V200 H0Z" fill="{front}"/>' + animal(creature, 100, 55, 74)
    o += f'<rect y="{135 if colours else 131}" width="200" height="70" fill="{band}"/>'
    o += "".join(f'<rect x="{i * 200 / 3:.2f}" y="128" width="66.8" height="7" fill="{c}"/>' for i, c in enumerate(colours or ()))
    return f'<clipPath id="c"><path d="{COUNTRY}"/></clipPath><g clip-path="url(#c)">{o}</g>'


def trim(level):
    line = BORDER[level - 1][0] if level < 3 else INK
    return sewn(COUNTRY, level, "") + stars(level, 172, 18, 8, "#FFC61A" if level < 3 else "#FFF8E6", line)


def browser():
    for name in ("msedge", "chrome", "google-chrome", "chromium"):
        if shutil.which(name):
            return shutil.which(name)
    for path in (r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe", r"C:\Program Files\Google\Chrome\Application\chrome.exe"):
        if Path(path).exists():
            return path
    raise SystemExit("Edge oder Chrome nicht gefunden")


def main():
    pictures = {f"{t[0]}-{level}": theme(*t, level) for t in THEMES for level in range(4)}
    pictures.update({f"{code}-{level}": country(*c, level) for code, c in COUNTRIES.items() for level in (1, 2, 3)})
    pictures.update({f"rand-{level}": trim(level) for level in (1, 2, 3)})
    font = f"<style>@font-face{{font-family:B;src:url(data:font/ttf;base64,{base64.b64encode(FONT.read_bytes()).decode()})}}</style>"
    svgs = {k: f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" width="{SIZE}" height="{SIZE}">{font if "<text" in v else ""}{v}</svg>'
            for k, v in pictures.items()}
    page = f"""<body><script type="module">
const svgs = {json.dumps(svgs)}, out = {{}};
for (const [name, svg] of Object.entries(svgs)) {{
  const image = new Image();
  image.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
  await image.decode();
  await new Promise((done) => setTimeout(done, svg.includes('<text') ? 60 : 0)); // the embedded font
  const canvas = Object.assign(document.createElement('canvas'), {{ width: {SIZE}, height: {SIZE} }});
  canvas.getContext('2d').drawImage(image, 0, 0);
  out[name] = canvas.toDataURL('image/webp', /^[A-Z]/.test(name) ? 0.75 : 0.9).split(',')[1];
}}
document.body.textContent = '@@' + JSON.stringify(out) + '@@';
</script>"""
    tmp = tempfile.mkdtemp()
    html = Path(tmp, "badges.html")
    html.write_text(page, encoding="utf-8")
    dom = subprocess.run(
        [browser(), "--headless=new", "--disable-gpu", f"--user-data-dir={tmp}/profile", "--virtual-time-budget=60000",
         "--dump-dom", html.as_uri()], capture_output=True, check=True).stdout.decode("utf-8")
    shutil.rmtree(tmp, ignore_errors=True)  # the browser may still hold some files
    done = json.loads(dom.split("@@")[1])
    assert done.keys() == pictures.keys()
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir(parents=True)
    for name, data in done.items():
        (OUT / f"{name}.webp").write_bytes(base64.b64decode(data))
    print(len(done), "Bilder,", sum(f.stat().st_size for f in OUT.iterdir()) // 1024, "KB")


if __name__ == "__main__":
    main()
