"""Builds index.html for a pulled island gallery (reads manifest.tsv written by IslandGalleryTest)."""
import html, sys, pathlib

root = pathlib.Path(sys.argv[1]); label = sys.argv[2] if len(sys.argv) > 2 else root.name
rows = [l.split("\t") for l in (root / "manifest.tsv").read_text().splitlines()[1:] if l.strip()]
cats = {}
for r in rows:
    r += [""] * (4 - len(r))
    cats.setdefault(r[0], []).append(r)
problems = sum(1 for r in rows if r[3])
parts = [f"""<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Island gallery</title><style>
:root{{--bg:#f4f4f2;--fg:#111;--muted:#666;--card:#fff;--bad:#d71921}}
@media (prefers-color-scheme:dark){{:root{{--bg:#0b0b0b;--fg:#eee;--muted:#999;--card:#1a1a1a}}}}
body{{margin:0;padding:16px;background:var(--bg);color:var(--fg);font:14px system-ui,sans-serif}}
h1{{font-size:20px}} h2{{margin-top:32px;text-transform:capitalize}} nav a{{margin-right:12px;color:inherit}}
.grid{{display:grid;grid-template-columns:repeat(auto-fill,minmax(320px,1fr));gap:12px}}
figure{{margin:0;background:var(--card);border-radius:12px;padding:8px}} img{{width:100%;height:auto;border-radius:6px;display:block}}
figcaption{{padding:6px 2px;color:var(--muted)}} .bad{{color:var(--bad);font-weight:600}}
</style></head><body><h1>Island gallery — {html.escape(label)}</h1>
<p>{len(rows)} images, {problems} with automatic layout warnings. Illustrative sample content.</p><nav>"""]
parts += [f'<a href="#{c}">{c} ({len(v)})</a>' for c, v in cats.items()]
parts.append("</nav>")
for c, v in cats.items():
    parts.append(f'<h2 id="{c}">{c}</h2><div class="grid">')
    for cat, name, desc, issues in v:
        bad = f'<div class="bad">{html.escape(issues)}</div>' if issues else ""
        parts.append(f'<figure><a href="{cat}/{name}.png"><img loading="lazy" src="{cat}/{name}.png" alt="{html.escape(desc)}"></a>'
                     f'<figcaption><b>{html.escape(name)}</b> — {html.escape(desc)}{bad}</figcaption></figure>')
    parts.append("</div>")
parts.append("</body></html>")
(root / "index.html").write_text("\n".join(parts))
