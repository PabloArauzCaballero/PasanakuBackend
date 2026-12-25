import re,sys,pathlib
TAGS=['ap-estado-de-pantalla','ap-tabla-por-cursor','ap-listado','ap-estado-vacio','ap-listado-por-cursor']
bad=[]
for p in sorted(pathlib.Path('apps/backoffice/src').rglob('*.ts')):
    if p.name.endswith('.spec.ts'): continue
    t=p.read_text()
    for m in re.finditer(r'<(%s)\b(.*?)>'%'|'.join(TAGS),t,re.S):
        blk=m.group(2)
        if 'explicacion' in blk.lower() or re.search(r'\[(?:\w+)\]="\w+\(\)"|\.\.\.',blk): continue
        bad.append((str(p).replace('apps/backoffice/src/app/',''),m.group(1),t[:m.start()].count('\n')+1))
for b in bad: print(b)
print(len(bad),file=sys.stderr)
