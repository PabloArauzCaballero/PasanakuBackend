#!/usr/bin/env bash
# Entorno comun del ensayo de caos: reutiliza la libreria del ensayo D3 (arranque/lib.sh: infra, secretos sinteticos,
# compose desplegado) y le cambia SOLO lo necesario para que los limites sean los de TEST. Se hace `source`.
CAOS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
export D3_DIR="${D3_DIR:-${TMPDIR:-/tmp}/aportaya-caos}"
export D3_EVIDENCIA="${D3_EVIDENCIA:-$CAOS_DIR/../../../docs/trabajo/2026-12-24-caos/evidencia}"
source "$CAOS_DIR/../arranque/lib.sh"

# Sin MinIO publicable en algunos entornos (quay.io cerrado): D3_IMAGEN_MINIO permite la real; si no existe, un relleno
# que solo responde el healthcheck. Con el relleno NO se prueba la subida de archivos.
compose_extra() { printf -- '-f %s' despliegue/ensayos/caos/limites-test.yml; }
infra() {
  local extra=()
  docker image inspect "${D3_IMAGEN_MINIO:-datacenter-staging-minio:latest}" >/dev/null 2>&1 \
    || extra=(-f despliegue/ensayos/caos/sin-minio.yml)
  ( cd "$RAIZ" && docker compose -p "$PROYECTO_INFRA" --env-file "$ENVF" -f despliegue/ensayos/arranque/infra.yml -f despliegue/ensayos/caos/infra-caos.yml "${extra[@]}" "$@" )
}
app() {
  ( cd "$RAIZ" && docker compose -p "$PROYECTO_APP" --env-file "$ENVF" -f docker-compose.coolify.yml \
      -f despliegue/ensayos/caos/limites-test.yml "$@" )
}
# Los servicios Java salen del compose desplegado (todo lo que use una imagen aportaya/<x>:test y no sea esquema ni kong):
# una lista escrita a mano ya se quedo atras una vez (conversaciones y kyc no estaban en la del ensayo D3).
servicios_del_compose() {
  sed -n 's/^    image: aportaya\/\([a-z-]*\):test$/\1/p' "$RAIZ/docker-compose.coolify.yml" | grep -vxE 'esquema|kong' | tr '\n' ' '
}

# Variables que el compose de TEST exige hoy y que el ensayo D3 todavia no generaba (sin ellas identidad, entregas, aportes
# y nucleo no arrancan). Valores SINTETICOS de `scripts/generar_compose.py` (los del compose local), salvo las llaves.
eval "original_$(declare -f completar_entorno)"
completar_entorno() {
  original_completar_entorno "$1"
  local f="$1" k v
  while IFS='=' read -r k v; do
    grep -q "^$k=" "$f" || echo "$k=$v" >>"$f"
  done <<VARS
APORTES_WEBHOOK_SECRETO=$(openssl rand -hex 32)
ENTREGAS_LLAVE_CIFRADO_CUENTAS=$(openssl rand -hex 32)
ENTREGAS_STEP_UP_EXIGIDO_DESDE=2026-12-15T00:00:00Z
IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z
MFA_LLAVES=1:$(openssl rand -hex 24)
MFA_LLAVE_VIGENTE=1
SALDO_MAXIMO_BILLETERA_BOB=1000000.00
SALDO_MAXIMO_BILLETERA_USD=150000.00
URL_BACKOFFICE=http://localhost:4200
ENTREGAS_SERVICIO_TOTP_SEMILLA=$(head -c 20 /dev/urandom | base32)
VARS
  # identidad falla cerrado sin clave de firma (ADR-024): TEST la inyecta. RSA sintetica en JWK, solo para este ensayo.
  if ! grep -q "^JWT_CLAVE_FIRMA='" "$f"; then
    sed -i '/^JWT_CLAVE_FIRMA=/d' "$f"
    echo "JWT_CLAVE_FIRMA='$(python3 "$CAOS_DIR/jwk_sintetica.py")'" >>"$f"
  fi
}

# Todos los servicios del compose desplegado, no la lista escrita a mano de lib.sh.
SERVICIOS_NEGOCIO=($(servicios_del_compose))
