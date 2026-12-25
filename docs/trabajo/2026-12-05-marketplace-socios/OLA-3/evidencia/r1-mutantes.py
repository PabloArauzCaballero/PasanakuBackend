"""R1 · mutantes de R-CHT-01 (N-1, serie) y R-CHT-07 (N-2). Cada uno se inyecta después del BEGIN de
h3-invariantes.sql (todo queda en ROLLBACK) y tiene que producir al menos un FAIL.
Uso: python3 -I r1-mutantes.py <h3-invariantes.sql> <docs/Restricciones.md>   (PG* en el entorno)."""
import re, subprocess, sys
inv, restr = open(sys.argv[1]).read(), open(sys.argv[2]).read()

def funcion(nombre):
    m = re.search(r"CREATE OR REPLACE FUNCTION conversaciones\." + nombre + r"\(\).*?\$\$ LANGUAGE plpgsql;", restr, re.S)
    return m.group(0)

MUTANTES = {
    "M19 boleto: consumo sin mirar vence_en": funcion("fn_cht_boleto_un_uso").replace("now() > OLD.vence_en", "false"),
    "M20 boleto: sin tg_boleto_tiempo_real_emision": "DROP TRIGGER tg_boleto_tiempo_real_emision ON conversaciones.boleto_tiempo_real;",
    "M21 denuncia: sin tg_denuncia_mensaje_bloquea_purga": "DROP TRIGGER tg_denuncia_mensaje_bloquea_purga ON conversaciones.denuncia_mensaje;",
    # R2 H-1: la denuncia no se reabre ni se mueve por UPDATE.
    "M22 denuncia: trigger solo BEFORE INSERT (como en R1)": "DROP TRIGGER tg_denuncia_mensaje_bloquea_purga ON conversaciones.denuncia_mensaje; CREATE TRIGGER tg_denuncia_mensaje_bloquea_purga BEFORE INSERT ON conversaciones.denuncia_mensaje FOR EACH ROW EXECUTE FUNCTION conversaciones.fn_cht_denuncia_bloquea_purga();",
    "M23 denuncia: se puede reabrir": funcion("fn_cht_denuncia_bloquea_purga").replace("OLD.estado <> 'ABIERTA' AND", "false AND"),
    "M24 denuncia: se puede mover de mensaje": funcion("fn_cht_denuncia_bloquea_purga").replace("NEW.mensaje_chat_id IS DISTINCT FROM OLD.mensaje_chat_id", "false"),
}
vivos = 0
for nombre, sql in MUTANTES.items():
    assert ("false" in sql) or ("DROP" in sql), nombre
    assert sql != funcion("fn_cht_denuncia_bloquea_purga") or "M2" not in nombre, nombre
    script = inv.replace("BEGIN;\n", "BEGIN;\n" + sql + "\n", 1)
    out = subprocess.run(["psql", "-X", "-q", "-A", "-t", "-f", "-"], input=script, capture_output=True, text=True).stdout
    fails = [l for l in out.splitlines() if "|FAIL" in l]
    total = out.strip().splitlines()[-1]
    estado = "MUERTO" if fails else "VIVO"
    vivos += not fails
    print(f"{nombre}: pass|fail = {total} → {estado}")
    for l in fails:
        print("    mata:", l.split("|")[1])
sys.exit(1 if vivos else 0)
