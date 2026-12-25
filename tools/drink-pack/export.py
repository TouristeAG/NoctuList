import json, os, subprocess, re, sys
data = json.load(open('icons.json'))
out = sys.argv[1]; os.makedirs('svg', exist_ok=True); os.makedirs(out, exist_ok=True)
style = ('<style>.glass{stroke:rgba(150,146,172,.7);stroke-width:1.5}.glassstroke{stroke:rgba(150,146,172,.7)}'
         '.glassfill{fill:rgba(255,255,255,.07)}.sh{fill:rgba(0,0,0,.22)}.steam{stroke:rgba(160,156,180,.6)}</style>')
meta = []
for s in data:
    for i in s['items']:
        svg = i['svg'].replace('<svg viewBox="0 0 120 120" class="ic">',
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" width="192" height="192">{style}')
        k = i['key'].lower()
        open(f'svg/{k}.svg', 'w').write(svg)
        subprocess.run(['rsvg-convert', '-w', '192', '-h', '192', '-o', f'{out}/drink_{k}.png', f'svg/{k}.svg'], check=True)
        meta.append((k, i['name'], i['size'], s['title']))
json.dump(meta, open('meta.json', 'w'), ensure_ascii=False)
print(len(meta))
