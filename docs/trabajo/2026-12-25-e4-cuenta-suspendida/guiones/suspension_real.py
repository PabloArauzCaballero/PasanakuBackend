#!/usr/bin/env python3
"""H1.S3.M3: suspender, responder, pagar y volver, contra identidad (E17), aportes y nucleo (E1) REALES.

    bash despliegue/ensayos/ciclo_central_stack.sh
    CICLO_SECRETOS=... CICLO_PYLIB=... python3 guiones/suspension_real.py <salida.txt>

Solo dev, datos sinteticos. Reusa los ayudantes de scripts/ciclo_central_recorrido.py.
"""
import datetime as dt
import json
import os
import pathlib
import sys
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as m  # noqa: E402

m.OPERADORES["fraude"] = ("OPCICLOFRA", "+59100009111", "FRAUD_ANALYST")
m.OPERADORES["seguridad"] = ("OPCICLOSEG", "+59100009112", "RESPONSABLE_SEGURIDAD")
salida = pathlib.Path(sys.argv[1])
m.B = m.Bitacora(salida)
mal = []


def espera(que, ok, detalle):
    m.B.linea(f"{'BIEN' if ok else 'MAL '} {que}: {detalle}")
    if not ok:
        mal.append(que)


prep = m.preparar()
for paso in (m.paso1_alta_y_kyc, m.paso2_organizador_y_grupo, m.paso3_participantes, m.paso4_inicio):
    paso(prep)
gid = m.CTX["grupo"]
m.esperar(f"SELECT count(*) FROM aportes.obligacion_aporte o JOIN grupos.periodo p ON p.id = o.periodo_id WHERE p.grupo_id = '{gid}'",
          lambda v: v not in (None, "", "0"), 120, 2)
nombre, tk, uid = m.CTX["miembros"][-1]
persona = m.CTX["personas"][uid]
obligacion = m.uno(f"SELECT o.id FROM aportes.obligacion_aporte o JOIN grupos.periodo p ON p.id = o.periodo_id "
                   f"JOIN grupos.participante x ON x.grupo_id = p.grupo_id AND x.usuario_id = '{uid}' "
                   f"JOIN grupos.cupo c ON c.participante_id = x.id AND c.id = o.cupo_id "
                   f"WHERE p.grupo_id = '{gid}' AND o.estado = 'PENDIENTE' LIMIT 1")
# Saldo ANTES de la suspension: cargar queda cerrado para la cuenta restringida (CU-134 A-4).
cid = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk, etiqueta="billetera").get("cuentaId")
k, monto = str(uuid.uuid4()), {"monto": "100.00", "moneda": "BOB"}
cot = m.http("POST", "/billetera/cotizaciones", token=tk, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cid, "monto": monto}, etiqueta="cotizar")
rec = m.http("POST", "/billetera/recargas", token=tk, idem=k, cuerpo={"cuentaBilleteraId": cid, "monto": monto, "medio": "QR",
             **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="recarga")
m.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=tk, idem=True, etiqueta="pagar QR de prueba (doble de pasarela)")

m.B.linea("\n## suspender")
tok_fraude, _ = m.ingresar(prep["ops"]["fraude"][0], prep["clave"], prep["huella"], prep["ops"]["fraude"][1], etiqueta="FRAUD_ANALYST")
antes = m.http("GET", "/identidad/medidas-cuenta/mia", token=tk, etiqueta="limite: sin medida")
espera("limite: sin medida", antes.estado == 200 and antes.get("hayMedida") is False, f"{antes.estado} hayMedida={antes.get('hayMedida')}")
propuesta = {"causal": "CUENTA_COMPROMETIDA", "medida": "SUSPENSION_TEMPORAL", "cautelar": True,
             "motivo": "Ensayo sintetico: ingresos desde dos lugares incompatibles en la misma hora.",
             "evidencias": [{"descripcion": "Registro sintetico del ensayo"}],
             "hechosParaLaPersona": {"relacionConCumplimiento": "NINGUNA",
                                     "texto": "El ensayo sintetico registro ingresos a tu cuenta que no reconocemos. Contanos si fuiste vos."}}
p = m.http("POST", f"/identidad/participantes/{uid}/medidas", token=tok_fraude, idem=True, cuerpo=propuesta, etiqueta="proponer suspension cautelar")
exp = p.get("expedienteId") or p.get("id")
espera("correcto: proponer", p.estado == 201 and bool(exp), f"{p.estado} {p.get('codigo') or p.get('estado')}")

if os.environ.get("PARA_PANTALLA"):  # la respuesta y el pago los hace la app (pantalla.cjs); aca solo queda la cuenta suspendida
    destino = pathlib.Path(os.environ["PARA_PANTALLA"])
    destino.write_text(json.dumps({"tel": persona["tel"], "clave": prep["clave"], "exp": exp, "obligacion": obligacion}))
    destino.chmod(0o600)
    sys.exit(1 if mal else 0)
m.B.linea("\n## responder, con la sesion restringida")
tk2, _ = m.ingresar(persona["tel"], prep["clave"], prep["huella"], etiqueta="ingresa la persona suspendida",
                    **({"semilla": m.CTX.get("semillas_totp", {}).get(tk)} if m.CTX.get("semillas_totp", {}).get(tk) else {}))
import base64  # noqa: E402
claims = json.loads(base64.urlsafe_b64decode(tk2.split(".")[1] + "=="))
espera("correcto: la sesion nueva es RESTRINGIDO", claims.get("alcance") == "RESTRINGIDO", f"alcance={claims.get('alcance')}")
mia = m.http("GET", "/identidad/medidas-cuenta/mia", token=tk2, etiqueta="mi medida")
espera("correcto: ve su medida", mia.estado == 200 and mia.get("hayMedida") is True,
       f"{mia.estado} estado={mia.get('estado')} campos={sorted(mia.cuerpo)}")
otra = m.http("GET", "/billetera/transferencias/destino", token=tk2, etiqueta="invalido: ruta cerrada")
otra = m.http("POST", "/billetera/recargas", token=tk2, idem=True, cuerpo={"cuentaBilleteraId": cid, "monto": monto, "medio": "QR"}, etiqueta="invalido: cargar suspendida")
espera("invalido: cargar queda cerrado", otra.estado == 403, f"{otra.estado} {otra.get('codigo')}")
corto = m.http("POST", f"/identidad/medidas-cuenta/{exp}/descargo", token=tk2, idem=True, cuerpo={"argumento": "no"}, etiqueta="invalido: descargo corto")
espera("invalido: descargo demasiado corto", corto.estado == 400, f"{corto.estado} {corto.get('codigo')}")
d = m.http("POST", f"/identidad/medidas-cuenta/{exp}/descargo", token=tk2, idem=True,
           cuerpo={"argumento": "Respuesta sintetica del ensayo: fui yo, ingrese desde otro equipo durante un viaje."}, etiqueta="descargo")
espera("correcto: responde", d.estado == 200, f"{d.estado} {d.get('codigo') or d.get('estado')}")

m.B.linea("\n## pagar la cuota suspendida, con saldo")
clave = str(uuid.uuid4())
pago = m.http("POST", f"/aportes/obligaciones/{obligacion}/pago-con-saldo", token=tk2, idem=clave, cuerpo={}, etiqueta="paga la cuota")
dup = m.http("POST", f"/aportes/obligaciones/{obligacion}/pago-con-saldo", token=tk2, idem=clave, cuerpo={}, etiqueta="duplicado")
espera("correcto: paga", pago.estado in (200, 201), f"{pago.estado} {pago.get('codigo') or pago.get('estadoPago')}")
m.esperar(f"SELECT estado = 'PAGADO' FROM aportes.obligacion_aporte WHERE id = '{obligacion}'", lambda v: v == "t", 90, 2)
# El estado de un pago con saldo vive en su historial de solo agregar (R-BIL-30).
filas = m.sql(f"SELECT o.estado, (SELECT count(*) FROM aportes.pago q JOIN aportes.historial_estado_pago h ON h.pago_id = q.id "
              f"WHERE q.obligacion_id = o.id AND h.estado_nuevo = 'ACREDITADO'), (SELECT count(*) FROM aportes.pago WHERE obligacion_id = o.id) "
              f"FROM aportes.obligacion_aporte o WHERE o.id = '{obligacion}'")[0]
espera("limite: un solo pago acreditado aunque se repita", filas == ["PAGADO", "1", "1"], f"obligacion={filas[0]} acreditados={filas[1]} pagos={filas[2]} dup={dup.estado}")

m.B.linea("\n## volver")
tok_seg, _ = m.ingresar(prep["ops"]["seguridad"][0], prep["clave"], prep["huella"], prep["ops"]["seguridad"][1], etiqueta="RESPONSABLE_SEGURIDAD")
misma = m.http("POST", f"/identidad/medidas-cuenta/{exp}/decision", token=tok_fraude, idem=True,
               cuerpo={"resultado": "DESESTIMADA", "fundamento": "Ensayo sintetico: quien propone no decide.", "evidenciaMfa": "x"}, etiqueta="invalido: decide quien propuso")
espera("invalido: quien propone no decide", misma.estado == 403, f"{misma.estado} {misma.get('codigo')}")
def evidencia_de_decision():
    ev = m.http("POST", "/sesiones/desafios", token=tok_seg, idem=True, cuerpo={"proposito": "ADMIN", "audiencia": "aportaya-identidad",
                "acto": "DECIDIR_MEDIDA", "recurso": exp}, etiqueta="step-up del decisor")
    v = m.http("POST", f"/sesiones/desafios/{ev.get('desafioId')}/verificacion", token=tok_seg, idem=True,
               cuerpo={"factor": {"tipo": "TOTP", "valor": m.totp_sin_usar(prep["ops"]["seguridad"][1])}}, etiqueta="step-up: codigo")
    return v.get("evidencia")


def decidir(etiqueta):
    return m.http("POST", f"/identidad/medidas-cuenta/{exp}/decision", token=tok_seg, idem=True,
                  cuerpo={"resultado": "DESESTIMADA", "fundamento": "Ensayo sintetico: el descargo explica los ingresos.",
                          "razonesParaLaPersona": "Revisamos tu respuesta del ensayo sintetico y los ingresos quedan explicados.",
                          "evidenciaMfa": evidencia_de_decision()}, etiqueta=etiqueta)


pronto = decidir("invalido: decidir con el plazo de descargo abierto")
espera("invalido: no se decide sin vencer el plazo", pronto.estado == 422 and pronto.get("codigo") == "AP-CU134-07", f"{pronto.estado} {pronto.get('codigo')}")
# Precondicion SINTETICA (97.5.4): el plazo son dias habiles; se envejece el expediente en esta base descartable.
m.sql(f"UPDATE identidad.expediente_medida_cuenta SET propuesta_en = now() - interval '40 days', notificada_en = now() - interval '39 days', "
      f"fecha_limite_descargo = now() - interval '30 days' WHERE id = '{exp}'")
dec = decidir("desestimar")
espera("correcto: se levanta", dec.estado == 200, f"{dec.estado} {dec.get('codigo') or dec.get('estado')}")
tk3, _ = m.ingresar(persona["tel"], prep["clave"], prep["huella"], etiqueta="vuelve a ingresar")
claims = json.loads(base64.urlsafe_b64decode(tk3.split(".")[1] + "=="))
despues = m.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=tk3, etiqueta="usa la billetera otra vez")
espera("correcto: vuelve", claims.get("alcance") != "RESTRINGIDO" and despues.estado == 200, f"alcance={claims.get('alcance')} billetera={despues.estado}")
m.B.linea(f"\nMAL: {len(mal)} {mal}")
sys.exit(1 if mal else 0)
