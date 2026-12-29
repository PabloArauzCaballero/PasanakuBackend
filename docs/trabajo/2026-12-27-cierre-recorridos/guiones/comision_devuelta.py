"""Comision devengada y devuelta (entera y en dos partes) contra el mayor. Datos sinteticos.

    comision_devuelta.py <TMP del stack> devengar|devolver     (reusa los ayudantes de recorridos_t2.py de T2)
El devengo entra por el aviso aportes.comision_de_orden_cobrada (DOBLE de aportes, con su pacto: la orden QR no tiene emision);
la cotizacion, el devengo, el asiento y las devoluciones son de los servicios reales.
"""
import json, os, pathlib, subprocess, sys, time, uuid
FASE = sys.argv[2]
_f = pathlib.Path(os.environ["T2_RECORRIDO"]) / "dinero_p1.py"; _t = _f.read_text(); _t = _t[:_t.index("\nC = {k.replace")]
exec(compile(_t.replace("__file__", repr(str(_f))), str(_f), "exec"), globals())
ESTADO = pathlib.Path(sys.argv[1]) / "comision.json"


def devengar():
    hechos = []
    for i in range(2):
        cot = ok(http("POST", "/comisiones/cotizaciones", tok("c1"), {"codigoTarifario": "GENERAL", "hechoGenerador": "COMPRA_A_ALIADO", "referenciaTipo": "PAGO",
                      "referenciaId": str(uuid.uuid4()), "montoBase": bob("1000.00")}, idem=True), "cotizar")
        uid = c.uno(f"SELECT usuario_id FROM nucleo_financiero.cuenta_billetera WHERE id='{CTA('c1')}'")
        aviso = {"ordenId": str(uuid.uuid4()), "obligacionId": str(uuid.uuid4()), "pagoId": str(uuid.uuid4()), "grupoId": c.uno("SELECT id FROM grupos.grupo ORDER BY id LIMIT 1"), "usuarioId": uid,
                 "cotizacionId": cot["cotizacionId"], "monto": cot["montoTotal"]["monto"], "moneda": "BOB", "cobradoEn": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())}
        linea = f"event_id:{uuid.uuid4()},correlation_id:{uuid.uuid4()}\t{aviso['ordenId']}\t{json.dumps(aviso)}\n"
        subprocess.run(["docker", "exec", "-i", "aportaya-d3-infra-kafka-1", "kafka-console-producer", "--bootstrap-server", "kafka:9092", "--topic",
                        "aportaya.aportes.comision_de_orden_cobrada", "--property", "parse.headers=true", "--property", "parse.key=true"], input=linea, text=True, check=True)
        for _ in range(40):
            d = c.uno(f"SELECT id FROM tarifas.devengo_comision WHERE cotizacion_id='{cot['cotizacionId']}'")
            if d: break
            time.sleep(1)
        print(f"devengo {i + 1}: cotizado {cot['montoTotal']['monto']}; creado {bool(d)}"); hechos.append(d)
    ESTADO.write_text(json.dumps(hechos))


def mayor(d):
    return c.uno("SELECT coalesce(string_agg(linea, ' | ' ORDER BY linea),'sin asiento') FROM (SELECT 'asiento '||a.numero||': '||string_agg(k.codigo||' D='||m.debe||' H='||m.haber, ', ' ORDER BY k.codigo) AS linea "
                 f"FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id JOIN nucleo_financiero.cuenta_contable k ON k.id=m.cuenta_id WHERE a.origen_id='{d}' GROUP BY a.numero) q")


def saldos(d):
    return c.uno("SELECT coalesce(string_agg(codigo||' neto='||neto, ', ' ORDER BY codigo),'-') FROM (SELECT k.codigo, sum(m.debe-m.haber) AS neto FROM nucleo_financiero.asiento_contable a "
                 f"JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id JOIN nucleo_financiero.cuenta_contable k ON k.id=m.cuenta_id WHERE a.origen_id='{d}' GROUP BY k.codigo) q")


def asientos(d):
    return int(c.uno(f"SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id='{d}'"))


def esperar_asientos(d, n):
    for _ in range(45):
        if asientos(d) >= n: break
        time.sleep(1)
    return asientos(d)


def devolver():
    mal = 0

    def comprobar(que, bien, detalle):
        nonlocal mal
        mal += not bien
        print(f"{'BIEN' if bien else 'MAL '} {que}: {detalle}")

    total = {}
    for d in json.loads(ESTADO.read_text()):
        total[d] = c.uno(f"SELECT monto_total FROM tarifas.devengo_comision WHERE id='{d}'")
        comprobar("devengo en el mayor, una vez", esperar_asientos(d, 1) == 1, mayor(d))
    entero, parcial = total
    # precondicion SINTETICA: los datos de facturacion no tienen ruta para cargarlos
    c.sql("INSERT INTO tarifas.datos_facturacion (id,usuario_id,tipo_documento,numero_documento,razon_social,email_envio,es_predeterminado,verificado,actualizado_en) "
          f"SELECT gen_random_uuid(), usuario_id, 'NIT', '1000000001', 'Razon Social de Prueba', 'facturas@aportaya.test', true, true, now() FROM nucleo_financiero.cuenta_billetera b "
          f"WHERE id='{CTA('c1')}' AND NOT EXISTS (SELECT 1 FROM tarifas.datos_facturacion f WHERE f.usuario_id=b.usuario_id)")
    for d in total:
        impuesto = c.uno(f"SELECT monto_impuesto FROM tarifas.devengo_comision WHERE id='{d}'")
        f = http("POST", "/facturas", op("contable"), {"devengoId": d, "montoIva": bob(impuesto)}, idem=True)
        print(f"factura del devengo (fila {c.uno(f"SELECT estado FROM tarifas.devengo_comision WHERE id='{d}'")}): {f.estado} {f.get('codigo') or f.get('estadoFiscal')}")
    mitad = f"{float(total[parcial]) / 2:.2f}"

    def pedir(d, m, k=None):
        return http("POST", f"/comisiones/{d}/devoluciones", op("riesgo1"), {"motivo": "ERROR_DE_TARIFA", "detalle": "Prueba con datos sinteticos", "monto": bob(m),
                    "forma": "COMPENSACION"}, idem=k or nueva())

    def autorizar(i, quien="riesgo2", k=None):
        return http("POST", f"/comisiones/devoluciones/{i}/autorizacion", op(quien), idem=k or nueva())

    for d, importes in ((entero, [total[entero]]), (parcial, [mitad, f"{float(total[parcial]) - float(mitad):.2f}"])):
        for n, m in enumerate(importes, 1):
            s = pedir(d, m)
            comprobar(f"pedir devolucion de {m} de {total[d]}", s.estado == 201, ver(s))
            misma = autorizar(s.get("devolucionId"), "riesgo1")
            comprobar("quien pide no autoriza", 400 <= misma.estado < 500, f"{misma.estado} {misma.get('codigo')}")
            k = nueva(); a = autorizar(s.get("devolucionId"), k=k)
            comprobar("otra persona autoriza", a.estado in (200, 201), ver(a))
            comprobar("un asiento mas por la devolucion", esperar_asientos(d, 1 + n) == 1 + n, saldos(d))
            b = autorizar(s.get("devolucionId"), k=k); time.sleep(8)
            comprobar("repetir la autorizacion no asienta otra vez", asientos(d) == 1 + n, f"{ver(b)}; asientos {asientos(d)}")
        demas = pedir(d, "0.01")
        comprobar("devolver de mas", 400 <= demas.estado < 500, f"{demas.estado} {demas.get('codigo')}")
        comprobar("tras devolver todo, cada cuenta en cero", all(x.endswith("neto=0.00") for x in saldos(d).split(", ")), saldos(d))
        print("mayor:", mayor(d))
    print(f"MAL: {mal}")


globals()[FASE]()
