import subprocess, sys, pathlib, xml.etree.ElementTree as ET, glob, datetime
R = pathlib.Path('/home/user/l1')
P = 'servicios/publicidad/src/main/java/bo/aportaya/publicidad/'
M = [
 ('M2','MEJOR_CALIFICADOS sin t.cantidad DESC', P+'infraestructura/CatalogoDeAliadosRepositorio.java',
  't.promedio_orden DESC, t.cantidad DESC, t.id DESC','t.promedio_orden DESC, t.id DESC','integrationTest','*CU140*'),
 ('M3','huella sin calificacionMin', P+'aplicacion/CU140ExplorarLaTienda.java',
  'c.entregaMaxDias(), c.calificacionMin());','c.entregaMaxDias(), Optional.empty());','integrationTest','*CU140*'),
 ('M4','ventas del perfil sin Datos.comoSistema', P+'aplicacion/CU140ExplorarLaTienda.java',
  'Datos.comoSistema(dsl, () -> perfiles.ventas(dsl, socioId))','perfiles.ventas(dsl, socioId)','integrationTest','*CU140*'),
 ('M5','publicacionesActivas sin vigencia', P+'infraestructura/PerfilDeSocioRepositorio.java',
  '(p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)"""','(TRUE OR ?::timestamptz IS NULL)"""','integrationTest','*CU140*'),
 ('M6','huella sin categoria', P+'aplicacion/CU140ExplorarLaTienda.java',
  'normalizada, c.categoria(), c.socio()','normalizada, Optional.empty(), c.socio()','integrationTest','*CU140*'),
 ('M8','categoria principal con desempate invertido', P+'infraestructura/PerfilDeSocioRepositorio.java',
  'ORDER BY count(*) DESC, cat.orden, cat.codigo','ORDER BY count(*) DESC, cat.orden DESC, cat.codigo DESC','integrationTest','*CU140*'),
 ('M9','plazo con la ULTIMA ENTREGA', P+'infraestructura/PerfilDeSocioRepositorio.java',
  'SELECT min(o.creada_en) AS entregada_en','SELECT max(o.creada_en) AS entregada_en','integrationTest','*CU140*'),
 ('M11','huellaDe ignora la 7.a posicion', P+'dominio/CursorDelCatalogo.java',
  'for (Optional<?> f : filtros) {','for (Optional<?> f : java.util.Arrays.copyOf(filtros, filtros.length - 1)) {','test','*CursorDelCatalogoTest'),
]
sel = sys.argv[1:] or [m[0] for m in M]
for mid, desc, f, a, b, tarea, filtro in M:
    if mid not in sel: continue
    p = R/f; orig = p.read_text(encoding='utf-8')
    assert orig.count(a) >= 1, (mid, 'patron no encontrado')
    p.write_text(orig.replace(a, b, 1), encoding='utf-8')
    try:
        for x in glob.glob(str(R/'servicios/publicidad/build/test-results'/tarea/'*.xml')): pathlib.Path(x).unlink()
        log = f'/tmp/claude-0/sp/mut-{mid}.log'
        subprocess.run(['/tmp/claude-0/sp/g.sh', log, f':servicios:publicidad:{tarea}', '--tests', filtro])
        ex = open(log).read().strip().splitlines()[-1]
        caidas = []
        for x in sorted(glob.glob(str(R/'servicios/publicidad/build/test-results'/tarea/'*.xml'))):
            r = ET.parse(x).getroot()
            for tc in r.iter('testcase'):
                for y in tc:
                    if y.tag in ('failure','error'):
                        caidas.append(f"{r.get('name').split('.')[-1]}.{tc.get('name')}: {(y.get('message') or '').splitlines()[0][:160] if y.get('message') else ''}")
        print(f"== {mid} · {desc} · {f.split('/')[-1]}\n   - {a}\n   + {b}\n   gradle :servicios:publicidad:{tarea} --tests '{filtro}' -> {ex} -> {'MUERE' if caidas else 'SOBREVIVE'}")
        for c in caidas: print('     rojo:', c)
    finally:
        p.write_text(orig, encoding='utf-8')
subprocess.run(['git','-C',str(R),'diff','--stat','--',P])
