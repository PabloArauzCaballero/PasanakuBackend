#!/usr/bin/env bash
# Con la infra ya arriba: (re)crea los servicios que falten o cambiaron, sin tocar la base ni Kafka.
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$AQUI/entorno.sh"
cd "$RAIZ" || exit 2
generar_entorno
set -a; source "$ENVF"; set +a
app up -d gateway "${SERVICIOS_NEGOCIO[@]}" 2>&1 | enmascarar | grep -iE "error|unhealthy|failed" | head
esperar_sanos "${D3_TOPE_S:-900}" gateway "${SERVICIOS_NEGOCIO[@]}"; rc=$?
for s in gateway "${SERVICIOS_NEGOCIO[@]}"; do echo "$s: $(estado_salud "$s")"; done
exit $rc
