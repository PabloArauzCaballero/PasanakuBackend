#!/usr/bin/env bash
# Ensayo de ALR-33 y ALR-34 (falta o sobra plata en custodia) contra la base real, con el evaluador entrando como rol_alarmas.
#
#   CONTENEDOR=mi-postgres bash despliegue/ensayos/alarmas/ensayo_custodia.sh
#
# Usa un PostgreSQL 16 ya levantado en Docker que tenga este repo montado en /repo. Crea su propia base y la borra al salir: los
# asientos quedan confirmados para que el evaluador, que abre su propia sesion, los vea. Todo dato es sintetico.
set -u
CT="${CONTENEDOR:-aportaya-postgres}"
BASE="ensayo_custodia_$$"
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
SALIDA="$(mktemp)"
FALLAS=0

sql() { docker exec -i "$CT" psql -v ON_ERROR_STOP=1 -q -tA -U pasanaku -d "$BASE" "$@"; }
trap 'rm -f "$SALIDA"; docker exec "$CT" dropdb -U pasanaku --if-exists --force "$BASE"' EXIT

docker exec "$CT" createdb -U pasanaku "$BASE" || exit 3
sql -f /repo/sql/aplicar.sql > "$SALIDA" 2>&1 || { tail -5 "$SALIDA"; exit 4; }
sql -f /repo/sql/60_semillas/sembrar.sql > "$SALIDA" 2>&1 || { tail -5 "$SALIDA"; exit 5; }

# asiento <debe> <haber> <monto>: por el libro, para que el saldo lo mueva el trigger (R-CTB-22).
asiento() {
  sql -v debe="$1" -v haber="$2" -v monto="$3" <<'SQL' || exit 6
BEGIN;
SELECT gen_random_uuid() AS id \gset
INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
VALUES (:'id', now(), 'Ensayo de alarma', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO');
INSERT INTO nucleo_financiero.movimiento_contable (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
SELECT gen_random_uuid(), :'id', c.id, CASE WHEN c.codigo = :'debe' THEN :'monto'::numeric ELSE 0 END,
       CASE WHEN c.codigo = :'haber' THEN :'monto'::numeric ELSE 0 END, 'BOB', 'Ensayo de alarma'
  FROM nucleo_financiero.cuenta_contable c WHERE c.codigo IN (:'debe', :'haber');
COMMIT;
SQL
}

# espera <que se ensaya> <ALR-33> <ALR-34>: cuenta como el modo continuo, que es el que se despliega.
espera() {
  python3 -B - "$REPO/despliegue/alertas" \
    "docker exec -i -e PGOPTIONS=-crole=rol_alarmas $CT psql -U pasanaku -d $BASE" > "$SALIDA" 2>&1 <<'PY'
import sys
sys.path.insert(0, sys.argv[1])
import yaml, evaluar_alarmas as ev
config = yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))
print(*(ev.contar(sys.argv[2], None, r, config, {k: str(v) for k, v in config["parametros"].items()}) for r in config["reglas"] if r["id"] in ("ALR-33", "ALR-34")))
PY
  if [ "$(cat "$SALIDA")" = "$2 $3" ]; then
    echo "OK     $1: ALR-33=$2 ALR-34=$3"
  else
    echo "FALLA  $1: debia dar «$2 $3» y dio «$(tail -1 "$SALIDA")»"; FALLAS=$((FALLAS + 1))
  fi
}

espera "libro vacio" 0 0
asiento 1.1.01 2.1.01 1000.00
asiento 2.1.01 4.1.01 87.00
espera "cuadrado, con una comision cobrada" 0 0
asiento 1.2.02 2.1.03 60.00
asiento 2.1.03 1.1.01 60.00
espera "el fondo cubrio una cuota sin tener plata: falta" 1 0
asiento 1.1.01 2.1.03 60.00
asiento 1.1.01 2.1.03 100.00
espera "el fondo, con plata, cubrio una cuota y el moroso todavia no pago" 0 0
asiento 1.1.02 1.2.02 60.00
espera "el moroso pago y la plata va en camino" 0 0
asiento 2.1.03 1.1.01 190.00
espera "el fondo gasto 30 mas de lo que tenia: no tapa el faltante" 1 0
asiento 1.1.01 2.1.03 190.00
asiento 5.1.01 1.1.01 0.01
espera "falta un centavo" 1 0
asiento 1.1.01 5.1.01 0.02
espera "sobra un centavo" 0 1
asiento 5.1.01 1.1.01 0.01
espera "contraasiento: vuelve a cuadrar" 0 0

[ "$FALLAS" = 0 ] && echo "ENSAYO DE CUSTODIA: PASS" || echo "ENSAYO DE CUSTODIA: FAIL ($FALLAS)"
exit $((FALLAS > 0))
