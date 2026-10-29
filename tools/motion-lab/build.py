import base64, json, pathlib, re, subprocess, sys

here = pathlib.Path(__file__).parent
real = here.parent / "real"
html = (here / "template.html").read_text()

def data_uri(name):
    return "data:image/png;base64," + base64.b64encode((here / "art" / f"{name}.png").read_bytes()).decode()

# Scenes with real images: each slot shrunk to WebP once (big looks at 384 px, small things at 192 px) and embedded
BIG = {"victim", "woken", "hurt", "final"}
def webp(png, px):
    out = real / "web" / png.parent.name / (png.stem + ".webp")
    if not out.exists() or out.stat().st_mtime < png.stat().st_mtime:
        out.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["cwebp", "-quiet", "-q", "80", "-alpha_q", "90", "-resize", str(px), "0", str(png), "-o", str(out)], check=True)
    return "data:image/webp;base64," + base64.b64encode(out.read_bytes()).decode()
scenes = []
for f in sorted((real / "scenes").glob("*.json")) if (real / "scenes").exists() else []:
    d = real / "out" / f.stem
    if not (d / "victim.png").exists():
        continue
    sc = json.loads(f.read_text())
    sc["id"] = f.stem
    sc["images"] = {p.stem: webp(p, 384 if p.stem in BIG else 192) for p in sorted(d.glob("*.png"))}
    scenes.append(sc)
order = ["pigeon", "plunger", "cat", "dog", "car", "hamster", "panda", "auto", "speaker", "brain", "boxer", "smoker", "samosa", "plant", "catbees", "catballoons", "catbooks", "snowman"]
scenes.sort(key=lambda s: order.index(s["id"]) if s["id"] in order else 99)
html = html.replace("%%REAL_SCENES%%", json.dumps(scenes, ensure_ascii=False).replace("</", "<\\/"))

html = re.sub(r"%%(\w+)%%", lambda m: data_uri(m.group(1)), html)
left = re.findall(r"%%\w+%%", html)
if left:
    sys.exit(f"unreplaced: {left}")
(here / "motion-lab.html").write_text(html)

# A standalone copy for local testing: the artifact host adds this skeleton at publish time
test = ('<!doctype html><html lang="en"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">'
        '<style>:root{color-scheme:light}body{margin:0}[hidden]{display:none!important}img{max-width:100%}</style>'
        '</head><body>' + html + '</body></html>')
(here / "test.html").write_text(test)
print("motion-lab.html", len(html), "bytes,", len(scenes), "real scenes")
