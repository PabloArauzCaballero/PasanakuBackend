# Verificación del paso 2: estado del grupo creado por la UI (SOLO LECTURA de la base) + límite (misma Idempotency-Key ->
# mismo grupoId) e inválido (cupos=2) por API, con la sesión de la organizadora creada en el paso 1.
import importlib.util, json, pathlib, sys, uuid
spec = importlib.util.spec_from_file_location("cc", "/home/user/recorrido/scripts/ciclo_central_recorrido.py")
cc = importlib.util.module_from_spec(spec); spec.loader.exec_module(cc)
cc.B = cc.Bitacora(pathlib.Path("/tmp/claude-0/arnes/sec/bitacora-grupo.txt"))
sec = json.load(open("/tmp/claude-0/arnes/sec/persona.json")); gid = sys.argv[1]
print("base: grupo.estado =", cc.esperar(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'", lambda v: v == "ABIERTO_A_INSCRIPCION", 60))
print("base: cupos =", cc.uno(f"SELECT count(*) FROM grupos.cupo WHERE grupo_id = '{gid}'"), "· monto =", cc.uno(f"SELECT monto_aporte || ' ' || moneda FROM grupos.grupo WHERE id = '{gid}'"))
r = cc.http("POST", "/sesiones", cuerpo={"telefonoE164": "+591" + sec["cel"], "credencial": sec["clave"], "huellaDispositivo": "ejec3x-arnes", "plataforma": "WEB"}, etiqueta="sesion organizadora")
tok = r["tokenAcceso"]
g = {"nombre": "Limite idem " + uuid.uuid4().hex[:4], "montoAporte": {"monto": "100.00", "moneda": "BOB"}, "periodicidad": "SEMANAL", "cupos": 4, "diaCobro": 5,
     "modalidadTurnos": "SORTEO_ALEATORIO", "fechaDeInicio": cc.dt.date.today().replace(day=1).isoformat()}
g["fechaDeInicio"] = (cc.dt.date.today() + cc.dt.timedelta(days=7)).isoformat()
k = str(uuid.uuid4())
a = cc.http("POST", "/grupos", token=tok, cuerpo=g, cabeceras={"Idempotency-Key": k}, etiqueta="LIMITE crear (1)")
b = cc.http("POST", "/grupos", token=tok, cuerpo=g, cabeceras={"Idempotency-Key": k}, etiqueta="LIMITE crear (2) misma clave")
print("LIMITE misma Idempotency-Key:", a.estado, b.estado, "mismo grupoId:", a.get("grupoId") == b.get("grupoId"))
i = cc.http("POST", "/grupos", token=tok, idem=True, cuerpo={**g, "cupos": 2}, etiqueta="INVALIDO cupos=2")
print("INVALIDO cupos=2 ->", i.estado, i.get("codigo"))
