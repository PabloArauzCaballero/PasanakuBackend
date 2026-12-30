#!/usr/bin/env python3
"""H14.S1.M1: las operaciones voluntarias (recarga, transferencia, retiro, inversion y rescate) contra la pila local real.

    bash despliegue/ensayos/ciclo_central_stack.sh
    CICLO_SECRETOS=... CICLO_PYLIB=... python3 scripts/ciclo_voluntarias_recorrido.py <salida.txt>

Solo dev y datos sinteticos. Reusa los ayudantes de ciclo_central_recorrido.py. Dobles: buzon, almacen S3, pasarela QR y banco.
"""
import hashlib
import pathlib
import sys
import uuid
from decimal import Decimal

import ciclo_central_recorrido as m

m.B = m.Bitacora(pathlib.Path(sys.argv[1]).resolve())
mal = []


def espera(que, ok, detalle):
    m.B.linea(f"{'BIEN' if ok else 'MAL '} {que}: {detalle}")
    if not ok:
        mal.append(que)


def bob(monto):
    return {"monto": monto, "moneda": "BOB"}


def saldo(tk, cid):
    r = m.http("GET", f"/billetera/{cid}/saldo", token=tk, etiqueta="saldo")
    d = r.get("saldoDisponible") or r.get("disponible")
    return Decimal(d["monto"] if isinstance(d, dict) else str(d))


def descuadrados():
    return m.uno("SELECT count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY asiento_id "
                 "HAVING sum(debe) <> sum(haber)) x")


def evidencia(tk, proposito, cuenta, destino, monto, clave):
    d = m.http("POST", "/sesiones/desafios", token=tk, idem=True, etiqueta=f"step-up {proposito}", cuerpo={
        "proposito": proposito, "ligadura": {"cuentaBilleteraId": cuenta, "instrumentoDestinoId": destino,
                                             "monto": monto, "moneda": "BOB", "claveIdempotencia": clave}})
    v = m.http("POST", f"/sesiones/desafios/{d.get('desafioId')}/verificacion", token=tk, idem=True,
               cuerpo={"factor": {"tipo": "TOTP", "valor": m.totp_sin_usar(m.CTX["semillas_totp"][tk])}}, etiqueta="step-up: codigo")
    return v.get("evidencia")


prep = m.preparar()
for paso in (m.paso1_alta_y_kyc, m.paso2_organizador_y_grupo, m.paso3_participantes, m.paso4_inicio):
    paso(prep)
# quien manda: la organizadora; quien recibe: otra persona de su grupo
_, tk, uid = m.CTX["miembros"][0]
_, tk_b, uid_b = m.CTX["miembros"][-1]
persona = m.CTX["personas"][uid]
gid = m.CTX["grupo"]
cid = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta="billetera").get("cuentaId")
cid_b = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk_b, etiqueta="billetera de quien recibe").get("cuentaId")

m.B.linea("\n## F02 · recarga con confirmacion")
k = str(uuid.uuid4())
cot = m.http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cid, "monto": bob("500.00")}, etiqueta="cotizar")
cuerpo = {"cuentaBilleteraId": cid, "monto": bob("500.00"), "medio": "QR", **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}
rec = m.http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo=cuerpo, etiqueta="recarga")
espera("limite: sin aviso de la pasarela no hay saldo", saldo(tk, cid) == 0, f"saldo={saldo(tk, cid)}")
m.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="aviso de la pasarela (doble)")
m.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="aviso repetido")
m.esperar(f"SELECT saldo_disponible > 0 FROM nucleo_financiero.cuenta_billetera WHERE id = '{cid}'", lambda v: v == "t", 60, 1)
s = saldo(tk, cid)
espera("correcto: acreditada una sola vez", s == Decimal("500.00"), f"saldo={s} con el aviso dos veces")

m.B.linea("\n## F18 · transferencia a otra persona del grupo")
detalle = m.http("GET", f"/grupos/{gid}/detalle", token=tk, etiqueta="detalle del grupo")
part_b = m.uno(f"SELECT id FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{uid_b}'")
dest = m.http("POST", "/billetera/transferencias/destino", token=tk, cuerpo={"tipo": "PARTICIPANTE", "valor": part_b}, etiqueta="a quien va")
if tk not in m.CTX.setdefault("semillas_totp", {}):
    f = m.http("POST", "/sesion/factores/totp", token=tk, etiqueta="enrolar autenticador")
    m.CTX["semillas_totp"][tk] = f["semilla"]
    m.http("POST", f"/sesion/factores/totp/{f['factorId']}/confirmacion", token=tk, cuerpo={"codigo": m.totp_sin_usar(f["semilla"])}, etiqueta="confirmar")
clave = str(uuid.uuid4())
trf = {"cuentaOrigenId": cid, "destino": {"tipo": "PARTICIPANTE", "valor": part_b}, "monto": bob("50.00"), "concepto": "ensayo sintetico"}
sin = m.http("POST", "/billetera/transferencias", token=tk, idem=str(uuid.uuid4()), cuerpo=trf, etiqueta="invalido: sin segundo factor")
espera("invalido: sin segundo factor no sale", sin.estado == 422 and saldo(tk, cid) == Decimal("500.00"), f"{sin.estado} {sin.get('codigo')}")
ev = evidencia(tk, "TRANSFERENCIA", cid, dest.get("destinoDeConfirmacion"), "50.00", clave)
t1 = m.http("POST", "/billetera/transferencias", token=tk, idem=clave, cuerpo={**trf, "evidenciaMfa": ev}, etiqueta="transferir")
t2 = m.http("POST", "/billetera/transferencias", token=tk, idem=clave, cuerpo={**trf, "evidenciaMfa": ev}, etiqueta="transferir (repetida)")
a, b = saldo(tk, cid), saldo(tk_b, cid_b)
espera("correcto: transfiere una vez", t1.estado in (200, 201) and a == Decimal("450.00") and b == Decimal("50.00"),
       f"{t1.estado} {t1.get('codigo')} repetida={t2.estado} origen={a} destino={b}")

m.B.linea("\n## F15 · retiro a la cuenta propia verificada")
espera("precondicion: cuenta de destino verificada", m.cuenta_de_destino(uid, tk), "CU-18 con segundo factor")
cta = m.uno(f"SELECT id FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = '{uid}' ORDER BY es_principal DESC LIMIT 1")
disp = m.http("GET", f"/cuentas-bancarias/{cta}/disponibilidad", token=tk, etiqueta="disponibilidad")
clave = str(uuid.uuid4())
q = m.http("POST", "/billetera/cotizaciones", token=tk, idem=clave, cuerpo={"operacion": "RETIRO", "cuentaBilleteraId": cid, "monto": bob("100.00")}, etiqueta="cotizar retiro")
ret = {"cuentaBilleteraId": cid, "monto": bob("100.00"), "instrumentoDestinoId": cta, **({"cotizacionId": q.get("cotizacionId")} if q.get("cotizacionId") else {})}
ev = evidencia(tk, "RETIRO", cid, cta, "100.00", clave)
r1 = m.http("POST", "/billetera/retiros", token=tk, idem=clave, cuerpo={**ret, "evidenciaMfa": ev}, etiqueta="retirar")
r2 = m.http("POST", "/billetera/retiros", token=tk, idem=clave, cuerpo={**ret, "evidenciaMfa": ev}, etiqueta="retirar (repetido)")
ordenes = m.uno(f"SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = '{cid}'")
a = saldo(tk, cid)
espera("correcto: una sola orden y el saldo sale de disponible", r1.estado in (200, 201, 202) and ordenes == "1" and a == Decimal("350.00"),
       f"{r1.estado} {r1.get('codigo') or r1.get('estado')} repetido={r2.estado} ordenes={ordenes} disponible={a} enfriamiento={disp.get('disponible')}")
grande = str(uuid.uuid4())
ev = evidencia(tk, "RETIRO", cid, cta, "10000.00", grande)
r3 = m.http("POST", "/billetera/retiros", token=tk, idem=grande, cuerpo={**ret, "monto": bob("10000.00"), "evidenciaMfa": ev}, etiqueta="invalido: mas de lo que hay")
espera("invalido: mas de lo que hay", 400 <= r3.estado < 500 and saldo(tk, cid) == a, f"{r3.estado} {r3.get('codigo')}")

m.B.linea("\n## F16/F17 · inversion voluntaria y rescate")
prods = m.http("GET", "/inversiones/productos", token=tk, etiqueta="productos de inversion")
lista = prods.get("productos") or prods.get("items") or (prods.cuerpo if isinstance(prods.cuerpo, list) else [])
m.B.linea(f"  productos: {prods.estado} {prods.get('codigo') or ''} cantidad={len(lista)}")
# Ordenar esta APAGADO por decision del dueno (2026-12-25): se comprueba que se niega y no toca el saldo. Este guion no lo enciende.
# Producto SINTETICO y valido, solo en esta base descartable: sin el, el rechazo seria "no existe" (AP-CU121-01) y no probaria el apagado.
producto, version, texto = str(uuid.uuid4()), str(uuid.uuid4()), "SINTETICO: condiciones de ensayo, no son de ningun aliado."
huella = hashlib.sha256(texto.encode()).hexdigest()
m.sql("INSERT INTO inversiones.producto_inversion (id, codigo, tipo, nombre, emisor, moneda, nivel_riesgo, estado) VALUES "
      f"('{producto}', 'SINTETICO-ENSAYO', 'FONDO', 'Producto sintetico de ensayo', 'SINTETICO', 'BOB', 'BAJO', 'ACTIVO')")
m.sql("INSERT INTO inversiones.version_condiciones (id, producto_inversion_id, numero, dias_rescate, hora_corte, monto_minimo, costos_texto, texto_condiciones,"
      " texto_hash, fuente, fecha_cotizacion, origen_datos, apto_produccion, vigente_desde) VALUES "
      f"('{version}', '{producto}', 1, 1, '12:00', 1.00, 'SINTETICO', '{texto}', '{huella}', 'SINTETICO: ensayo local', now(), 'SINTETICO', false, now())")
antes = saldo(tk, cid)
orden = m.http("POST", "/inversiones/ordenes", token=tk, idem=True, etiqueta="invalido: ordenar con la inversion apagada", cuerpo={
    "cuentaBilleteraId": cid, "productoCodigo": "SINTETICO-ENSAYO", "monto": bob("10.00"), "versionCondicionesId": version, "textoHash": huella})
espera("invalido: ordenar apagado se niega y no retiene saldo",
       orden.estado == 422 and orden.get("codigo") == "AP-CU121-09" and saldo(tk, cid) == antes, f"{orden.estado} {orden.get('codigo')}")

m.B.linea("\n## cuadre")
espera("el libro cuadra", descuadrados() == "0", f"asientos descuadrados={descuadrados()}")
m.B.linea(f"\nMAL: {len(mal)} {mal}")
sys.exit(1 if mal else 0)
