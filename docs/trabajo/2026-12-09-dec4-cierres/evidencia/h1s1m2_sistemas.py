"""H1.S1.M2 · tablero de sistemas (endpoints del día) con auditoría REAL y un DOBLE de Prometheus en 3 niveles. Sintético."""
import json, os, pathlib, subprocess, sys, time, urllib.request
ENS = pathlib.Path('/home/user/PasanakuBackend/docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo')
sys.path.insert(0, str(ENS))
from api import llamar, token
SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))
MODO = SP / 'prom_modo'; MODO.write_text('CORRECTO')
doble = subprocess.Popen([sys.executable, str(pathlib.Path(__file__).parent / 'prometheus_doble.py'), '9099', str(MODO)], start_new_session=True)
time.sleep(1)
pid = SP / 'logs/auditoria.pid'
os.kill(int(pid.read_text()), 15); time.sleep(4)
subprocess.run([sys.executable, str(ENS / 'lanzar.py'), 'auditoria', 'PROMETHEUS_URL=http://127.0.0.1:9099'], check=True, capture_output=True)
for _ in range(60):
    try:
        if b'UP' in urllib.request.urlopen('http://127.0.0.1:8088/actuator/health/readiness', timeout=2).read(): break
    except Exception: time.sleep(3)
print('auditoria readiness UP con PROMETHEUS_URL=http://127.0.0.1:9099 (DOBLE)')
adm = token('USR000091')
def pedir(titulo, modo, limite=25, tok=adm):
    MODO.write_text(modo)
    t0 = time.time()
    s, r = llamar('auditoria', 'GET', f'/indicadores/operacion/endpoints?limite={limite}', None, tok) if tok else (None, None)
    if isinstance(r, dict) and 'endpoints' in r:
        r = {'fuenteDisponible': r.get('fuenteDisponible'), 'endpoints': [(e['servicio'], e['metodo'], e['ruta'], e['solicitudes'], e['errores4xx'], e['errores5xx'], e.get('p95Ms')) for e in r['endpoints']]}
    elif isinstance(r, dict):
        r = {k: r.get(k) for k in ('codigo', 'mensaje')}
    print(f'[{titulo}] modo={modo} limite={limite} -> {s} ({time.time()-t0:.1f}s) {json.dumps(r, ensure_ascii=False)}')
try:
    print('\n## CORRECTO'); pedir('correcto', 'CORRECTO')
    print('\n## LÍMITE')
    pedir('límite: lista vacía (nadie llamó) ≠ fuente caída', 'VACIO')
    pedir('límite: NaN descartado y serie en 0 filtrada', 'NAN_Y_CERO')
    pedir('límite: empate de solicitudes, desempate servicio/método/ruta', 'EMPATE')
    pedir('límite: tope limite=1', 'CORRECTO', limite=1)
    print('\n## INVÁLIDO (la fuente falla: tiene que decir «sin fuente», nunca lista vacía como si no hubiera tráfico)')
    for m in ('ERROR_500', 'NO_JSON', 'STATUS_ERROR', 'LENTO'):
        pedir('inválido', m)
    print('\n## AUTORIZACIÓN NEGATIVA')
    MODO.write_text('CORRECTO')
    s, r = llamar('identidad', 'POST', '/sesiones', {'telefonoE164': '+59171000002', 'credencial': json.load(open(SP / 'operadores.json'))['clave'], 'huellaDispositivo': 'a' * 32, 'plataforma': 'WEB'})
    pedir('participante sin TABLERO_SISTEMAS_VER ni AUDITORIA_LEER', 'CORRECTO', tok=r['tokenAcceso'])
    s, r = llamar('auditoria', 'GET', '/indicadores/operacion/endpoints?limite=25')
    print('[sin token] ->', s, (r.get('codigo') if isinstance(r, dict) else r))
finally:
    doble.terminate()
    os.kill(int(pid.read_text()), 15); time.sleep(4)
    subprocess.run([sys.executable, str(ENS / 'lanzar.py'), 'auditoria'], check=True, capture_output=True)
    print('\nauditoria relanzada SIN el doble (PROMETHEUS_URL por defecto) y doble apagado')
