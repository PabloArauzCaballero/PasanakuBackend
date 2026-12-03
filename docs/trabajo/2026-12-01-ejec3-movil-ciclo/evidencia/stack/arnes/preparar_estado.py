# EJEC-3x2: el contenedor de la nube se reinicia y el estado de los pasos 1-3 (ya recorridos POR LA UI en h1x-paso1..3)
# se pierde. Este guion lo RE-CREA por API con los pasos P1-P3 del guion existente (scripts/ciclo_central_recorrido.py),
# sin modificarlo en disco: solo cambia, en memoria, el rango del celular sintetico (+5917000xxxx, el mismo del arnes) para
# que la pantalla de ingreso de la app lo acepte (el guion usa +591001xxxxx, que no es un celular boliviano).
# Escribe sec/persona.json (fuera del repo) con lo que la UI necesita. Sin datos reales: todo sintetico.
import json, pathlib, sys, types

RAIZ = pathlib.Path("/home/user/PasanakuBackend")
fuente = (RAIZ / "scripts/ciclo_central_recorrido.py").read_text()
viejo = '"+591001" + f"{secrets.randbelow(10**5):05d}"'
assert viejo in fuente, "el guion cambio: revisar el rango del celular"
cc = types.ModuleType("cc"); cc.__file__ = str(RAIZ / "scripts/ciclo_central_recorrido.py")
exec(compile(fuente.replace(viejo, '"+5917000" + f"{secrets.randbelow(10**4):04d}"'), cc.__file__, "exec"), cc.__dict__)
sec = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/claude-0/arnes/sec")
sec.mkdir(parents=True, exist_ok=True)
cc.B = cc.Bitacora(sec / "bitacora-preparar.txt")
prep = cc.preparar()
for nombre, fn in cc.PASOS[:3]:
    fn(prep)
n = cc.CTX["nuevo"]
gid = cc.CTX["grupo"]
persona = {"cel": n["tel"][4:], "clave": prep["clave"], "grupo": cc.uno(f"SELECT nombre FROM grupos.grupo WHERE id = '{gid}'"),
           "grupoId": gid, "uid": n["uid"],
           "participantes": [{"cel": tel[4:], "uid": uid} for tel, (_, uid) in cc.CTX["participantes"].items()]}
(sec / "persona.json").write_text(json.dumps(persona))
print("veredictos:", [(p, e) for p, e, _ in cc.B.resultados])
print("grupo", gid[:8], "cupos", cc.uno(f"SELECT count(*) FILTER (WHERE estado='OCUPADO') || '/' || count(*) FROM grupos.cupo WHERE grupo_id = '{gid}'"))
