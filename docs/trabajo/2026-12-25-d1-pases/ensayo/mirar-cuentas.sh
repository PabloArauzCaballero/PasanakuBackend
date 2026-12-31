# mirar_cuentas <repo git> <commit>: corre SOLO la comprobacion del guion nuevo contra Coolify. No construye ni despliega nada.
mirar_cuentas() (
  T=$(mktemp -d); git -C "$1" show "$2:docker-compose.coolify.yml" > "$T/compose.yml"
  git -C "$1" show "$2:despliegue/host/reconstruir-si-cambio.sh" | sed -n '/^TOPE_DOCKER=/p; /^con_tope() {/,/^}/p; /^leer_cuentas_de_coolify() {/,/^}/p; /^revisar_cuentas() {/,/^}/p' > "$T/control.sh"
  marca() { echo "$*"; }
  . "$T/control.sh" && type revisar_cuentas >/dev/null 2>&1 || { echo "PARAR: el pase no trae este control"; exit 1; }
  docker exec coolify php artisan tinker --execute='echo "aplicacion 13: ".(\App\Models\Application::find(13)?->name ?? "NO EXISTE");'; echo
  e=$(revisar_cuentas "$T/compose.yml") && [ -z "$e" ] && echo SEGUIR || echo "PARAR: $e"
)
