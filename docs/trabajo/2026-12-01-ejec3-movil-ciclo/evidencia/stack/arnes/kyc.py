# Aprueba el KYC de la persona dada de alta POR LA UI, con la sesion de un OFICIAL_CUMPLIMIENTO sintetico,
# reusando el guion existente (scripts/ciclo_central_recorrido.py: preparar/ingresar/http). La base solo se LEE.
import importlib.util, json, pathlib, sys
spec = importlib.util.spec_from_file_location("cc", "/home/user/recorrido/scripts/ciclo_central_recorrido.py")
cc = importlib.util.module_from_spec(spec); spec.loader.exec_module(cc)
cc.B = cc.Bitacora(pathlib.Path("/tmp/claude-0/arnes/sec/bitacora-kyc.txt"))
uid = sys.argv[1]
prep = cc.preparar()
tel, sem = prep["ops"]["cumplimiento"]
cc.CTX["tok_cum"], _ = cc.ingresar(tel, prep["clave"], prep["huella"], sem, etiqueta="sesion OFICIAL_CUMPLIMIENTO")
ver = cc.uno(f"SELECT id FROM identidad.verificacion_kyc WHERE usuario_id = '{uid}' ORDER BY 1 DESC LIMIT 1")
print("verificacion:", ver[:8] + "…")
tok_p, _ = cc.ingresar("+59171000002", prep["clave"], prep["huella"], etiqueta="sesion participante sembrada")
inv = cc.http("POST", f"/identidad/verificaciones/{ver}/decision", token=tok_p, cuerpo={"decision": "APROBAR"}, idem=True, etiqueta="INVALIDO decide una participante")
print("INVALIDO participante decide ->", inv.estado, inv.get("codigo"))
ok = cc.aprobar({"ver": ver})
print("CU-02 aprobar ->", ok.estado, ok.get("estado"))
print("base:", cc.sql(f"SELECT v.estado, v.revisada_por IS NOT NULL, u.nivel_kyc, u.estado FROM identidad.verificacion_kyc v JOIN identidad.usuario u ON u.id = v.usuario_id WHERE v.id = '{ver}'"))
