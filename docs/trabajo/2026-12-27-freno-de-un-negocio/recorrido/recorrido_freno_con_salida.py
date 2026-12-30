#!/usr/bin/env python3
"""El freno nacido de un cribado real frena la salida y deja la marca en la billetera; una sola devolucion sale con permiso de dos.

Gateway y servicios REALES contra la pila desechable de `despliegue/ensayos/ciclo_central_stack.sh`. Datos sinteticos. Las banderas
de retiros y del permiso se encienden solo con un override local de esa pila; nunca contra TEST.
Uso: recorrido_freno_con_salida.py <TMP del stack>
"""
import importlib.util
import pathlib
import sys
import time
import uuid

AQUI = pathlib.Path(__file__).resolve().parent
RAIZ = AQUI.parents[3]
spec = importlib.util.spec_from_file_location("octava", RAIZ / "docs/trabajo/2026-12-27-octava-retiro-frenado/recorrido.py")
o = importlib.util.module_from_spec(spec)
spec.loader.exec_module(o)
c = o.c

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-salida"
c.SECRETOS.mkdir(exist_ok=True)
c.OPERADORES = {"carga": ("SINT-SAL-CAR", "+59100009301", "OPERADOR_PUBLICIDAD"), "verifica": ("SINT-SAL-VER", "+59100009302", "OPERADOR_PUBLICIDAD"),
                "cum1": ("SINT-SAL-CU1", "+59100009303", "OFICIAL_CUMPLIMIENTO"), "cum2": ("SINT-SAL-CU2", "+59100009304", "OFICIAL_CUMPLIMIENTO"),
                "conta": ("SINT-SAL-CON", "+59100009305", "CONTABILIDAD"), "riesgos": ("SINT-SAL-RIE", "+59100009306", "RESPONSABLE_RIESGOS")}
SOCIO = o.SOCIO
c.B = c.Bitacora(AQUI.parent / "evidencia" / "03-salida-con-freno-real.txt")
ver = o.veredicto


def pide(paso, r, estado, codigo=None):
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ver(paso, r.estado == estado and (codigo is None or cod == codigo), f"HTTP {r.estado} {cod or ''}")
    return r


prep = c.preparar()
clave, huella = prep["clave"], prep["huella"]
tok = {a: c.ingresar(t, clave, huella, s, f"ingreso {a}")[0] for a, (t, s) in prep["ops"].items()}
sp, ss = o.factor("USR000001", clave, "persona-totp"), o.factor("SINT-E2E-SOC", clave, "socio-totp")
persona, _ = c.ingresar("+59171000001", clave, huella, sp, "ingreso persona")
socio, _ = c.ingresar("+59170009104", clave, huella, ss, "ingreso socio")

# 0 · si una corrida anterior dejo el negocio frenado, lo libera otra persona por el camino real
for anterior, in c.sql(f"SELECT cribado_id FROM publicidad.coincidencia_por_aclarar WHERE socio_comercial_id = '{SOCIO}' AND estado = 'ABIERTA'"):
    pide("0 se libera lo que quedo de antes", c.http("POST", f"/cribados/{anterior}/liberacion", token=tok["cum2"], idem=True,
         cuerpo={"fundamento": "Resolucion judicial sintetica", "evidencia": "Expediente sintetico 1"}), 200)
    time.sleep(15)

# 1 · el negocio vende
cuenta = c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=persona)["cuentaId"]
k, m = str(uuid.uuid4()), {"monto": "900.00", "moneda": "BOB"}
cot = c.http("POST", "/billetera/cotizaciones", token=persona, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cuenta, "monto": m})
rec = c.http("POST", "/billetera/recargas", token=persona, idem=k, cuerpo={"cuentaBilleteraId": cuenta, "monto": m, "medio": "QR",
             **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})})
c.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=persona, idem=True)


def vender(monto):
    qr = c.http("POST", f"/billeteras-de-socio/{SOCIO}/qr", token=socio, idem=True, cuerpo={"modalidad": "DINAMICO", "monto": {"monto": monto, "moneda": "BOB"}, "concepto": "venta sintetica"})
    leido = c.http("POST", "/billetera/qr/lecturas", token=persona, idem=True, cuerpo={"contenido": qr["contenido"]})
    clave_pago = str(uuid.uuid4())
    ev = o.evidencia(persona, sp, "PAGO_QR", cuenta, leido["destinoDeConfirmacion"], monto, clave_pago)
    pago = pide(f"1 venta de {monto}", c.http("POST", "/billetera/qr/pagos", token=persona, idem=clave_pago, cuerpo={"contenido": qr["contenido"], "cuentaOrigenId": cuenta,
                "evidenciaMfa": ev, "monto": {"monto": monto, "moneda": "BOB"}}), 201)
    return pago["transaccionId"]


c.sql(f"UPDATE publicidad.socio_comercial SET numero_documento = '900000001' WHERE id = '{SOCIO}' AND numero_documento !~ '^[0-9]+$'")
venta = vender("300.00")
otra = vender("200.00")
razon, doc = c.sql(f"SELECT razon_social, numero_documento FROM publicidad.socio_comercial WHERE id = '{SOCIO}'")[0]
pide("2 cuenta de cobro", c.http("PUT", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria", token=tok["carga"], idem=True,
     cuerpo={"entidadFinanciera": "BANCO SINTETICO", "numeroCuenta": "900000000001", "titularNombre": razon, "titularDocumento": doc}), 200)
pide("2 la verifica otra persona", c.http("POST", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria/verificacion", token=tok["verifica"], idem=True, cuerpo={"decision": "VERIFICAR"}), 200)
saldo = o.billetera(socio, "saldo antes de frenar")

# 3 · Cumplimiento confirma una coincidencia de ese negocio (cribado real de cumplimiento contra su lista simulada). El
# expediente aprobado no se reabre, asi que entra como «confirmada sin control anotado» (R-PUB-35): frena por aclarar.
env = dict(l.split("=", 1) for l in (TMP / "secretos/publicidad-cuenta-servicio-test.env").read_text().splitlines() if "=" in l and l[0] != "#")
for _ in range(4):
    r = c.http("POST", "/sesiones", cuerpo={"telefonoE164": env["PUBLICIDAD_SERVICIO_TELEFONO"], "credencial": env["PUBLICIDAD_SERVICIO_CLAVE"],
               "huellaDispositivo": f"srv-{uuid.uuid4()}", "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": c.totp(env["PUBLICIDAD_SERVICIO_TOTP_SEMILLA"])}})
    if r.estado in (200, 201):
        break
    time.sleep(31)
r = pide("3 el control encuentra la coincidencia", c.http("POST", "/cribados", token=r["tokenAcceso"], idem=True, cuerpo={"tipoContraparte": "PERSONA_JURIDICA",
         "referenciaId": SOCIO, "razonSocial": "Comercial Ficticia de Prueba SA", "nit": "900000001"}), 201)
cribado = r["cribadoId"]
pide("3 Cumplimiento la confirma", c.http("POST", f"/cribados/{cribado}/resolucion", token=tok["cum1"], idem=True,
     cuerpo={"decision": "CONFIRMADA", "fundamento": "Es la misma, caso sintetico", "evidencia": "Documento sintetico revisado"}), 200)
marca = lambda: c.uno(f"SELECT frenada_en IS NOT NULL FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = '{SOCIO}' AND tipo = 'SOCIO_COMERCIAL'")
fin = time.time() + 90
while marca() != "t" and time.time() < fin:
    time.sleep(2)
ver("4 el aviso marco la billetera del negocio", marca() == "t", f"frenada={marca()}")

# 4 · el retiro se rechaza y la billetera dice lo retenido
antes = o.billetera(socio, "billetera frenada")
ver("4 disponible 0.00 y lo retenido aparte", antes["disponible"]["monto"] == "0.00" and antes.get("enRevision") is not None, f"disponible {antes['disponible']['monto']}")
r, nuevas = o.retirar(socio, ss, saldo, "retiro FRENADO")
ver("4 retiro frenado", r.estado == 409 and r.get("codigo") == "AP-CU149-06" and nuevas == 0, f"HTTP {r.estado} {r.get('codigo')}, ordenes nuevas {nuevas}")


# 5 · la devolucion de una venta espera y sale solo con el permiso de dos personas
def pedir_reverso(transaccion):
    return pide("5 contabilidad pide el reverso", c.http("POST", "/billetera/reversos", token=tok["conta"], idem=True, cuerpo={"transaccionOriginalId": transaccion,
                "tipo": "ERROR_OPERATIVO", "motivo": "Compra sintetica no entregada al comprador"}), 201)["solicitudId"]


saldo_libro = lambda: c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = '{SOCIO}' AND tipo = 'SOCIO_COMERCIAL'")
solicitud, segunda = pedir_reverso(venta), pedir_reverso(otra)
inicial = saldo_libro()
autorizar = lambda s: c.http("POST", f"/billetera/reversos/{s}/autorizacion", token=tok["riesgos"], idem=True)
pide("5 sin permiso, la devolucion espera", autorizar(solicitud), 422, "AP-CU14-15")
ver("5 y no se movio nada", saldo_libro() == inicial, f"saldo {saldo_libro()}")
ruta = f"/contabilidad/reversos/{solicitud}/permiso-de-devolucion"
cuerpo = {"motivo": "Compra sintetica no entregada, se devuelve"}
pide("6 sin documento ni declaracion no firma", c.http("POST", ruta, token=tok["cum1"], idem=True, cuerpo=cuerpo), 422, "AP-CU11-29")
for quien in ("cum1", "cum2"):
    pide(f"6 {quien} declara que no tiene relacion", c.http("POST", f"/socios/{SOCIO}/declaraciones-sin-vinculo", token=tok[quien], idem=True,
         cuerpo={"declaroNoTenerRelacion": True}), 201)
pide("6 la primera firma", c.http("POST", ruta, token=tok["cum1"], idem=True, cuerpo=cuerpo), 201)
pide("6 la misma persona no aprueba", c.http("POST", ruta + "/aprobacion", token=tok["cum1"], idem=True), 422, "AP-CU14-17")
pide("6 quien no es de Cumplimiento, 403", c.http("POST", ruta + "/aprobacion", token=tok["conta"], idem=True), 403)
pide("6 la segunda firma", c.http("POST", ruta + "/aprobacion", token=tok["cum2"], idem=True), 200)
pide("7 ahora sale esa devolucion", autorizar(solicitud), 201)
ver("7 salieron 300.00 y nada mas", float(inicial) - float(saldo_libro()) == 300.0, f"{inicial} -> {saldo_libro()}")
ver("7 el negocio sigue frenado", marca() == "t", f"frenada={marca()}")
pide("7 la otra devolucion sigue esperando", autorizar(segunda), 422, "AP-CU14-15")
ver("7 el permiso quedo usado, una vez", c.uno("SELECT count(*) FILTER (WHERE usada_en IS NOT NULL) || '/' || count(*) FROM nucleo_financiero.liberacion_de_devolucion") == "1/1", "")
ver("7 el asiento de la devolucion cuadra", c.uno("SELECT COALESCE(SUM(debe),0) = COALESCE(SUM(haber),0) FROM nucleo_financiero.movimiento_contable") == "t", "debe = haber")

fallos = [p for p, e, _ in c.B.resultados if e != "PASS"]
c.B.linea(f"RESUMEN: {len(c.B.resultados) - len(fallos)} PASS, {len(fallos)} FAIL")
sys.exit(1 if fallos else 0)
