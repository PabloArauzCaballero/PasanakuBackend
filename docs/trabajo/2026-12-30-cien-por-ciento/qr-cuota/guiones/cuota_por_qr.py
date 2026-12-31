"""El ciclo de grupo iniciado de `grupo_umbral.py`, con las cuotas de los periodos 1 y 3 pagadas por QR externo en vez de saldo (la del 2 la paga P7, con saldo).

Envuelve scripts/ciclo_central_recorrido.py y docs/trabajo/2026-12-27-cierre-recorridos/guiones/grupo_umbral.py. La pasarela es el
doble del repo (regla 65): el aviso firmado entra por el camino real de CU-100. Datos sinteticos; base descartable.

    bash despliegue/ensayos/ciclo_central_stack.sh          # y aportes con CUOTA_POR_QR_HABILITADO=true y su vigencia
    python3 docs/trabajo/2026-12-30-cien-por-ciento/qr-cuota/guiones/cuota_por_qr.py <carpeta de evidencia>
"""
import hashlib
import hmac
import json
import pathlib
import sys
import time
import urllib.error
import urllib.request
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[5]
sys.path[:0] = [str(RAIZ / "scripts"), str(RAIZ / "docs/trabajo/2026-12-27-cierre-recorridos/guiones")]
import ciclo_central_recorrido as c  # noqa: E402
import grupo_umbral  # noqa: E402

SECRETO_LOCAL = b"secreto-local-del-webhook-de-aportes-no-es-el-real"  # el del compose local, no un secreto real
MAL: list[str] = []


def exigir(condicion: bool, que: str) -> None:
    c.B.linea(f"    [{'OK' if condicion else 'MAL'}] {que}")
    if not condicion:
        MAL.append(que)


def aviso_firmado(referencia: str, evento: str, monto: str) -> tuple[int, dict]:
    """El aviso que mandaria la pasarela, firmado con el secreto local, por la ruta publica del webhook."""
    cuerpo = json.dumps({"evento": "pago.acreditado", "idEvento": evento, "referenciaProveedor": referencia, "monto": monto, "moneda": "BOB"})
    ts = str(int(time.time()))
    firma = hmac.new(SECRETO_LOCAL, f"{ts}.{cuerpo}".encode(), hashlib.sha256).hexdigest()
    r = c.http("POST", "/pagos/webhooks/QR_INTEROP", cuerpo=cuerpo, texto=True, cabeceras={"X-Firma": firma, "X-Timestamp": ts, "X-Request-Id": str(uuid.uuid4())},
               etiqueta=f"aviso firmado por {monto}")
    return r.estado, r.cuerpo if isinstance(r.cuerpo, dict) else {}


def orden(tk: str, oid: str, clave: str, etiqueta: str):
    return c.http("POST", f"/aportes/obligaciones/{oid}/orden-de-cobro", token=tk, idem=clave, cuerpo={}, etiqueta=etiqueta)


def pagar_por_qr(nombre: str, tk: str, oid: str, tok_adm: str) -> dict:
    clave = str(uuid.uuid4())
    o = orden(tk, oid, clave, f"CU-21 QR de la cuota de {nombre}")
    ref = o.get("referencia")
    av = c.http("POST", "/qr/simulador/avisos-de-pago", token=tok_adm, cuerpo={"referenciaProveedor": ref}, etiqueta="aviso de la pasarela (doble)")
    c.esperar(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{oid}'", lambda v: v == "PAGADO", 30)
    return {"estado": o.estado, "clave": clave, "orden": o, "aviso": av, "referencia": ref, "pagoId": av.get("pagoId")}


def pagar_cuota(nombre: str, tk: str, oid: str) -> bool:
    """Reemplaza al pago con saldo de los periodos 2 y 3."""
    prep = c.CTX["prep"]
    adm, _ = c.ingresar(prep["ops"]["admin"][0], prep["clave"], prep["huella"], prep["ops"]["admin"][1], etiqueta="sesion ADMIN_PLATAFORMA")
    p = pagar_por_qr(nombre, tk, oid, adm)
    return p["estado"] in (200, 201) and p["aviso"].get("estado") == "PROCESADO"


def paso5_por_qr(prep: dict) -> None:
    B, gid, per = c.B, c.CTX["grupo"], c.CTX["periodos"][0]
    B.linea("\n## P5 · cuota del periodo 1 por QR externo (todas)")
    c.CTX["prep"] = prep
    adm, _ = c.ingresar(prep["ops"]["admin"][0], prep["clave"], prep["huella"], prep["ops"]["admin"][1], etiqueta="sesion ADMIN_PLATAFORMA")
    c.CTX["tok_adm"] = adm
    c.esperar(f"SELECT count(*) FROM aportes.obligacion_aporte WHERE grupo_id = '{gid}' AND periodo_id = '{per}' AND tipo = 'APORTE_PERIODICO'",
              lambda v: v is not None and int(v) >= int(c.CTX["cupos_ini"]), 60)
    obls = dict(c.sql(f"SELECT participante_id, id FROM aportes.obligacion_aporte WHERE grupo_id = '{gid}' AND periodo_id = '{per}' AND tipo = 'APORTE_PERIODICO'"))
    part = dict(c.sql(f"SELECT usuario_id, id FROM grupos.participante WHERE grupo_id = '{gid}'"))
    marca = c.uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    cuotas = [(n, tk, obls[part[uid]]) for n, tk, uid in c.CTX["miembros"]]

    nombre, tk, oid = cuotas[0]
    _, tk_ajeno, _ = cuotas[1]
    clave = str(uuid.uuid4())
    a = orden(tk, oid, clave, "orden nueva")
    b = orden(tk, oid, clave, "DUPLICADO misma clave")
    d = orden(tk, oid, str(uuid.uuid4()), "DUPLICADO otra clave")
    exigir(a.estado == 201 and b.estado == 200 and d.estado == 200 and a.get("ordenCobroId") == b.get("ordenCobroId") == d.get("ordenCobroId"),
           f"dos pedidos dan la misma orden ({a.estado}/{b.estado}/{d.estado})")
    exigir(a.get("monto") == {"monto": c.CTX["monto_aporte"], "moneda": "BOB"} or a.get("monto", {}).get("monto") == f"{c.Decimal(c.CTX['monto_aporte']):.2f}",
           f"la orden es la cuota, sin comision: {a.get('monto')}")
    ajena = orden(tk_ajeno, oid, str(uuid.uuid4()), "INVALIDO la cuota ajena")
    exigir(ajena.estado == 422 and ajena.get("codigo") == "AP-CU21-06", f"cuota ajena -> {ajena.estado} {ajena.get('codigo')}")
    sin = c.http("POST", f"/aportes/obligaciones/{oid}/orden-de-cobro", idem=True, cuerpo={}, etiqueta="INVALIDO sin sesion")
    exigir(sin.estado == 401, f"sin sesion -> {sin.estado}")
    campos = c.http("POST", f"/aportes/obligaciones/{oid}/orden-de-cobro", token=tk, idem=True, cuerpo={"monto": {"monto": "1.00", "moneda": "BOB"}},
                    etiqueta="INVALIDO el cliente dicta el importe")
    exigir(campos.estado == 400, f"importe dictado por el cliente -> {campos.estado}")
    st, r = aviso_firmado(a.get("referencia"), f"monto-distinto-{uuid.uuid4()}", "1.00")
    exigir(st == 200 and r.get("estado") == "SIN_APLICAR", f"importe distinto no acredita: {st} {r.get('estado')}")
    exigir(c.uno(f"SELECT estado FROM aportes.obligacion_aporte WHERE id = '{oid}'") == "PENDIENTE", "la cuota sigue PENDIENTE tras el importe distinto")

    pagos = []
    for n, t, o in cuotas:
        pagos.append((n, o, pagar_por_qr(n, t, o, adm)))
    rep = c.http("POST", "/qr/simulador/avisos-de-pago", token=adm, cuerpo={"referenciaProveedor": pagos[0][2]["referencia"]}, etiqueta="DUPLICADO del aviso")
    filas = c.uno(f"SELECT count(*) FROM aportes.pago WHERE obligacion_id = '{oid}'")
    exigir(rep.get("estado") == "DUPLICADO" and filas == "1", f"el mismo aviso dos veces acredita una vez: {rep.get('estado')}, {filas} pago")
    ya = orden(tk, oid, str(uuid.uuid4()), "INVALIDO pedir QR de una cuota pagada")
    exigir(ya.estado == 422 and ya.get("codigo") == "AP-CU21-01", f"cuota pagada -> {ya.estado} {ya.get('codigo')}")
    estados = c.sql(f"SELECT estado, saldo_pendiente FROM aportes.obligacion_aporte WHERE periodo_id = '{per}'")
    exigir(all(e == ["PAGADO", "0.00"] for e in estados), f"obligaciones: {estados}")
    canales = c.sql(f"SELECT p.canal, count(*) FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id WHERE o.periodo_id = '{per}' GROUP BY 1")
    exigir(canales == [["QR_INTEROPERABLE", str(len(cuotas))]], f"canales de los pagos: {canales}")
    c.esperar(f"""SELECT count(*) FROM nucleo_financiero.asiento_contable a WHERE a.numero > {marca} AND a.glosa IN
                  (SELECT 'Aporte cobrado, pago ' || p.id FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id WHERE o.periodo_id = '{per}')""",
              lambda v: v is not None and int(v) >= len(pagos), 60)
    asientos = c.mayor_desde(marca, "asientos de la cuota 1 por QR")
    exigir(bool(asientos) and all(x[3] == x[4] for x in asientos), f"{len(asientos)} asientos, debe = haber en cada uno")
    B.veredicto("P5", "PASS" if not MAL else "FAIL", f"cuota 1 por QR externo en {len(cuotas)}/{c.CTX['cupos_ini']} cupos; comprobaciones MAL = {len(MAL)}")
    if MAL:
        raise c.Detener()


def con_autenticador_ya_enrolado() -> None:
    """P5u enrola el autenticador de una persona; P8 lo necesita con la sesion renovada. Sin esto intenta enrolarlo otra vez."""
    semillas: dict[str, str] = {}
    http, cuenta = c.http, c.cuenta_de_destino

    def recordar(metodo, ruta, *a, **k):
        r = http(metodo, ruta, *a, **k)
        token = a[0] if a else k.get("token")
        uid = next((u for _, tk, u in c.CTX.get("miembros", []) if tk == token), None)
        if ruta == "/sesion/factores/totp" and r.estado == 201 and uid:
            semillas[uid] = r.get("semilla")
        return r

    def con_semilla(uid, tk):
        if uid in semillas:
            c.CTX.setdefault("semillas_totp", {})[tk] = semillas[uid]
        return cuenta(uid, tk)

    c.http, c.cuenta_de_destino = recordar, con_semilla


if __name__ == "__main__":
    con_autenticador_ya_enrolado()
    # grupo_umbral reescribe los importes de las funciones del recorrido: la nuestra entra antes y sin literales.
    c.paso5_por_qr = c.paso5_aportes = paso5_por_qr
    c.pagar_cuota = pagar_cuota
    c.PASOS[:] = [(n, paso5_por_qr if n == "P5" else f) for n, f in c.PASOS]
    c.PASOS_DEL_CICLO[:] = c.PASOS[:9] + [("P8", c.paso8_ciclo_completo)]
    rc = grupo_umbral.correr(c, ["--evidencia", sys.argv[1]])
    c.B.linea(f"\nCUOTA POR QR: {len(MAL)} MAL · recorrido rc={rc}")
    sys.exit(rc or (1 if MAL else 0))
