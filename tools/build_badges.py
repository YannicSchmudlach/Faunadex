"""Draws the badges (sewn patches) into app/src/main/assets/badges, one WebP per badge and level.

Needs Edge or Chrome (renders the SVGs headless), otherwise only the standard library: python build_badges.py
<animal theme>-<0 to 3>.webp, 0 = nothing reached yet; <country code>-<1 to 3>.webp; XX = any other country.
The app writes the country's name on the patch itself. A new country: one line in COUNTRIES and a landmark.
"""
import base64
import json
import math
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
OUT = ROOT.parent / "app/src/main/assets/badges"
FONT = ROOT.parent / "app/src/main/res/font/barlow_condensed_bold.ttf"
SIZE = 560  # shown at up to 190 dp
ANIMALS = json.loads((ROOT / "badge_animals.json").read_text(encoding="utf-8"))  # SVG on a 100 x 100 field
INK = "#14211B"
S = 'fill="none" stroke-linecap="round" stroke-linejoin="round"'

# id (as in animalBadges in Logic.kt), name on the patch, font size, animal
THEMES = [
    ("voegel", "VÖGEL", 27, "blaumeise"), ("saeuger", "SÄUGETIERE", 27, "fuchs"),
    ("reptil", "REPTILIEN", 27, "eidechse"), ("amphib", "AMPHIBIEN", 27, "laubfrosch"),
    ("selten", "SELTENE FUNDE", 17.5, "luchs"), ("wasser", "AM WASSER", 21, "eisvogel"),
    ("nacht", "BEI NACHT", 24, "uhu"), ("ohren", "GUTE OHREN", 21, "stieglitz"), ("jahr", "GANZES JAHR", 22, "eich"),
]
# code, animal, colours of the country
COUNTRIES = [
    ("DE", "reh", ("#14211B", "#D2242A", "#FFC61A")),
    ("AT", "sala", ("#D2242A", "#FFFFFF", "#D2242A")),
    ("NL", "ente", ("#B3202C", "#FFFFFF", "#23489A")),
    ("IT", "wolf", ("#23905A", "#FFFFFF", "#D2242A")),
    ("DK", "seehund", ("#C8202F", "#FFFFFF", "#C8202F")),
    ("ES", "luchs", ("#C8202F", "#FFC61A", "#C8202F")),
    ("GR", "schildi", ("#1F6CC0", "#FFFFFF", "#1F6CC0")),
    ("CH", "gaemse", ("#D2242A", "#FFFFFF", "#D2242A")),
    ("FR", "flamingo", ("#2A4BA0", "#FFFFFF", "#D2242A")),
    ("GB", "rotk", ("#23489A", "#FFFFFF", "#C8202F")),
    ("NO", "papagei", ("#C8202F", "#FFFFFF", "#23489A")),
    ("SE", "elch", ("#1F6CC0", "#FFC61A", "#1F6CC0")),
    ("KE", "elefant", ("#14211B", "#C8202F", "#23804A")),
    ("XX", "pfote", None),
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


def landmark(k, a, b):
    """A country's sight on a 100 x 100 field, standing on y = 100; a = wall, b = shade and roof."""
    R=lambda x,y,w,h,c=a: f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{c}"></rect>'
    P=lambda d,c=a: f'<path d="{d}" fill="{c}"></path>'
    L=lambda d,w,c=b: f'<path d="{d}" stroke="{c}" stroke-width="{w}" {S}></path>'
    return {
    'DE':lambda:R(4,94,92,6,b)+''.join(R(x,52,8,42) for x in (8,24,40,54,70,84))+R(4,42,92,11,b)+R(12,32,76,10)+P('M36 32 V25 H64 V32Z',b)+L('M42 24 Q46 15 50 24 Q54 15 58 24 M50 20 V10',3.4),
    'AT':lambda:P('M0 100 L30 30 L46 58 L64 18 L100 100Z',b)+P('M30 30 L21 51 L29 47 L34 53 L39 46Z M64 18 L54 43 L62 38 L68 46 L75 42Z','#FFFFFF')+R(18,76,22,24)+P('M14 78 L29 64 L44 78Z','#8A4A2C')+R(40,58,11,42)+P('M38 60 L45.500 34 L53 60Z','#8A4A2C')+L('M45.500 34 V26 M42 29 H49',2.2,'#8A4A2C'),
    'CH':lambda:P('M0 100 L26 66 L40 44 Q46 14 56 10 Q60 30 74 54 L100 100Z',b)+P('M40 44 Q46 14 56 10 Q60 30 70 48 L62 44 L57 54 L50 42 L44 52Z','#FFFFFF')+R(8,80,34,20)+P('M2 82 L25 62 L48 82Z','#8A4A2C')+R(21,86,8,14,'#8A4A2C'),
    'FR':lambda:P('M48 4 H52 V16 L56 46 L62 70 L76 100 H62 Q58 84 50 84 Q42 84 38 100 H24 L38 70 L44 46 L48 16Z',b)+R(38,44,24,5)+R(31,68,38,5),
    'IT':lambda:f'<g transform="rotate(7 46 100)">'+R(30,14,32,86)+''.join(R(27,y,38,3.5,b) for y in (26,40,54,68,82))+''.join(P(f'M{x} {y+12} V{y+6} Q{x+2.5} {y+2} {x+5} {y+6} V{y+12}Z',b) for y in (28,42,56,70,84) for x in (33,43.5,54))+R(34,6,24,9,b)+'</g>',
    'ES':lambda:''.join(P(f'M{x} 100 V{y+30} Q{x+1} {y+8} {x+7} {y} Q{x+13} {y+8} {x+14} {y+30} V100Z',c) for x,y,c in ((16,30,b),(66,30,b),(32,12,a),(50,12,a)))+''.join(circle(x,y,3.4,'#E0A313') for x,y in ((23,29),(39,11),(57,11),(73,29)))+''.join(R(x,y,3,9,b) for x in (37.5,55.5) for y in (34,50))+R(10,72,76,28)+P('M40 100 V88 Q48 76 56 88 V100Z',b)+P('M18 100 V90 Q23 82 28 90 V100Z M68 100 V90 Q73 82 78 90 V100Z',b),
    'GR':lambda:R(2,94,96,6,b)+R(7,89,86,5)+''.join(R(x,54,8,35)+R(x+5.5,54,2.5,35,b) for x in (11,27,43,59,75))+R(7,46,86,8,b)+P('M4 46 L50 24 L96 46Z')+P('M26 42 L50 30 L74 42Z',b),
    'NL':lambda:P('M36 100 L42 46 H60 L66 100Z')+P('M40 46 Q51 28 62 46Z','#8A4A2C')+R(46,82,10,18,b)+R(30,72,42,4,b)+f'<g transform="rotate(24 51 44)">'+L('M51 4 V84 M11 44 H91',3.2)+P('M53 6 H63 V34 H53Z M61 46 H89 V56 H61Z M49 82 H39 V54 H49Z M41 42 H13 V32 H41Z','#FFF8E6')+L('M53 6 H63 V34 H53 M61 46 H89 V56 H61 M49 82 H39 V54 H49 M41 42 H13 V32 H41',1.6)+'</g>'+circle(51,44,4,b),
    'DK':lambda:P('M34 100 L39 34 H61 L66 100Z','#FFF8E6')+P('M38 48 L62 48 L63.300 64 H36.700Z M35.500 80 H64.500 L66 100 H34Z','#B8392B')+R(34,30,32,5,b)+R(41,16,18,14,'#FFD45C')+P('M37 17 L50 5 L63 17Z',b)+P('M0 100 Q20 86 50 93 Q80 86 100 100Z',b),
    'NO':lambda:P('M0 100 V34 L14 18 L40 62 L52 100Z',b)+P('M100 100 V22 L86 8 L62 54 L46 100Z',a)+P('M14 18 L6 27 L10 32 L16 28 L22 32Z M86 8 L76 27 L84 24 L90 31 L97 20Z','#FFFFFF')+P('M30 100 Q50 84 70 100Z','#FFFFFF'),
    'SE':lambda:R(14,56,62,44,'#A6332B')+P('M6 60 L45 28 L84 60Z',b)+R(58,26,9,18,b)+''.join(R(x,68,13,14,'#FFF8E6')+L(f'M{x+6.5} 68 V82 M{x} 75 H{x+13}',1.5) for x in (20,56))+R(38,70,13,30,'#FFF8E6')+L('M14 56 V100 M76 56 V100',3.5,'#FFF8E6'),
    'GB':lambda:R(36,30,28,70)+R(33,26,34,5,b)+R(33,54,34,4,b)+P('M36 26 L50 0 L64 26Z',b)+circle(50,42,9.5,'#FFF8E6')+L('M50 42 V36 M50 42 L54 44',2,'#14211B')+''.join(R(x,62,4,34,b) for x in (40,48,56))+R(0,78,36,22)+''.join(P(f'M{x} 78 L{x+4} 68 L{x+8} 78Z',b) for x in (0,14,27))+''.join(R(x,84,5,10,b) for x in (5,15,25)),
    'KE':lambda:L('M48 100 Q50 78 46 62 M48 74 L28 50 M48 70 L70 48',5.5)+P('M2 50 Q12 32 40 32 Q48 24 66 28 Q96 30 98 46 Q70 54 50 48 Q26 56 2 50Z','#6E8F3C')+P('M20 38 Q40 20 72 32 Q60 40 20 38Z','#87A94E'),
    'XX':lambda:circle(50,58,38,'#CDE7EE')+P('M22 34 Q36 20 50 26 Q54 36 42 42 Q44 54 34 56 Q20 50 22 34Z M56 42 Q74 30 84 48 Q86 66 74 80 Q64 76 66 62 Q54 58 56 42Z M36 70 Q48 64 50 76 Q46 90 40 92 Q32 82 36 70Z','#6FA36B')+f'<circle cx="50" cy="58" r="38" fill="none" stroke="{b}" stroke-width="4"></circle>',
    }[k]()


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
    if key == "wasser":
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


def country(code, creature, colours, level):
    sky, sun, hills, front, band, _ = SCENES[level - 1]
    wall, dark = (("#F3E6C4", "#55756A"), ("#F0CE95", "#8A4A3A"), ("#B9C3DA", "#4D5F8C"))[level - 1]
    o = f'<rect width="200" height="200" fill="{sky}"/>'
    o += circle(*((134, 52, 15), (100, 98, 48), (136, 50, 15))[level - 1], sun)
    if level == 3:
        o += circle(130, 45, 12.5, sky) + "".join(spark(x, y, r, sun) for x, y, r in ((34, 58, 5), (100, 36, 4), (160, 58, 5), (112, 62, 4)))
    o += f'<path d="M0 112 Q50 92 100 108 Q150 90 200 112 V200 H0Z" fill="{hills}"/>'
    o += f'<g transform="translate(22 35) scale(.9)">{landmark(code, wall, dark)}</g>'
    o += f'<path d="M0 124 Q60 112 110 121 Q160 112 200 122 V200 H0Z" fill="{front}"/>' + animal(creature, 100, 55, 74)
    o += f'<rect y="{135 if colours else 131}" width="200" height="70" fill="{band}"/>'
    o += "".join(f'<rect x="{i * 200 / 3:.2f}" y="128" width="66.8" height="7" fill="{c}"/>' for i, c in enumerate(colours or ()))
    line = BORDER[level - 1][0] if level < 3 else INK
    return sewn(COUNTRY, level, o) + stars(level, 172, 18, 8, "#FFC61A" if level < 3 else "#FFF8E6", line)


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
    pictures.update({f"{c[0]}-{level}": country(*c, level) for c in COUNTRIES for level in (1, 2, 3)})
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
  out[name] = canvas.toDataURL('image/webp', 0.9).split(',')[1];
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
