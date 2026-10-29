import math, random
def f(x): return f'{x:.1f}'.rstrip('0').rstrip('.')
def svg(body, defs=''):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">{"<defs>" + defs + "</defs>" if defs else ""}{body}</svg>'

# Cat, airsoft pellet on white fur: a small round welt, the fur around it ruffled up into tufts, a dimple where the pellet struck
random.seed(4)
tufts = []
for k in range(11):
    a = math.radians(k * 360 / 11 + random.uniform(-8, 8)); w = math.radians(13); r0 = 19; r1 = random.uniform(31, 39)
    p = [(50 + r0 * math.cos(a - w), 50 + r0 * math.sin(a - w)), (50 + r1 * math.cos(a), 50 + r1 * math.sin(a)), (50 + r0 * math.cos(a + w), 50 + r0 * math.sin(a + w))]
    tufts.append('M' + ' '.join(f'{f(x)} {f(y)}' for x, y in p) + 'Z')
cat = svg(
    f'<path d="{"".join(tufts)}" fill="#fffaf2" stroke="#c7b6a6" stroke-width="1.6" stroke-linejoin="round"/>'
    '<circle cx="50" cy="50" r="22" fill="url(#w)"/>'
    '<circle cx="50" cy="50" r="22" fill="none" stroke="#d65f72" stroke-width="1.8" opacity=".55"/>'
    '<circle cx="51" cy="52" r="6.5" fill="url(#d)"/>'
    '<ellipse cx="43" cy="42" rx="6" ry="3.4" fill="#fff" opacity=".6" transform="rotate(-30 43 42)"/>',
    '<radialGradient id="w" cx="46%" cy="44%" r="56%"><stop offset="0" stop-color="#ffd6d8"/><stop offset=".6" stop-color="#f3949f"/><stop offset="1" stop-color="#e5768a"/></radialGradient>'
    '<radialGradient id="d" cx="40%" cy="38%" r="60%"><stop offset="0" stop-color="#d2697a"/><stop offset="1" stop-color="#9b3348"/></radialGradient>')

# Dog, bee sting: a puffy pale swelling, a raised welt, the stinger left in with its venom sac
dog = svg(
    '<circle cx="50" cy="52" r="44" fill="url(#h)"/>'
    '<ellipse cx="50" cy="52" rx="21" ry="19" fill="url(#w)"/>'
    '<ellipse cx="44" cy="45" rx="7" ry="4" fill="#fff" opacity=".7" transform="rotate(-25 44 45)"/>'
    '<circle cx="51" cy="53" r="3.2" fill="#c42f4b"/>'
    '<path d="M51 53L63 31" stroke="#1d1515" stroke-width="2.6" stroke-linecap="round"/>'
    '<path d="M55.5 45l-3.4-1.2M58.5 39.5l-3.4-1.2" stroke="#1d1515" stroke-width="1.4" stroke-linecap="round"/>'
    '<ellipse cx="64.5" cy="28.5" rx="4.2" ry="3.2" fill="#4a3517" stroke="#1d1515" stroke-width="1.2" transform="rotate(-60 64.5 28.5)"/>'
    '<ellipse cx="63.6" cy="27.6" rx="1.4" ry="1" fill="#e2b13c"/>',
    '<radialGradient id="h"><stop offset="0" stop-color="#ff9fb0" stop-opacity=".75"/><stop offset=".55" stop-color="#ffb3bf" stop-opacity=".35"/><stop offset="1" stop-color="#ffc0cb" stop-opacity="0"/></radialGradient>'
    '<radialGradient id="w" cx="44%" cy="40%" r="62%"><stop offset="0" stop-color="#ffe3e3"/><stop offset=".55" stop-color="#f9a7b0"/><stop offset="1" stop-color="#e57b8c"/></radialGradient>')

# Panda, bamboo dropped on its head: a sore red stripe where the stalk struck, with the imprint of its joint, on a rising lump
panda = svg(
    '<ellipse cx="50" cy="52" rx="42" ry="26" fill="url(#h)"/>'
    '<rect x="14" y="44" width="72" height="14" rx="7" fill="url(#s)" transform="rotate(-12 50 51)"/>'
    '<path d="M47 44.5v14M58 42v14" stroke="#a8323f" stroke-width="2.4" stroke-linecap="round" opacity=".75" transform="rotate(-12 50 51)"/>'
    '<ellipse cx="36" cy="44" rx="10" ry="3" fill="#fff" opacity=".55" transform="rotate(-12 36 44)"/>',
    '<radialGradient id="h"><stop offset="0" stop-color="#ff8f9c" stop-opacity=".7"/><stop offset="1" stop-color="#ff9aa6" stop-opacity="0"/></radialGradient>'
    '<linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#f57d8a"/><stop offset=".5" stop-color="#e25466"/><stop offset="1" stop-color="#c63c50"/></linearGradient>')
MARKS = {'catPellet': cat, 'dogSting': dog, 'pandaStalk': panda}
if __name__ == '__main__':
    for k, v in MARKS.items(): print(k, len(v))
    import pathlib
    for k, v in MARKS.items(): pathlib.Path(f'mark-{k}.svg').write_text(v)
