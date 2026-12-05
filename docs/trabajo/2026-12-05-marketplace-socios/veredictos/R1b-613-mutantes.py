"""Mutantes R1b #613: uno por cada caso nuevo de h1-invariantes.sql (hallazgo R1-2)."""
import re, subprocess, sys
SUITE = sys.argv[1]
def psql(*a, entrada=None):
    return subprocess.run(["psql", "-X", "-q", "-At", *a], input=entrada, text=True, capture_output=True)
FN = psql("-c", "SELECT pg_get_functiondef('publicidad.fn_pub_resena_inmutable'::regproc)").stdout
def fn(viejo, nuevo):
    assert viejo in FN, viejo
    return FN.replace(viejo, nuevo, 1) + ";"
CK = ("ALTER TABLE publicidad.resena_compra DROP CONSTRAINT ck_resena_compra_respuesta; "
      "ALTER TABLE publicidad.resena_compra ADD CONSTRAINT ck_resena_compra_respuesta CHECK ("
      "(respuesta_socio IS NULL AND respondida_por IS NULL AND clave_respuesta IS NULL) OR "
      "(respuesta_socio IS NOT NULL AND respondida_por IS NOT NULL AND clave_respuesta IS NOT NULL));")
MUT = {
 "B1 tupla del trigger sin respondida_por": fn("(NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta)",
       "(NEW.respuesta_socio, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_en, OLD.clave_respuesta)"),
 "B2 tupla del trigger sin respondida_en": fn("(NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta)",
       "(NEW.respuesta_socio, NEW.respondida_por, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.clave_respuesta)"),
 "B3 CHECK de respuesta sin respondida_en": CK,
}
def correr(m):
    r = psql("-v", "ON_ERROR_STOP=1", entrada="\\set ON_ERROR_STOP on\nBEGIN;\n" + m + "\n\\i " + SUITE + "\n")
    if r.returncode: return None, r.stderr.strip().splitlines()[-1:]
    tot = [l for l in r.stdout.splitlines() if re.fullmatch(r"\d+\|\d+", l)][-1]
    falla = [l for l in r.stdout.splitlines() if l.count("|") == 3 and "|FAIL" in l]
    return tuple(map(int, tot.split("|"))), falla
b, _ = correr("SELECT 1;"); print(f"sin mutante: {b[0]} PASS | {b[1]} FAIL"); ok = b[1] == 0
for n, m in MUT.items():
    res, f = correr(m)
    if res is None: print(n, "ERROR", f); ok = False; continue
    print(f"{n}: {res[0]}|{res[1]} -> {'MUERE' if res[1] else 'SOBREVIVE'} ; {'; '.join(x[:80] for x in f)}"); ok = ok and res[1] > 0
print("RESULTADO:", "todos mueren" if ok else "HAY VIVOS"); sys.exit(0 if ok else 1)
