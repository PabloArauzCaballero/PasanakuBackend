# Paso 5 (EJEC-3x2), alrededor del aporte HECHO POR LA UI (paso5.js):
#   pre  : marca del mayor + recarga de saldo por API para cada integrante (CU-11 + QR de PRUEBA = doble de la pasarela de dev)
#   post : (1) aviso QR_INTEROP del doble de la pasarela, como el guion; (2) DUPLICADO: el MISMO pedido que mando la app
#          (misma Idempotency-Key, capturada del navegador) repetido por API; (3) INVALIDOS: monto distinto con la misma clave,
#          y otra persona pagando la cuota ajena; (4) mayor desde la marca, con cuadre; (5) base.
# Reusa scripts/ciclo_central_recorrido.py sin modificarlo. Todo sintetico. La base solo se LEE.
import importlib.util, json, pathlib, sys, uuid
spec = importlib.util.spec_from_file_location("cc", "/home/user/PasanakuBackend/scripts/ciclo_central_recorrido.py")
cc = importlib.util.module_from_spec(spec); spec.loader.exec_module(cc)
SEC = pathlib.Path("/tmp/claude-0/arnes/sec")
cc.B = cc.Bitacora(SEC / f"bitacora-paso5-{sys.argv[1]}.txt")
sec = json.loads((SEC / "persona.json").read_text())
prep = cc.preparar()
gid = sec["grupoId"]
miembros = [sec["cel"]] + [p["cel"] for p in sec["participantes"]]
est = json.loads((SEC / "paso5-estado.json").read_text()) if (SEC / "paso5-estado.json").exists() else {}

if sys.argv[1] == "pre":
    est["marca"] = cc.uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    print("marca del mayor (ultimo asiento antes del paso 5):", est["marca"])
    for cel in miembros:
        tk, _ = cc.ingresar("+591" + cel, prep["clave"], prep["huella"], etiqueta="sesion integrante")
        cta = cc.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta="billetera")
        k = str(uuid.uuid4()); monto = {"monto": "150.00", "moneda": "BOB"}
        cot = cc.http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cta["cuentaId"], "monto": monto}, etiqueta="cotizar recarga")
        rec = cc.http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cta["cuentaId"], "monto": monto, "medio": "QR",
                      **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="CU-11 recarga")
        pq = cc.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="pagar QR de prueba (doble)")
        print(f"recarga Bs 150 ({cel[-2:]}): cotizacion {cot.estado} · recarga {rec.estado} · QR de prueba {pq.estado}")
    est["marca_post_recarga"] = cc.uno("SELECT coalesce(max(numero), 0) FROM nucleo_financiero.asiento_contable")
    print("marca del mayor tras las recargas:", est["marca_post_recarga"])
    (SEC / "paso5-estado.json").write_text(json.dumps(est))

if sys.argv[1] == "post":
    pedidos = [json.loads(l) for l in (SEC / "paso5-pedidos.jsonl").read_text().splitlines() if l.strip()]
    tok_adm, _ = cc.ingresar(prep["ops"]["admin"][0], prep["clave"], prep["huella"], prep["ops"]["admin"][1], etiqueta="sesion ADMIN_PLATAFORMA")
    for pd in pedidos:
        ref = cc.uno(f"SELECT referencia_proveedor FROM aportes.pago WHERE id = '{pd['respuesta']['pagoId']}'")
        if ref:
            a = cc.http("POST", "/qr/simulador/avisos-de-pago", token=tok_adm, cuerpo={"referenciaProveedor": ref}, etiqueta="aviso QR_INTEROP (doble)")
            print(f"aviso de la pasarela (doble) {pd['cel'][-2:]}: {a.estado} {a.get('estado')}")
    pd = pedidos[0]
    tk, _ = cc.ingresar("+591" + pd["cel"], prep["clave"], prep["huella"], etiqueta="sesion de quien pago por la UI")
    ruta = pd["url"].split("/api/v1", 1)[1]
    d = cc.http("POST", ruta, token=tk, idem=pd["clave"], cuerpo=pd["cuerpo"], etiqueta="DUPLICADO: mismo pedido y misma Idempotency-Key que la app")
    oid = ruta.split("/")[3]
    filas = cc.uno(f"SELECT count(*) FROM aportes.pago WHERE obligacion_id = '{oid}'")
    print(f"DUPLICADO (LIMITE): {d.estado} pagoId igual={d.get('pagoId') == pd['respuesta']['pagoId']} esNuevo={d.get('esNuevo')} · filas aportes.pago de esa obligacion={filas}")
    otro = {**pd["cuerpo"], "monto": {"monto": "1.00", "moneda": "BOB"}}
    i1 = cc.http("POST", ruta, token=tk, idem=pd["clave"], cuerpo=otro, etiqueta="INVALIDO: misma clave, otro monto")
    print(f"INVALIDO misma clave con otro cuerpo: {i1.estado} {i1.get('codigo')}")
    tk2, _ = cc.ingresar("+591" + pedidos[1]["cel"], prep["clave"], prep["huella"], etiqueta="sesion de otra integrante") if len(pedidos) > 1 else (None, None)
    if tk2:
        i2 = cc.http("POST", ruta, token=tk2, idem=True, cuerpo=pd["cuerpo"], etiqueta="INVALIDO: pagar la cuota de otra persona")
        print(f"INVALIDO pagar la cuota ajena: {i2.estado} {i2.get('codigo')}")
    i3 = cc.http("POST", ruta, token=tk, cuerpo=pd["cuerpo"], etiqueta="INVALIDO sin Idempotency-Key")
    print(f"INVALIDO sin Idempotency-Key: {i3.estado} {i3.get('codigo')}")
    filas2 = cc.uno(f"SELECT count(*) FROM aportes.pago WHERE obligacion_id = '{oid}'")
    print(f"filas aportes.pago de esa obligacion tras duplicado e invalidos = {filas2}")
    print("\n## base: obligaciones de la cuota 1 (participante, estado, pagado, pendiente)")
    for f in cc.sql(f"SELECT left(participante_id::text,8), estado, monto_pagado, saldo_pendiente FROM aportes.obligacion_aporte WHERE grupo_id = '{gid}' ORDER BY 1"):
        print("  ", " | ".join(f))
    print("\n## mayor desde la marca tras las recargas (solo los asientos del aporte)")
    cc.esperar(f"SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE numero > {est['marca_post_recarga']}", lambda v: v is not None and int(v) >= len(pedidos), 45)
    cc.mayor_desde(est["marca_post_recarga"], "asientos del aporte hecho por la UI")
    print("\n".join(l for l in (SEC / "bitacora-paso5-post.txt").read_text().splitlines() if l.startswith("  mayor") or l.startswith("    ") ))
    print("\n## mayor de las recargas previas (contexto)")
    for f in cc.sql(f"SELECT a.numero, a.origen_tipo, sum(m.debe), sum(m.haber) FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id WHERE a.numero > {est['marca']} AND a.numero <= {est['marca_post_recarga']} GROUP BY 1,2 ORDER BY 1"):
        print("   ", " | ".join(f), "CUADRA" if f[2] == f[3] else "DESCUADRA")
