#!/usr/bin/env bash
# Arma aportaya/<servicio>:test para el ensayo de caos sin 17 builds de Gradle dentro de Docker: compila TODOS los jar una
# vez en el host y los mete en la MISMA etapa `runtime` de despliegue/Dockerfile (misma base fijada por digest, mismas
# capas de Spring Boot, mismo HEALTHCHECK, ENTRYPOINT y JAVA_TOOL_OPTIONS que TEST).
#
#   bash despliegue/ensayos/caos/construir_imagenes_rapido.sh            # esquema, kong y todos los servicios
#   SOLO_JARS="identidad grupos" bash .../construir_imagenes_rapido.sh   # solo re-arma esos (tras un arreglo)
#
# Diferencias con el build de TEST (no tocan el comportamiento en ejecucion que mide este ensayo): sin `apt-get` (la base
# ya trae wget; los parches de seguridad del sistema no se prueban aca) y los jar salen del Gradle del host.
set -euo pipefail
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$AQUI/entorno.sh"
cd "$RAIZ"

SERVICIOS="${SOLO_JARS:-$(servicios_del_compose)}"
generar_entorno
set -a; source "$ENVF"; set +a

infra up -d --wait postgres >/dev/null
if [ -z "${SOLO_JARS:-}" ]; then
  docker build -q -f despliegue/Dockerfile.esquema -t aportaya/esquema:test . >/dev/null
  docker build -q -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:test despliegue/kong >/dev/null
fi
docker run --rm --network aportaya-d3-interna -e PGHOST=postgres -e PGUSER="$BD_USUARIO_ADMIN" -e PGPASSWORD="$BD_CLAVE_ADMIN" \
  -e PGDATABASE=pasanaku aportaya/esquema:test >"$D3_DIR/esquema-construccion.log" 2>&1

TAREAS=(); for s in $SERVICIOS; do TAREAS+=(":servicios:$s:bootJar"); done
BD_URL_ADMIN="jdbc:postgresql://127.0.0.1:$D3_PUERTO_PG/pasanaku" BD_USUARIO_ADMIN="$BD_USUARIO_ADMIN" \
  BD_CLAVE_ADMIN="$BD_CLAVE_ADMIN" ./gradlew --max-workers=3 -q "${TAREAS[@]}" -x test

BASE="$(sed -n 's/^FROM \${REGISTRO}\/library\/\(eclipse-temurin@sha256:[0-9a-f]*\) AS runtime.*/\1/p' despliegue/Dockerfile)"
[ -n "$BASE" ] || { echo "no encuentro la base runtime en despliegue/Dockerfile"; exit 1; }
for s in $SERVICIOS; do
  ctx="$D3_DIR/ctx/$s"; rm -rf "$ctx"; mkdir -p "$ctx/capas" "$ctx/nativo"
  jar="$(ls "servicios/$s/build/libs/"*.jar | grep -v -- -plain | head -1)"
  java -Djarmode=tools -jar "$jar" extract --layers --launcher --destination "$ctx/capas" >/dev/null 2>&1
  # Los nativos de JNA y argon2, igual que la etapa de construccion del Dockerfile (/tmp es noexec en runtime).
  for j in "$ctx"/capas/dependencies/BOOT-INF/lib/jna-[0-9]*.jar; do
    [ -f "$j" ] && unzip -q -o -j "$j" com/sun/jna/linux-x86-64/libjnidispatch.so -d "$ctx/nativo"; done
  for j in "$ctx"/capas/dependencies/BOOT-INF/lib/argon2-jvm-[0-9]*.jar; do
    [ -f "$j" ] && unzip -q -o -j "$j" linux-x86-64/libargon2.so -d "$ctx/nativo"; done
  mkdir -p "$ctx"/capas/{dependencies,spring-boot-loader,snapshot-dependencies,application}
  {
    echo "FROM mirror.gcr.io/library/$BASE"
    echo "ENV SERVICIO=$s"
    echo "RUN groupadd --system app && useradd --system --gid app app"
    echo "WORKDIR /app"
    for c in dependencies spring-boot-loader snapshot-dependencies application; do
      echo "COPY --chown=app:app capas/$c/ ./"; done
    echo "COPY nativo/ /app/nativo/"
    # Desde `USER app` hasta el final, textual del Dockerfile de TEST.
    awk '/^USER app/{p=1} p' despliegue/Dockerfile
  } > "$ctx/Dockerfile"
  docker build -q -t "aportaya/$s:test" "$ctx" >/dev/null
  echo "imagen aportaya/$s:test"
  rm -rf "$ctx"
done
