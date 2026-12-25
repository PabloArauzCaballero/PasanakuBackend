"""H1.S1.M1 · pausa del piloto (topes en 0) contra servicios VIVOS, con un pago en marcha. Sintético, base local descartable.
Uso: ENSAYO_DIR=/tmp/ensayo-ejec4 python3 h1s1m1_pausa_viva.py   (servicios ya levantados por ensayo/levantar.sh)"""
import hashlib, json, os, pathlib, subprocess, sys, time, urllib.request, uuid
ENS = pathlib.Path('/home/user/PasanakuBackend/docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo')
sys.path.insert(0, str(ENS))
from api import llamar, SEC
SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))

def sql(q):
    return subprocess.run(['docker', 'exec', 'aportaya-postgres', 'psql', '-U', 'pasanaku', '-d', 'pasanaku', '-Atc', q],
                          capture_output=True, text=True).stdout.strip()

def conteos(titulo):
    print(f'--- {titulo}')
    for n, q in [('grupos', 'select count(*) from grupos.grupo'), ('cupos', 'select count(*) from grupos.cupo'),
                 ('obligaciones', 'select count(*) from aportes.obligacion_aporte'),
                 ('obligaciones_PAGADO', "select count(*) from aportes.obligacion_aporte where estado='PAGADO'"),
                 ('pagos', 'select count(*) from aportes.pago'), ('asientos', 'select count(*) from nucleo_financiero.asiento_contable'),
                 ('usuarios', 'select count(*) from identidad.usuario'),
                 ('mayor_SUM_debe', 'select coalesce(sum(debe),0) from nucleo_financiero.movimiento_contable'),
                 ('mayor_SUM_haber', 'select coalesce(sum(haber),0) from nucleo_financiero.movimiento_contable'),
                 ('asientos_descuadrados', 'select count(*) from (select asiento_id from nucleo_financiero.movimiento_contable group by 1 having sum(debe)<>sum(haber)) x')]:
        print(f'{n}|{sql(q)}')

SG = json.loads((SP / 'servicio_grupos.json').read_text())
EXTRA_GRUPOS = (f"GRUPOS_SERVICIO_TELEFONO={SG['telefono']}", f"GRUPOS_SERVICIO_CLAVE={SG['clave']}", f"GRUPOS_SERVICIO_TOTP_SEMILLA={SG['semilla']}")

def relanzar(svc, *extra):
    pid = SP / f'logs/{svc}.pid'
    if pid.exists():
        try: os.kill(int(pid.read_text()), 15)
        except ProcessLookupError: pass
        time.sleep(4)
    subprocess.run([sys.executable, str(ENS / 'lanzar.py'), svc, *extra], check=True, capture_output=True)
    puerto = {'identidad': 8081, 'grupos': 8086}[svc]
    for _ in range(60):
        try:
            if b'UP' in urllib.request.urlopen(f'http://127.0.0.1:{puerto}/actuator/health/readiness', timeout=2).read(): break
        except Exception: time.sleep(3)
    print(f'{svc} readiness UP con {extra or "topes por defecto"}')

def sesion(tel):
    s, r = llamar('identidad', 'POST', '/sesiones', {'telefonoE164': tel, 'credencial': SEC['clave'],
                  'huellaDispositivo': hashlib.md5(b'dec4').hexdigest(), 'plataforma': 'WEB'})
    assert s == 200, (s, r)
    return r['tokenAcceso']

def alta(tel):
    cuerpo = {'telefonoE164': tel, 'nombres': 'Sintetica', 'apellidos': 'Pausa', 'fechaNacimiento': '1990-01-01',
              'correo': f'sint-pausa-{tel[-4:]}@example.invalid', 'contrasena': 'Zx9!claveSintetica-4471',
              'verificacionCorreoId': str(uuid.uuid4()), 'aceptaContratos': [str(uuid.uuid4())]}
    s, r = llamar('identidad', 'POST', '/usuarios', cuerpo, cabeceras={'Idempotency-Key': str(uuid.uuid4())})
    return s, (r.get('codigo'), r.get('detalle')) if isinstance(r, dict) else r

OBL = sql("select id from aportes.obligacion_aporte where estado='PENDIENTE' limit 1")
conteos('ANTES (topes por defecto)')
print('obligacion en marcha:', OBL or 'ninguna')
relanzar('identidad', 'PILOTO_MAX_PERSONAS=0')
relanzar('grupos', 'PILOTO_MAX_GRUPOS=0', *EXTRA_GRUPOS)
print('\n=== PAUSA (PILOTO_MAX_PERSONAS=0, PILOTO_MAX_GRUPOS=0) ===')
print('alta nueva  POST /usuarios      ->', alta('+59171009901'))
tok = sesion('+59171000002')
tokorg = sesion('+59171000001')
s, r = llamar('grupos', 'POST', '/grupos', {'nombre': 'Grupo sintetico pausa', 'montoAporte': {'monto': '100.00', 'moneda': 'BOB'},
              'periodicidad': 'MENSUAL', 'cupos': 3, 'diaCobro': 5, 'fechaDeInicio': '2027-02-01'}, tokorg,
              {'Idempotency-Key': str(uuid.uuid4())})
print('grupo nuevo POST /grupos        ->', s, (r.get('codigo'), r.get('detalle')) if isinstance(r, dict) else r)
k = str(uuid.uuid4())
cuerpo = {}
def pagar():
    s, r = llamar('aportes', 'POST', f'/aportes/obligaciones/{OBL}/pago-con-saldo', cuerpo, tok, {'Idempotency-Key': k})
    return s, (r if not isinstance(r, dict) else {x: r.get(x) for x in ('pagoId', 'id', 'estado', 'codigo', 'detalle') if x in r})
if OBL:
    print('pago en marcha (1.a vez)        ->', pagar())
    print('pago, MISMA clave (idempotencia)->', pagar())
else:
    print('sin obligacion PENDIENTE (ya pagada en la corrida A): se omite el pago')
conteos('DESPUES (aun en pausa)')

relanzar('identidad')
relanzar('grupos', *EXTRA_GRUPOS)
print('\n=== CONTROL: topes por defecto, el MISMO alta ya no es AP-CU01-14 ===')
print('alta nueva  POST /usuarios      ->', alta('+59171009901'))
conteos('FINAL (topes restaurados)')
