# EJEC-3x2 · H1.S2.M5b — recrea en la base NUEVA el estado previo al paso 4 (grupo 3/4 con reglamento firmado), reusando el
# guion EXISTENTE (scripts/ciclo_central_recorrido.py: alta, subir_fotos, aprobar, paso2, paso3) por API. Sin el ensayo de caída
# del almacén (paso1_alta_y_kyc desconecta el doble s3mock; acá el almacén es MinIO real). Personas SINTÉTICAS del guion.
# Los datos de sesión quedan en sec/estado.json (fuera del repo, 600); la bitácora del guion enmascara PII.
import importlib.util, json, os, pathlib, sys
spec = importlib.util.spec_from_file_location("cc", "/home/user/recorrido/scripts/ciclo_central_recorrido.py")
cc = importlib.util.module_from_spec(spec); spec.loader.exec_module(cc)
SEC = pathlib.Path(os.environ.get("SEC", "sec")); SEC.mkdir(exist_ok=True)
cc.B = cc.Bitacora(pathlib.Path(sys.argv[1]))
prep = cc.preparar()
tel_cum, sem_cum = prep["ops"]["cumplimiento"]
cc.CTX["tok_cum"], _ = cc.ingresar(tel_cum, prep["clave"], prep["huella"], sem_cum, etiqueta="sesion OFICIAL_CUMPLIMIENTO")
n = cc.alta(prep, "futura organizadora"); cc.subir_fotos(n); ok = cc.aprobar(n)
cc.B.linea(f"  organizadora: KYC {ok.estado} {ok.get('estado')}")
cc.CTX["nuevo"] = n; cc.CTX.setdefault("personas", {})[n["uid"]] = n
cc.paso2_organizador_y_grupo(prep)
cc.paso3_participantes(prep)
gid = cc.CTX["grupo"]
estado = {"grupo": gid, "clave": prep["clave"],
          "organizadora": {k: n[k] for k in ("tel", "uid", "correo", "nombre", "doc")},
          "participantes": [{k: p[k] for k in ("tel", "uid", "correo", "nombre", "doc")} for u, p in cc.CTX["personas"].items() if u != n["uid"]]}
f = SEC / "estado.json"; f.write_text(json.dumps(estado)); os.chmod(f, 0o600)
q_est = f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'"
q_cup = f"SELECT count(*) FILTER (WHERE estado = 'OCUPADO') || '/' || count(*) FROM grupos.cupo WHERE grupo_id = '{gid}'"
cc.B.linea(f"  base: grupo.estado = {cc.uno(q_est)}")
cc.B.linea(f"  base: cupos ocupados/total = {cc.uno(q_cup)}")
for p, e, d in cc.B.resultados:
    cc.B.linea(f"| {p} | {e} | {d} |")
