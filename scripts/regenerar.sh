#!/usr/bin/env bash
# Regenera TODO lo generado que se versiona y dice que cambio. Para correr antes de subir.
#
#   bash scripts/regenerar.sh            todo
#   bash scripts/regenerar.sh --rapido   sin los clientes ni los ejemplos (no usa Gradle ni yarn)
#
# Son los mismos generadores que CI corre y compara («…sin divergencia»): un archivo viejo cuesta un CI entero en rojo.
# No hace commit ni agrega nada al indice. Sale 0 si todo estaba al dia y 1 si algo cambio (o si un generador fallo).
# Pide: python3 con PyYAML; el modo completo, ademas, Java 21 y Node 22 con corepack.
set -euo pipefail
cd "$(dirname "$0")/.."

rapido=0
case "${1:-}" in
  "") ;;
  --rapido) rapido=1 ;;
  *) sed -n '2,9p' "$0"; exit 2 ;;
esac

salida=$(mktemp)
antes=$(mktemp)
despues=$(mktemp)
trap 'rm -f "$salida" "$antes" "$despues"' EXIT

# Huella de cada archivo tocado o nuevo: asi se distingue lo que cambio esta corrida de lo que ya estaba editado.
foto() {
  # quotePath=false: si no, git escribe entre comillas las rutas con acentos y no se encontraria el archivo.
  git -c core.quotePath=false status --porcelain --untracked-files=all --no-renames | cut -c4- | while IFS= read -r archivo; do
    if [ -f "$archivo" ]; then echo "$(git hash-object -- "$archivo") $archivo"; else echo "borrado $archivo"; fi
  done | sort
}

paso() {
  echo "· $1"
  shift
  if ! "$@" > "$salida" 2>&1; then
    tail -30 "$salida"
    echo "FALLO: $*"
    exit 1
  fi
}

foto > "$antes"

# El orden importa: el esquema y las semillas primero, porque los catalogos los leen.
paso "esquema (sql/)" python3 scripts/generar_ddl.py
paso "semillas (sql/)" python3 scripts/generar_semillas.py
paso "catalogo de datos" python3 -I scripts/catalogo_de_datos.py --escribir
paso "catalogo de servicios" python3 -I scripts/catalogo_de_servicios.py --escribir
paso "Kong" python3 scripts/generar_gateway.py
paso "compose de Coolify" python3 scripts/generar_compose.py --coolify
paso "esquemas de eventos" python3 scripts/registrar_esquemas.py extraer
paso "coleccion de Postman" python3 scripts/generar_postman.py
paso "catalogo de operaciones" python3 scripts/generar_catalogo_operaciones.py
if [ "$rapido" = 0 ]; then
  # --no-parallel: el generador de Dart no es seguro entre hilos y mezcla servicios.
  paso "clientes Angular y Dart (unos minutos)" ./gradlew generateOpenApiClients --no-parallel --no-build-cache
  paso "dependencias de Node" corepack yarn install --immutable
  paso "ejemplos del simulado" corepack yarn workspace @aportaya/simulado build
fi

foto > "$despues"
cambiados=$(comm -13 "$antes" "$despues" | cut -d' ' -f2-)
# Un archivo que ya estaba editado y quedo igual al versionado desaparece de la foto: tambien cambio.
restaurados=$(comm -23 <(cut -d' ' -f2- "$antes" | sort) <(cut -d' ' -f2- "$despues" | sort))

echo
if [ -z "$cambiados$restaurados" ]; then
  echo "Todo al dia: no cambio ningun archivo generado."
  [ "$rapido" = 0 ] || echo "Falta mirar los clientes y los ejemplos: corré el modo completo si tocaste un OpenAPI."
  exit 0
fi
echo "Estaban viejos y se regeneraron. Revisalos y sumalos a tu commit (los de clientes/, con 'git add -u -- clientes/'):"
printf '%s\n%s\n' "$cambiados" "$restaurados" | sed '/^$/d;s/^/  /'
exit 1
