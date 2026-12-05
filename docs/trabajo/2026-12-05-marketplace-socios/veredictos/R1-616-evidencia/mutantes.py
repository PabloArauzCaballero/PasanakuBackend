import subprocess, sys, os, re, glob, xml.etree.ElementTree as ET
os.chdir(sys.argv[1])
B='servicios/publicidad/src/main/java/bo/aportaya/publicidad/'
U=B+'aplicacion/CU140ExplorarLaTienda.java'; R=B+'infraestructura/CatalogoDeAliadosRepositorio.java'
P=B+'infraestructura/PerfilDeSocioRepositorio.java'; C=B+'dominio/CursorDelCatalogo.java'
V=B+'aplicacion/CU140ExplorarLaTienda.java'
M=[
 ('M2 MEJOR_CALIFICADOS sin cantidad DESC',R,'"t.promedio_orden DESC, t.cantidad DESC, t.id DESC"','"t.promedio_orden DESC, t.id DESC"',1),
 ('M3 huella sin calificacionMin',U,'max, c.entregaMaxDias(), c.calificacionMin());','max, c.entregaMaxDias(), Optional.empty());',1),
 ('M4 ventas sin comoSistema',U,'Datos.comoSistema(dsl, () -> perfiles.ventas(dsl, socioId))','perfiles.ventas(dsl, socioId)',1),
 ('M5 publicacionesActivas sin vigencia',P,'(p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)"""','(TRUE OR ?::timestamptz IS NULL)"""',1),
 ('M5b categoria principal sin vigencia',P,'(p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)\n             GROUP','(TRUE OR ?::timestamptz IS NULL)\n             GROUP',1),
 ('M6 huella sin categoria',U,'normalizada, c.categoria(), c.socio()','normalizada, Optional.empty(), c.socio()',1),
 ('M8 categoria principal desempate invertido',P,'ORDER BY count(*) DESC, cat.orden, cat.codigo','ORDER BY count(*) DESC, cat.orden DESC, cat.codigo DESC',1),
 ('M9 plazo con la ULTIMA ENTREGA',P,'SELECT min(o.creada_en) AS entregada_en','SELECT max(o.creada_en) AS entregada_en',1),
 ('N1 cursor sin comparar huella',C,'|| !huellaPedida.equals(partes[2])','|| false',1),
 ('N2 cursor sin comparar orden',C,'|| !ordenPedido.name().equals(partes[1])','|| false',1),
 ('N3 LIKE sin escapar comodines',R,'return texto.replace("\\\\", "\\\\\\\\").replace("%", "\\\\%").replace("_", "\\\\_");','return texto;',1),
 ('N4 perfil de socio no ACTIVO',P,"WHERE id = ?::uuid AND estado = 'ACTIVO'","WHERE id = ?::uuid",1),
 ('N5 estrellas al socio sin PUBLICADA',P,"socio_comercial_id = ?::uuid AND estado_moderacion = 'PUBLICADA'","socio_comercial_id = ?::uuid",1),
 ('N6 PRECIO_ASC keyset con > -> >=',R,'"(t.precio, t.id) > (?::numeric, ?::uuid)"','"(t.precio, t.id) >= (?::numeric, ?::uuid)"',1),
 ('N7 ventas cuentan cualquier estado',P,"AND c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')","AND TRUE",1),
 ('N8 catalogo con socio no ACTIVO',R,"ON s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'","ON s.id = p.socio_comercial_id",1),
]
sel=sys.argv[2:] 
def run():
    for d in glob.glob('servicios/publicidad/build/test-results/*'): subprocess.run(['rm','-rf',d])
    r=subprocess.run(['./gradlew',':servicios:publicidad:test',':servicios:publicidad:webTest',':servicios:publicidad:integrationTest','--continue','-q'],capture_output=True,text=True)
    tot=fail=0; fails=[]
    for f in glob.glob('servicios/publicidad/build/test-results/*/*.xml'):
        t=ET.parse(f).getroot(); tot+=int(t.get('tests')); n=int(t.get('failures'))+int(t.get('errors')); fail+=n
        if n: fails+= [ (t.get('name').split('.')[-1]+'.'+tc.get('name'))[:110] for tc in t if tc.find('failure') is not None or tc.find('error') is not None]
    comp = 'compileJava' in r.stdout+r.stderr and 'FAILED' in r.stdout+r.stderr and tot==0
    return r.returncode,tot,fail,fails,comp
for name,f,old,new,cnt in M:
    if sel and name.split()[0] not in sel: continue
    s=open(f).read(); k=s.count(old)
    if k!=cnt: print(f'{name}: PATRON {k} veces (esperado {cnt}) -> NO APLICADO',flush=True); continue
    open(f,'w').write(s.replace(old,new)); 
    try: rc,tot,fail,fails,comp=run()
    finally: subprocess.run(['git','checkout','--',f])
    v='COMPILA-NO' if comp else ('MUERE' if rc!=0 and fail>0 else ('SOBREVIVE' if rc==0 else f'rc={rc}'))
    print(f'{name}: EXIT={rc} tests={tot} fallas={fail} -> {v}',flush=True)
    for x in fails[:3]: print('    ',x,flush=True)
