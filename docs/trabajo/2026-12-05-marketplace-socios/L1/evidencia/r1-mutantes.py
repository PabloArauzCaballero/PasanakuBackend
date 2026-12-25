"""R1 #616 hallazgo 1: mutantes de CATEGORIA_PRINCIPAL. Uso: python3 r1-mutantes.py <raiz> [suite|completo]
Aplica un mutante por vez sobre PerfilDeSocioRepositorio, corre la prueba y restaura con git checkout."""
import subprocess, sys, os, glob, xml.etree.ElementTree as ET
os.chdir(sys.argv[1]); modo = sys.argv[2] if len(sys.argv) > 2 else 'suite'
P = 'servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/PerfilDeSocioRepositorio.java'
COLA = "\n             GROUP BY cat.codigo"
VIG = "               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)"
DES = "               AND p.vigente_desde <= ?::timestamptz\n"
M = [
 ('M5b categoria principal sin vigente_hasta', VIG + COLA, "               AND (TRUE OR ?::timestamptz IS NULL)" + COLA),
 ('M5c categoria principal sin vigente_desde', DES + VIG + COLA, "               AND (TRUE OR ?::timestamptz IS NULL)\n" + VIG + COLA),
 ('M5d categoria principal sin APROBADA',
  "ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'\n              JOIN publicidad.anunciante a\n                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO' AND a.socio_comercial_id = p.socio_comercial_id\n              JOIN publicidad.categoria_comercial",
  "ON c.id = p.pieza_creativa_id\n              JOIN publicidad.anunciante a\n                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO' AND a.socio_comercial_id = p.socio_comercial_id\n              JOIN publicidad.categoria_comercial"),
]
def correr():
    for d in glob.glob('servicios/publicidad/build/test-results/*'): subprocess.run(['rm', '-rf', d])
    tareas = ([':servicios:publicidad:test', ':servicios:publicidad:webTest', ':servicios:publicidad:integrationTest', '--continue']
              if modo == 'completo' else [':servicios:publicidad:integrationTest', '--tests', '*CU140PerfilDelSocioTest'])
    r = subprocess.run(['./gradlew', *tareas, '-q', '--no-daemon'], capture_output=True, text=True)
    tot = fal = 0; nombres = []
    for f in glob.glob('servicios/publicidad/build/test-results/*/*.xml'):
        t = ET.parse(f).getroot(); tot += int(t.get('tests')); n = int(t.get('failures')) + int(t.get('errors')); fal += n
        nombres += [t.get('name').split('.')[-1] + '.' + tc.get('name') for tc in t
                    if tc.find('failure') is not None or tc.find('error') is not None]
    return r.returncode, tot, fal, nombres
print(f'# modo={modo}', flush=True)
rc, tot, fal, _ = correr(); print(f'BASE sin mutante: EXIT={rc} tests={tot} fallas={fal}', flush=True)
for nombre, viejo, nuevo in M:
    s = open(P).read(); k = s.count(viejo)
    if k != 1: print(f'{nombre}: patron {k} veces -> NO APLICADO', flush=True); continue
    open(P, 'w').write(s.replace(viejo, nuevo))
    try: rc, tot, fal, nombres = correr()
    finally: subprocess.run(['git', 'checkout', '--', P])
    print(f'{nombre}: EXIT={rc} tests={tot} fallas={fal} -> {"MUERE" if rc and fal else ("SOBREVIVE" if rc == 0 else "rc=" + str(rc))}', flush=True)
    for x in nombres[:3]: print('    ', x[:120], flush=True)
print('git diff del fuente tras restaurar:', subprocess.run(['git', 'diff', '--stat', '--', P], capture_output=True, text=True).stdout or '(vacio)')
