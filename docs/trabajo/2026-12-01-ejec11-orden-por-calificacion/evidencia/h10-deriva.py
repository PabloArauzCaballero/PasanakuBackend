import re,subprocess,sys,os,pathlib
PUML='docs/entidades/02_grupos_turnos.puml'
J='servicios/grupos/build/generated/jooq/bo/aportaya/grupos/generado/tables/'
s=open(PUML).read()
def modelo(t):
    m=re.search(r'entity "'+t+r'" as \w+ \{(.*?)\n\}',s,re.S)
    if not m: return None
    cols={}
    for l in m.group(1).split('\n'):
        mm=re.match(r'\s*(?:[*#]\s*)*(\w+)\s*:\s*([^<\n]+?)\s*(<<(.*)>>)?\s*$',l)
        if mm and mm.group(1)!='--': cols[mm.group(1)]= ('NULL' in (mm.group(4) or '').split(', ') or 'NULL' in (mm.group(4) or ''))
    return cols
def base(t):
    o=subprocess.run(['psql','-h','127.0.0.1','-p','5433','-U','pasanaku','-d','pasanaku','-Atc',f"SELECT column_name,is_nullable FROM information_schema.columns WHERE table_schema='grupos' AND table_name='{t}'"],capture_output=True,text=True,env={**os.environ,'PGPASSWORD':'pasanaku'}).stdout
    return {l.split('|')[0]:l.split('|')[1]=='YES' for l in o.split('\n') if l} or None
def jooq(t):
    name=''.join(w.capitalize() for w in t.split('_'))+'.java'
    p=pathlib.Path(J+name)
    if not p.exists(): return None
    return set(re.findall(r'createField\(DSL\.name\("(\w+)"\)',p.read_text()))
ok=True
for t in ['turno','configuracion_grupo','grupo','sorteo_turnos','snapshot_sorteo','calificacion_turno','acuerdo','traspaso_cupo','cupo']:
    m,b,j=modelo(t),base(t),jooq(t)
    ausB=sorted(set(m)-set(b)); ausJ=sorted(set(m)-j); sobra=sorted(set(b)-set(m))
    nul=sorted(c for c in m if c in b and m[c]!=b[c])
    print(f'{t}: modelo/base/jooq {len(m)} {len(b)} {len(j)} · ausentes en base: {ausB or "ninguna"} · ausentes en jOOQ: {ausJ or "ninguna"} · de mas en base: {sobra or "ninguna"} · nulabilidad divergente: {nul or "ninguna"}')
    ok&= not(ausB or ausJ or sobra or nul)
for t in ['solicitud_permuta']:
    print(f'{t}: modelo={modelo(t) is not None} base={base(t) is not None} jooq={jooq(t) is not None} (esperado: False False False)')
    ok&= modelo(t) is None and base(t) is None and jooq(t) is None
for c,t in [('descuento_subasta','turno'),('permutado_con_turno_id','turno'),('permite_permuta_turnos','configuracion_grupo')]:
    print(f'{t}.{c}: en base={c in (base(t) or {})}')
o=subprocess.run(['psql','-h','127.0.0.1','-p','5433','-U','pasanaku','-d','pasanaku','-Atc',"SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname='ck_turno_estado'"],capture_output=True,text=True,env={**os.environ,'PGPASSWORD':'pasanaku'}).stdout.strip()
print('ck_turno_estado:',o); ok&='PERMUTADO' not in o
o2=subprocess.run(['psql','-h','127.0.0.1','-p','5433','-U','pasanaku','-d','pasanaku','-Atc',"SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname='ck_acuerdo_tipo'"],capture_output=True,text=True,env={**os.environ,'PGPASSWORD':'pasanaku'}).stdout.strip()
print('ck_acuerdo_tipo sin PERMUTA_TURNOS (H10, R11H9-05):', 'PERMUTA_TURNOS' not in o2); ok&='PERMUTA_TURNOS' not in o2 and o2!=''
print('DERIVA:', 'ninguna' if ok else 'HAY DERIVA'); sys.exit(0 if ok else 1)
