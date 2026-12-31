#!/usr/bin/env python3
"""La salida de plata de un negocio, con freno: venta -> cuenta -> retiro -> freno -> retiro rechazado -> liberacion -> pago.
Servicios REALES en la pila desechable; retiros encendidos solo ahi. Datos sinteticos.

Uso: CICLO_SECRETOS=<fuera del repo> CICLO_PYLIB=<pylib> python3 salida_de_plata.py  (despues de recorrido_reclamo.py)"""
import time, uuid
from comun import c, cierto, ver, fin, preparar, clave_para, factor, evidencia, ingresar, rol

SOCIO = "5a5d0000-0000-4000-8000-0000000000a1"
prep = preparar({"carga": ("OPSALCARGA", "+59100009201", "OPERADOR_PUBLICIDAD"),
                 "otra": ("OPSALVERIF", "+59100009202", "OPERADOR_PUBLICIDAD"),
                 "cum": ("OPSALCUM01", "+59100009203", "OFICIAL_CUMPLIMIENTO"),
                 "cum2": ("OPSALCUM02", "+59100009204", "OFICIAL_CUMPLIMIENTO"),
                 "tes": ("OPSALTES01", "+59100009205", "TESORERIA")})
clave_para(prep, "SINT-SOC-ADM")
sem = factor("SINT-SOC-ADM", "negocio-totp")
NEGOCIO, _ = c.ingresar("+59170009200", prep["clave"], prep["huella"], semilla=sem, etiqueta="negocio")
CARGA, OTRA, CUM, CUM2, TES = (ingresar(prep, a) for a in ("carga", "otra", "cum", "cum2", "tes"))


def billetera():
    r = c.http("GET", f"/billeteras-de-socio/{SOCIO}", NEGOCIO)
    if r.estado != 200:
        raise RuntimeError(f"billetera: {r.estado} {r.cuerpo}")
    return r


def saldo():
    b = billetera()
    return (b["disponible"]["monto"], b["enRetiro"]["monto"])


def pedir(monto, clave=None, es_otro=False):
    b = billetera()
    cuenta = c.http("GET", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria", NEGOCIO)
    clave = clave or str(uuid.uuid4())
    ev = evidencia(NEGOCIO, sem, {"proposito": "RETIRO", "ligadura": {
        "cuentaBilleteraId": b["cuentaBilleteraId"], "instrumentoDestinoId": cuenta["instrumentoId"],
        "monto": monto, "moneda": "BOB", "claveIdempotencia": clave}})
    return c.http("POST", f"/billeteras-de-socio/{SOCIO}/retiros", NEGOCIO,
                  {"monto": {"monto": monto, "moneda": "BOB"}, "evidenciaMfa": ev, **({"esOtro": True} if es_otro else {})}, idem=clave)


def orden(oid):
    return c.uno(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{oid}'")


print("--- 1. la venta ya esta en la billetera del negocio")
antes = saldo()
cierto("el negocio tiene saldo de sus ventas", float(antes[0]) >= 20, str(antes))

enviados = lambda: c.http("GET", f"/billeteras-de-socio/{SOCIO}/retiros/enviados?desde=2026-01-01T00:00:00Z", CUM)
ya_enviados = len(enviados()["items"])
# Un retiro que hubiera quedado sin contestar en una corrida anterior se termina antes de medir.
for (pendiente,) in c.sql("SELECT id FROM nucleo_financiero.orden_retiro WHERE estado='EN_PROCESO'"):
    c.http("POST", f"/pagos-de-prueba/retiros/{pendiente}/desembolso", NEGOCIO, {"resultado": "PAGADO"}, idem=True)
    c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{pendiente}'", lambda v: v == "PAGADA", 60)
antes = saldo()

print("--- 2. cuenta donde cobra")
# El NIT del socio de demostracion no es numerico y la cuenta exige digitos: precondicion SINTETICA de la pila.
c.sql(f"UPDATE publicidad.socio_comercial SET numero_documento='880000001' WHERE id='{SOCIO}'")
numero = str(10**9 + int(uuid.uuid4().int % 10**7))
b = billetera()
titular = c.sql(f"SELECT razon_social, numero_documento FROM publicidad.socio_comercial WHERE id='{SOCIO}'")[0]
cuerpo = {"entidadFinanciera": "Banco Sintetico", "numeroCuenta": numero, "titularNombre": titular[0], "titularDocumento": titular[1]}
ver("cuenta con otro titular se rechaza", c.http("PUT", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria", CARGA,
    {**cuerpo, "titularNombre": "Otra Persona Sintetica"}, idem=True), 422, "AP-CU149-05")
ver("la registra un operador", c.http("PUT", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria", CARGA, cuerpo, idem=True), 200)
ver("quien registro no verifica", c.http("POST", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria/verificacion", CARGA,
    {"decision": "VERIFICAR"}, idem=True), 403, "AP-CU149-04")
v = c.http("POST", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria/verificacion", OTRA, {"decision": "VERIFICAR"}, idem=True)
ver("otra persona la verifica", v, 200)
time.sleep(2)

print("--- 3. primer retiro: sale por el despacho y se paga")
r = pedir("10.00")
ver("retiro de 10.00 aceptado", r, 201)
o1 = r.get("ordenRetiroId")
cierto("la plata queda retenida", saldo()[1] != antes[1], f"{antes} -> {saldo()}")
estado = c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{o1}'", lambda v: v not in ("AUTORIZADA", None), 150)
cierto("el despacho la manda sola", estado == "EN_PROCESO", str(estado))
ver("el proveedor de prueba contesta PAGADO", c.http("POST", f"/pagos-de-prueba/retiros/{o1}/desembolso", NEGOCIO,
    {"resultado": "PAGADO"}, idem=True), 200)
pagado = c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{o1}'", lambda v: v == "PAGADA", 60)
cierto("queda pagado", pagado == "PAGADA", str(pagado))
medio = saldo()
cierto("salieron 10.00 y nada quedo retenido", float(antes[0]) - float(medio[0]) == 10 and medio[1] == antes[1], f"{antes} -> {medio}")

print("--- 4. Cumplimiento frena el negocio")
# El expediente de demostracion ya esta aprobado: el control nuevo se corre contra el negocio (lista simulada).
def servicio_publicidad():
    cta = dict(l.split("=", 1) for l in (c.SECRETOS / "publicidad-cuenta-servicio-test.env").read_text().splitlines()
               if "=" in l and not l.startswith("#"))
    pref = "PUBLICIDAD_SERVICIO_"
    r = c.http("POST", "/sesiones", cuerpo={"telefonoE164": cta[pref + "TELEFONO"], "credencial": cta[pref + "CLAVE"],
        "huellaDispositivo": f"srv-{uuid.uuid4()}", "plataforma": "WEB",
        "factor": {"tipo": "TOTP", "valor": c.totp_sin_usar(cta[pref + "TOTP_SEMILLA"])}})
    return r["tokenAcceso"]


ver("Cumplimiento no puede disparar el control a mano", c.http("POST", "/cribados", CUM, {"tipoContraparte": "PERSONA_JURIDICA",
    "referenciaId": SOCIO, "razonSocial": "Comercial Ficticia de Prueba SA", "nit": "880000001"}, idem=True), 403, "AP-SEG-01")
r = c.http("POST", "/cribados", servicio_publicidad(), {"tipoContraparte": "PERSONA_JURIDICA", "referenciaId": SOCIO,
    "razonSocial": "Comercial Ficticia de Prueba SA", "nit": "880000001"}, idem=True)
cierto("un control nuevo encuentra la coincidencia", r.estado in (200, 201) and r.get("resultado") == "COINCIDENCIA_POTENCIAL", f"-> {r.estado} {r.get('resultado') or r.get('codigo')}")
cid = r.get("cribadoId")
ver("el oficial la confirma", c.http("POST", f"/cribados/{cid}/resolucion", CUM, {"decision": "CONFIRMADA",
    "fundamento": "Es la misma, caso sintetico", "evidencia": "Documento sintetico revisado"}, idem=True), 200)
c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{SOCIO}' AND tipo='publicidad.socio_frenado' AND estado='PUBLICADO'", lambda v: v == "1", 60)
time.sleep(3)

print("--- 5. frenado: no sale plata")
quieto = saldo()
print("      billetera mientras esta frenado:", {k: v for k, v in billetera().cuerpo.items() if k in ("disponible", "porLiberar", "enRetiro", "enRevision", "retirosHabilitados")})
r = pedir("10.00", es_otro=True)
ver("el retiro se rechaza", r, 409, "AP-CU149-06")
cierto("no se retiene ni se mueve nada", saldo() == quieto, f"{quieto} -> {saldo()}")
env = enviados()
cierto("Cumplimiento ve que solo salio el retiro anterior al freno", env.estado == 200 and len(env["items"]) == ya_enviados + 1, f"-> {env.estado}")

print("--- 6. otra persona libera y sale")
libera = lambda q: c.http("POST", f"/cribados/{cid}/liberacion", q, {"fundamento": "Resolucion judicial sintetica",
    "evidencia": "Expediente sintetico 1"}, idem=True)
ver("quien confirmo no libera", libera(CUM), 403, "AP-CU143-18")
ver("otro oficial libera", libera(CUM2), 200)
c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{SOCIO}' AND tipo='publicidad.socio_liberado' AND estado='PUBLICADO'", lambda v: v == "1", 60)
time.sleep(3)
clave = str(uuid.uuid4())
ver("un importe igual al reciente se frena hasta que se diga que es otro", pedir("10.00"), 422, "AP-CU11-25")
r = pedir("10.00", clave, es_otro=True)
ver("el retiro vuelve a entrar", r, 201)
o2 = r.get("ordenRetiroId")
otra = pedir("10.00", clave, es_otro=True)
cierto("repetir la misma clave devuelve la misma orden", otra.get("ordenRetiroId") == o2, f"-> {otra.estado}")
estado = c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{o2}'", lambda v: v not in ("AUTORIZADA", None), 150)
cierto("el despacho la manda", estado == "EN_PROCESO", str(estado))
pend = c.http("GET", "/contabilidad/retiros-pendientes", TES)
cierto("Tesoreria lo ve como pendiente", pend.estado == 200 and o2 in str(pend.cuerpo), f"-> {pend.estado}")
ver("el proveedor contesta PAGADO", c.http("POST", f"/pagos-de-prueba/retiros/{o2}/desembolso", NEGOCIO, {"resultado": "PAGADO"}, idem=True), 200)
pagado = c.esperar(f"SELECT estado FROM nucleo_financiero.orden_retiro WHERE id='{o2}'", lambda v: v == "PAGADA", 60)
cierto("queda pagado", pagado == "PAGADA", str(pagado))
final = saldo()
cierto("en total salieron 20.00", float(antes[0]) - float(final[0]) == 20 and final[1] == antes[1], f"{antes} -> {final}")
# El asiento se escribe despues del pago: se espera por condicion a que esten los dos.
c.esperar(f"SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id IN (SELECT transaccion_id FROM nucleo_financiero.orden_retiro WHERE id IN ('{o1}','{o2}'))", lambda v: v == "2", 90)
filas = c.sql(f"""SELECT a.numero, k.codigo, m.debe, m.haber FROM nucleo_financiero.asiento_contable a
 JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id JOIN nucleo_financiero.cuenta_contable k ON k.id=m.cuenta_id
 WHERE a.origen_id IN (SELECT transaccion_id FROM nucleo_financiero.orden_retiro WHERE id IN ('{o1}','{o2}')) ORDER BY 1,2""")
for f in filas:
    print(f"      asiento {f[0]:<5} {f[1]:<10} debe {f[2]:>8} haber {f[3]:>8}")
print("      mayor entero:", c.uno("SELECT 'debe='||sum(debe)||' haber='||sum(haber) FROM nucleo_financiero.movimiento_contable"))
cierto("el mayor entero cuadra", c.uno("SELECT sum(debe)-sum(haber) FROM nucleo_financiero.movimiento_contable") in ("0", "0.00"))
fin()
