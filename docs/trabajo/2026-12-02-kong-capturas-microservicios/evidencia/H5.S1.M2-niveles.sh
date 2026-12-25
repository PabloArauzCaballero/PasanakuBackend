#!/usr/bin/env bash
# H5.S1.M2 — los tres niveles del contrato contra el Schema Registry REAL (autocontenido: arma las variantes desde el
# esquema extraido del codigo, no desde archivos sueltos en /tmp).
#   R=http://<ip-del-contenedor>:8081 bash docs/.../evidencia/H5.S1.M2-niveles.sh [tipo]
# Por omision usa entregas.cuenta_destino_registrada: uno de los dos eventos que REV-G encontro descartados en silencio.
set -u
R=${R:-http://schema-registry:8081}
T=${1:-entregas.cuenta_destino_registrada}
RAIZ=$(cd "$(dirname "$0")/../../../.." && pwd)
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
REAL=aportaya.$T-value; P=prueba-g2.$T-value
python3 - "$RAIZ/contratos/esquemas-eventos/$T.json" "$W" <<'PY'
import json, sys, copy
base = json.load(open(sys.argv[1])); w = sys.argv[2]
def cuerpo(e): return {"schemaType": "JSON", "schema": json.dumps(e, ensure_ascii=False, indent=2) + "\n"}
def guardar(n, e): json.dump(cuerpo(e), open(f"{w}/{n}.json", "w"))
# n0 = el MISMO texto que sube `registrar` (para que el id coincida)
json.dump({"schemaType": "JSON", "schema": open(sys.argv[1]).read()}, open(f"{w}/n0.json", "w"))
n1 = copy.deepcopy(base); n1["properties"]["observacionG2"] = {"type": "string"}; guardar("n1", n1)  # opcional nuevo
n2a = copy.deepcopy(base); quitado = n2a["required"][0]; del n2a["properties"][quitado]; n2a["required"].remove(quitado); guardar("n2a", n2a)
n2b = copy.deepcopy(base); campo = next(k for k, v in base["properties"].items() if v.get("type") == "string")
n2b["properties"][campo] = {"type": "integer"}; guardar("n2b", n2b)
open(f"{w}/bw.json", "w").write('{"compatibility":"BACKWARD"}')
print(f"# variantes: limite = +observacionG2 (opcional) · invalido a = sin «{quitado}» (obligatorio) · invalido b = «{campo}» string->integer")
PY
H='Content-Type: application/vnd.schemaregistry.v1+json'
c(){ echo "\$ curl -X $1 \$R$2${3:+ -d @$(basename "$3")}"; if [ -n "${3:-}" ]; then curl -s -w '  -> HTTP %{http_code}\n' -X "$1" -H "$H" "$R$2" -d @"$3"; else curl -s -w '  -> HTTP %{http_code}\n' -X "$1" -H "$H" "$R$2"; fi; }
echo "## Subject real: $REAL (registrado por scripts/registrar_esquemas.py registrar)"
c GET /subjects/$REAL/versions
c GET /config/$REAL
echo; echo "## NIVEL CORRECTO — el mismo esquema otra vez: compatible y MISMO id (idempotente), sin version nueva"
c POST "/compatibility/subjects/$REAL/versions/latest?verbose=true" "$W/n0.json"
c POST /subjects/$REAL/versions "$W/n0.json"
c GET /subjects/$REAL/versions
echo; echo "## NIVEL LIMITE — campo OPCIONAL nuevo: compatible BACKWARD -> version 2 (en una copia: el real no se ensucia)"
c PUT /config/$P "$W/bw.json"
c POST /subjects/$P/versions "$W/n0.json"
c POST "/compatibility/subjects/$REAL/versions/latest?verbose=true" "$W/n1.json"
c POST /subjects/$P/versions "$W/n1.json"
c GET /subjects/$P/versions
echo; echo "## NIVEL INVALIDO a — campo OBLIGATORIO quitado: 409"
c POST "/compatibility/subjects/$REAL/versions/latest?verbose=true" "$W/n2a.json"
c POST /subjects/$REAL/versions "$W/n2a.json"
echo; echo "## NIVEL INVALIDO b — tipo cambiado (string -> integer): 409"
c POST "/compatibility/subjects/$REAL/versions/latest?verbose=true" "$W/n2b.json"
c POST /subjects/$REAL/versions "$W/n2b.json"
echo; echo "## El subject real quedo intacto"
c GET /subjects/$REAL/versions
echo; echo "## Limpieza de la copia (soft + hard delete)"
c DELETE /subjects/$P
c DELETE "/subjects/$P?permanent=true"
