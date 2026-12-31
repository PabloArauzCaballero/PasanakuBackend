#!/usr/bin/env python3
"""Otra persona desestima la medida del expediente que dejo `PARA_PANTALLA`. Envejece el plazo (precondicion sintetica)."""
import json
import pathlib
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as m  # noqa: E402

m.OPERADORES["seguridad"] = ("OPCICLOSEG", "+59100009112", "RESPONSABLE_SEGURIDAD")
m.B = m.Bitacora(pathlib.Path(sys.argv[2]))
exp = json.loads(pathlib.Path(sys.argv[1]).read_text())["exp"]
prep = m.preparar()
tel, semilla = prep["ops"]["seguridad"]
tok, _ = m.ingresar(tel, prep["clave"], prep["huella"], semilla, etiqueta="RESPONSABLE_SEGURIDAD")
m.sql(f"UPDATE identidad.expediente_medida_cuenta SET propuesta_en = now() - interval '40 days', notificada_en = now() - interval '39 days', "
      f"fecha_limite_descargo = now() - interval '30 days' WHERE id = '{exp}'")
ev = m.http("POST", "/sesiones/desafios", token=tok, idem=True, cuerpo={"proposito": "ADMIN", "audiencia": "aportaya-identidad",
            "acto": "DECIDIR_MEDIDA", "recurso": exp}, etiqueta="step-up")
v = m.http("POST", f"/sesiones/desafios/{ev.get('desafioId')}/verificacion", token=tok, idem=True,
           cuerpo={"factor": {"tipo": "TOTP", "valor": m.totp_sin_usar(semilla)}}, etiqueta="codigo")
r = m.http("POST", f"/identidad/medidas-cuenta/{exp}/decision", token=tok, idem=True,
           cuerpo={"resultado": "DESESTIMADA", "fundamento": "Ensayo sintetico: el descargo explica los ingresos.",
                   "razonesParaLaPersona": "Revisamos tu respuesta del ensayo sintetico y los ingresos quedan explicados.",
                   "evidenciaMfa": v.get("evidencia")}, etiqueta="desestimar")
print(f"decision: {r.estado} {r.get('codigo') or r.get('estado')}")
sys.exit(0 if r.estado == 200 else 1)
