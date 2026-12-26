#!/usr/bin/env python3
"""T2 · el dinero entero, parte 2: aportes de un grupo y entrega del turno; el pago se repite y el aviso del banco se reenvia por Kafka (el mismo, y una copia con otro id).   con_factor.py dinero_entero_grupo.py <TMP>"""
import json, pathlib, subprocess, sys, time, uuid
import ciclo_central_recorrido as c
TMP = pathlib.Path(sys.argv[1]); c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos"; (TMP / "entero").mkdir(exist_ok=True); B = c.B = c.Bitacora(TMP / "entero" / f"{time.strftime('%H%M%S')}.txt"); mal = []
def paso(q, bien, d): print(f"==> {q}: {'PASS' if bien else 'FAIL'} — {d}", flush=True); bien or mal.append(q)
prep = c.preparar()
for n, fn in c.PASOS[:8]: fn(prep)     # P1 a P6 y el cuadre: P5 ya repite el pago de un aporte con la misma clave
g = c.CTX["grupo"]; ob = f"SELECT count(*), count(*) FILTER (WHERE o.estado='PAGADO') FROM aportes.obligacion_aporte o JOIN grupos.cupo k ON k.id=o.cupo_id WHERE k.grupo_id='{g}' AND o.periodo_id='{c.CTX['periodos'][0]}'"
print("  aportes del periodo 1 (total, pagados):", c.sql(ob)[0])
en, est = c.sql(f"SELECT id, estado FROM entregas.entrega_fondo WHERE grupo_id='{g}' AND estado IN ('ENTREGADA','CONFIRMADA')")[0]
def foto(): return c.sql(f"SELECT (SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id='{en}'), (SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_tipo='ENTREGA'), (SELECT coalesce(sum(m.debe),0) FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id WHERE a.origen_tipo='ENTREGA'), (SELECT count(*) || ' movimientos' FROM nucleo_financiero.movimiento_billetera)")[0]
evs = c.sql(f"SELECT id, payload FROM entregas.evento_dominio WHERE tipo='entregas.desembolso_acreditado' AND payload::text LIKE '%{en}%'"); a = foto()
def kafka(eid, cuerpo):
    h = f"event_id:{eid},correlation_id:{uuid.uuid4()},type:entregas.desembolso_acreditado"; subprocess.run(["docker", "exec", "-i", "aportaya-kafka", "kafka-console-producer", "--bootstrap-server", "kafka:9092", "--topic", "aportaya.entregas.desembolso_acreditado", "--property", "parse.key=true", "--property", "parse.headers=true", "--property", "key.separator=~", "--property", "headers.delimiter=~"], input=f"{h}~{en}~{cuerpo}\n", text=True, check=True, capture_output=True)
for i, p in evs: kafka(i, p); kafka(uuid.uuid4(), p)
time.sleep(15); b = foto(); log = subprocess.run(["docker", "logs", "--since", "2m", "aportaya-nucleo-financiero"], capture_output=True, text=True); vio = (log.stdout + log.stderr).count("(entregas.desembolso_acreditado) -> YA_APLICADA"); paso("entrega del turno", len(evs) == 1 and str(a[0]) == "1" and a == b and vio >= 2, f"queda {est}; avisos del banco {len(evs)}; (ordenes, asientos de entrega, su importe, movimientos de billetera) {a}; reenviado el mismo aviso y una copia con otro id: {b}, el núcleo contestó YA_APLICADA {vio} veces")
print("RESULTADO:", "FALLA " + str(mal) if mal else "PASA"); sys.exit(bool(mal))
