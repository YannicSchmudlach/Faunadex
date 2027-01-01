"""SVG shorthands for the country badges. WALL and SHADE become the colours of the level (morning, evening, night)."""
WALL, SHADE, WHITE, ROOF, INK = "WALL", "SHADE", "#FFF8E6", "#8A4A2C", "#14211B"


def R(x, y, w, h, c=WALL):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{c}"/>'


def P(d, c=WALL):
    return f'<path d="{d}" fill="{c}"/>'


def L(d, w, c=SHADE):
    return f'<path d="{d}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>'


def C(x, y, r, c=WALL):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{c}"/>'


def E(x, y, rx, ry, c=WALL):
    return f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="{c}"/>'


def G(transform, inside):
    return f'<g transform="{transform}">{inside}</g>'
