"""Ciclo de grupo iniciado con aportes grandes: un aporte mas una transferencia que solo sumados cruzan el umbral, y entrega del pozo
completo. Envuelve scripts/ciclo_central_recorrido.py de dev. Datos sinteticos; base descartable.

    correr con el envoltorio del ciclo ya importado: `grupo_umbral.correr(c)`; ver evidencia/grupo-umbral.txt
"""
import base64, hashlib, hmac, inspect, struct, time, uuid

APORTE, RECARGA, TRANSFERENCIA = "4000.00", "6000.00", "3000.00"


def totp(semilla, usados=set()):
    k = base64.b32decode(semilla + "=" * (-len(semilla) % 8))
    while (paso := int(time.time()) // 30) in usados:
        time.sleep(1)
    usados.add(paso)
    h = hmac.new(k, struct.pack(">Q", paso), hashlib.sha1).digest()
    o = h[-1] & 15
    return f"{(struct.unpack('>I', h[o:o + 4])[0] & 0x7fffffff) % 10**6:06d}"


def registros(c, uid):
    return c.uno("SELECT coalesce(string_agg(formulario||' '||concepto_operacion||' monto='||monto||' acumulado_usd='||monto_acumulado_ventana, ' ; ' "
                 f"ORDER BY registrada_en),'ninguno') FROM cumplimiento.registro_operacion_relevante WHERE usuario_id='{uid}'")


def transferir(c, prep):
    (n_de, tk, uid), (n_a, tk_a, _) = c.CTX["miembros"][1], c.CTX["miembros"][2]
    c.B.linea(f"## P5u · {n_de}: aporte {APORTE} ya pagado; ahora transfiere {TRANSFERENCIA}")
    time.sleep(20)  # lo esperado antes de transferir es que NO haya registro de transferencia: no hay condicion que esperar
    c.B.linea(f"    registros antes: {registros(c, uid)}")
    cta = c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk).get("cuentaId")
    k = str(uuid.uuid4()); monto = {"monto": RECARGA, "moneda": "BOB"}
    cot = c.http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cta, "monto": monto})
    rec = c.http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cta, "monto": monto, "medio": "QR",
                 **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})})
    c.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True)
    f = c.http("POST", "/sesion/factores/totp", token=tk)
    conf = c.http("POST", f"/sesion/factores/totp/{f.get('factorId')}/confirmacion", token=tk, cuerpo={"codigo": totp(f.get("semilla"))})
    cta_a = c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk_a).get("cuentaId")
    importe = {"monto": TRANSFERENCIA, "moneda": "BOB"}
    qr = c.http("POST", "/billetera/qr", token=tk_a, idem=True, cuerpo={"cuentaBilleteraId": cta_a, "modalidad": "DINAMICO", "monto": importe, "concepto": "Prueba"})
    lectura = c.http("POST", "/billetera/qr/lecturas", token=tk, cuerpo={"contenido": qr.get("contenido")})
    kp = str(uuid.uuid4())
    d = c.http("POST", "/sesiones/desafios", token=tk, idem=True, cuerpo={"proposito": "PAGO_QR", "ligadura": {"cuentaBilleteraId": cta,
               "instrumentoDestinoId": lectura.get("destinoDeConfirmacion"), "monto": TRANSFERENCIA, "moneda": "BOB", "claveIdempotencia": kp}})
    v = c.http("POST", f"/sesiones/desafios/{d.get('desafioId')}/verificacion", token=tk, cuerpo={"factor": {"tipo": "TOTP", "valor": totp(f.get("semilla"))}})
    pago = c.http("POST", "/billetera/qr/pagos", token=tk, idem=kp, cuerpo={"contenido": qr.get("contenido"), "cuentaOrigenId": cta, "monto": importe,
                  "evidenciaMfa": v.get("evidencia")})
    c.B.linea(f"    TOTP {conf.estado}; pago al QR de {n_a}: {pago.estado} {pago.get('codigo') or pago.get('estado') or ''}")
    for _ in range(60):
        if "TRANSFERENCIA_BILLETERA" in registros(c, uid):
            break
        time.sleep(1)
    r = registros(c, uid)
    c.B.linea(f"    registros despues: {r}")
    c.B.veredicto("P5u", "PASS" if pago.estado == 201 and "TRANSFERENCIA_BILLETERA" in r else "FAIL", f"transferencia {pago.estado}; registro al sumar aporte+transferencia")


def entregas(c):
    for fila in c.sql(f"SELECT t.orden_asignado, e.estado, e.monto_bolsa_bruto, e.monto_neto_a_entregar FROM entregas.entrega_fondo e JOIN grupos.turno t ON t.entrega_id=e.id "
                      f"WHERE e.grupo_id='{c.CTX['grupo']}' ORDER BY 1"):
        c.B.linea(f"    turno {fila[0]}: {fila[1]} bruto={fila[2]} neto={fila[3]}")


def correr(c, args):
    for nombre in [n for n, f in vars(c).items() if inspect.isfunction(f) and f.__module__ == c.__name__]:
        fuente = inspect.getsource(getattr(c, nombre))
        if '"100.00"' in fuente or '"150.00"' in fuente:
            exec(fuente.replace('"100.00"', f'"{APORTE}"').replace('"150.00"', f'"{RECARGA}"'), c.__dict__)
    c.PASOS_DEL_CICLO[:] = [(n, getattr(c, f.__name__)) for n, f in c.PASOS_DEL_CICLO]  # la lista ya apuntaba a las funciones sin parchar
    i = [n for n, _ in c.PASOS_DEL_CICLO].index("P5")
    c.PASOS_DEL_CICLO.insert(i + 1, ("P5u", lambda prep: transferir(c, prep)))
    original = c.main
    c.sys.argv = [c.__file__, "--ciclo-completo", *args]
    try:
        return original()
    finally:
        c.B.linea("## entregas del grupo")
        entregas(c)
