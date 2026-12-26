# Se carga con «.»; pide S. Lo que usan las pruebas de los guiones del servidor.
export INTEGRACION_POSTGRES=aportaya-postgres INTEGRACION_KAFKA=aportaya-kafka; PY=$S/pase/venv/bin/python
q() { docker exec -i aportaya-postgres psql -U pasanaku -d "${2:-pasanaku}" -tAc "$1"; }
cuenta() { q "select 'usuarios '||(select count(*) from identidad.usuario)||' · asientos '||(select count(*) from nucleo_financiero.asiento_contable)||' · debe '||(select sum(debe) from nucleo_financiero.movimiento_contable)||' · haber '||(select sum(haber) from nucleo_financiero.movimiento_contable)" "${1:-pasanaku}"; }
etapa() { bash "$S/servidor/etapa.sh" "$@"; }
abierto() { for _ in $(seq 60); do /usr/bin/curl -sf http://127.0.0.1:18080/api/v1/version && { echo; return; }; sleep 1; done; echo "NO ABRE"; }
operar() { (cd "$S" && ARBOL=$S/pase/${1:-w-viejo} timeout 90 $PY -u transferencia.py 2>&1 | grep -E "MAL|mal$|Error" | head -5); }
