#!/usr/bin/env bash
# Empaqueta los jars ya compilados de un arbol en imagenes aportaya/<servicio>:<etiqueta>, mas esquema y kong.
#   bash imagenes.sh <arbol-compilado> <etiqueta> <carpeta-temporal>
# Misma base de runtime (por digest), usuario, nativos y arranque que despliegue/Dockerfile. Diferencia declarada: el jar
# se compila fuera de Docker y no se corren las actualizaciones de paquetes de Ubuntu.
set -euo pipefail
ARBOL=$1; ET=$2; TMP=$3; mkdir -p "$TMP"
BASE=$(grep -oE 'eclipse-temurin@sha256:[0-9a-f]+ AS runtime' "$ARBOL/despliegue/Dockerfile" | cut -d' ' -f1)
una() {
  local s=$1 d="$TMP/$1" j; rm -rf "$d"; mkdir -p "$d/capas" "$d/nativo"
  java -Djarmode=tools -jar "$(ls "$ARBOL/servicios/$s"/build/libs/*.jar | grep -v plain | head -1)" extract --layers --launcher --destination "$d/capas" 2>/dev/null
  mkdir -p "$d"/capas/{dependencies,spring-boot-loader,snapshot-dependencies,application}
  for j in "$d"/capas/dependencies/BOOT-INF/lib/{jna,argon2-jvm}-[0-9]*.jar; do
    [ -f "$j" ] && unzip -qjo "$j" 'com/sun/jna/linux-x86-64/libjnidispatch.so' 'linux-x86-64/libargon2.so' -d "$d/nativo" 2>/dev/null || true
  done
  { cat <<D
FROM $BASE
ENV SERVICIO=$s
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --chown=app:app capas/dependencies/ capas/spring-boot-loader/ capas/snapshot-dependencies/ capas/application/ ./
COPY nativo/ /app/nativo/
USER app
D
    sed -n '/^ENV JAVA_TOOL_OPTIONS=/p; /^ENTRYPOINT/,$p' "$ARBOL/despliegue/Dockerfile"; } > "$d/Dockerfile"
  docker build -q -t "aportaya/$s:$ET" "$d" >/dev/null && rm -rf "$d" && echo "ok $s"
}
for d in "$ARBOL"/servicios/*/; do una "$(basename "$d")"; done
docker build -q -f "$ARBOL/despliegue/Dockerfile.esquema" -t "aportaya/esquema:$ET" "$ARBOL" >/dev/null && echo ok esquema
docker build -q -f "$ARBOL/despliegue/kong/Dockerfile" --build-arg CONFIG=kong.test.yml -t "aportaya/kong:$ET" "$ARBOL/despliegue/kong" >/dev/null && echo ok kong
