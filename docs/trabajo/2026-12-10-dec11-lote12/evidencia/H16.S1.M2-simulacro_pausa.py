#!/usr/bin/env python3
"""H16.S1.M2 · simulacro de PARADA del piloto con el stack local en marcha (grupos con cuotas y pagos reales).
Antes: conteos y cuadre. Pausa: PILOTO_MAX_GRUPOS=0 y PILOTO_MAX_PERSONAS=0 (grupos e identidad recreados). Durante: no entra nada nuevo
(grupo, cuenta, inicio de grupo) y lo existente sigue (sesion, saldo, pago de una cuota abierta). Despues: nada se borro; se restaura."""
import importlib.util, subprocess, sys, json, uuid, datetime as dt
sys.argv = ["x"]
spec = importlib.util.spec_from_file_location("m", "scripts/ciclo_central_recorrido.py"); m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
m.B = m.Bitacora(m.pathlib.Path("/tmp/ciclo_central/ev-pausa/pausa.txt")) if not (m.pathlib.Path("/tmp/ciclo_central/ev-pausa").mkdir(parents=True, exist_ok=True)) else None
T = "/tmp/ciclo_central"
CONT = lambda: [m.uno("SELECT count(*) FROM grupos.grupo"), m.uno("SELECT count(*) FROM aportes.obligacion_aporte"), m.uno("SELECT count(*) FROM aportes.pago"),
                m.uno("SELECT count(*) FROM nucleo_financiero.asiento_contable"), m.uno("SELECT count(*) FROM usuario")]
CUADRE = lambda: m.uno("SELECT count(*) FROM (SELECT a.id FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable x ON x.asiento_id=a.id GROUP BY 1 HAVING sum(x.debe)<>sum(x.haber)) q")
def reiniciar(valor):
    ovr = f"{T}/secretos/pausa.yml"
    open(ovr, "w").write(f'services:\n  grupos:\n    environment:\n      PILOTO_MAX_GRUPOS: "{valor}"\n  identidad:\n    environment:\n      PILOTO_MAX_PERSONAS: "{valor}"\n')
    base = ["docker", "compose", "-f", "despliegue/compose/base.yml", "-f", "despliegue/compose/servicios.yml", "-f", f"{T}/secretos/override.yml", "-f", ovr, "--profile", "todo", "--profile", "base", "up", "-d", "--no-build", "--no-deps", "--force-recreate", "grupos", "identidad"]
    subprocess.run(base, check=True, capture_output=True)
    for s in ("identidad", "grupos"):
        for _ in range(60):
            if subprocess.run(["docker", "inspect", "-f", "{{.State.Health.Status}}", f"aportaya-{s}"], capture_output=True, text=True).stdout.strip() == "healthy": break
            m.time.sleep(5)
def reingresar(tel, prep, etiqueta):
    """Recrear identidad genera llaves de firma NUEVAS (kid nuevo): Kong y los servicios las releen por JWKS cada ~30 s. Se espera por CONDICION:
    sesion nueva + una lectura autenticada que responda 200."""
    for _ in range(40):
        try:
            t, u = m.ingresar(tel, prep["clave"], prep["huella"], etiqueta=etiqueta)
            if m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=t, etiqueta="sonda de llaves JWKS").estado == 200:
                return t, u
        except Exception:
            pass
        m.time.sleep(5)
    raise RuntimeError("las llaves nuevas no se propagaron")
prep = m.preparar()
m.CTX["tok_cum"], _ = m.ingresar(prep["ops"]["cumplimiento"][0], prep["clave"], prep["huella"], prep["ops"]["cumplimiento"][1], etiqueta="sesion cumplimiento")
# persona ya existente y con KYC ANTES de la pausa (para poder usarla durante)
n = m.alta(prep, "persona previa a la pausa"); m.subir_fotos(n); m.aprobar(n)
tok, uid = m.ingresar(n["tel"], prep["clave"], prep["huella"], etiqueta="sesion previa")
# una cuota abierta real con su titular
fila = m.sql("SELECT o.id, u.telefono_e164 FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id=o.participante_id JOIN usuario u ON u.id=p.usuario_id WHERE o.estado IN ('PENDIENTE','PAGADO_PARCIAL') AND o.saldo_pendiente > 0 ORDER BY o.id DESC LIMIT 1")
antes = CONT(); m.B.linea(f"ANTES conteos [grupos, obligaciones, pagos, asientos, usuarios] = {antes} · asientos descuadrados = {CUADRE()}")
reiniciar("0")
m.B.linea("PAUSA aplicada: PILOTO_MAX_GRUPOS=0 y PILOTO_MAX_PERSONAS=0")
tok, uid = reingresar(n["tel"], prep, "DURANTE: la persona previa vuelve a entrar (sesion nueva)")
inicio = (dt.date.today() + dt.timedelta(days=7)).isoformat()
g = m.http("POST", "/grupos", token=tok, idem=True, cuerpo={"nombre": "Grupo en pausa", "montoAporte": {"monto": "100.00", "moneda": "BOB"}, "periodicidad": "SEMANAL", "cupos": 4, "diaCobro": 5, "fechaDeInicio": inicio}, etiqueta="DURANTE: crear grupo nuevo")
a = m.http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": f"pausa.{uuid.uuid4().hex[:6]}@ejemplo.invalid"}, idem=True, etiqueta="DURANTE: pedir alta de una cuenta nueva (paso 1)")
alta_nueva = None
try:
    alta_nueva = m.alta(prep, "cuenta nueva en pausa")
except Exception as e:  # el alta completa debe ser rechazada
    m.B.linea(f"  alta nueva rechazada: {str(e)[:120]}")
s = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tok, etiqueta="DURANTE: lo existente sigue (saldo de la persona previa)")
pagado = None
if fila:
    oid, tel = fila[0]
    tk2, _ = reingresar(tel, prep, "DURANTE: sesion del titular de una cuota abierta")
    cta = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk2, etiqueta="billetera del titular").get("cuentaId")
    k = str(uuid.uuid4()); mo = {"monto": "100.00", "moneda": "BOB"}
    rec = m.http("POST", "/billetera/recargas", token=tk2, idem=k, cuerpo={"cuentaBilleteraId": cta, "monto": mo, "medio": "QR"}, etiqueta="DURANTE: recarga")
    m.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk2, idem=True, etiqueta="DURANTE: pago del QR de prueba")
    pagado = m.http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", token=tk2, idem=True, cuerpo={}, etiqueta="DURANTE: pagar una cuota abierta en pausa")
durante = CONT(); m.B.linea(f"DURANTE conteos = {durante} · descuadrados = {CUADRE()}")
reiniciar("100000")
m.B.linea("PAUSA levantada (valores del compose restaurados)")
despues = CONT()
ok = (g.estado in (403, 409, 422) and str(g.get("codigo", "")).startswith("AP-") and alta_nueva is None and s.estado == 200
      and (pagado is None or pagado.estado in (200, 201)) and durante[0] == antes[0] and durante[4] == antes[4] and int(durante[1]) >= int(antes[1]) and int(durante[2]) >= int(antes[2]) and CUADRE() == "0")
m.B.linea(f"RESULTADO: grupo nuevo -> {g.estado} {g.get('codigo')} · cuenta nueva: {'rechazada' if alta_nueva is None else 'ENTRO'} · saldo existente {s.estado} · cuota abierta pagada en pausa: {pagado.estado if pagado else 'sin cuota abierta'} · grupos {antes[0]}->{durante[0]} · usuarios {antes[4]}->{durante[4]} · pagos {antes[2]}->{durante[2]} · veredicto {'PASS' if ok else 'FAIL'}")
sys.exit(0 if ok else 1)
