# syntax=docker/dockerfile:1.7
#
# Un Dockerfile y no catorce. Es la unica excepcion a "el servicio posee todos sus
# archivos", y esta justificada: no tiene contenido propio del servicio (ADR-025).
#
#   docker build -f despliegue/Dockerfile --build-arg SERVICIO=tarifas -t aportaya/tarifas .
#
# Sin root, sin `latest`, sin secretos en la imagen, y con las capas de Spring Boot
# separadas para que un cambio de codigo no empuje 200 MB de dependencias.

ARG SERVICIO
ARG MODULO=servicios
# Registro de las imagenes base. Por defecto Docker Hub; el CI pasa mirror.gcr.io (su espejo
# publico) porque el limite anonimo de Docker Hub le devolvia 429. El digest fija la imagen
# igual en los dos origenes.
ARG REGISTRO=docker.io

# ---------------------------------------------------------------- construccion --
# Fijada por digest (H2.S4.M2): un retag de `21-jdk` no puede cambiar lo que
# construye el CI sin que alguien lo note. Digest real, obtenido con
# `docker inspect eclipse-temurin:21-jdk` el 2026-09-21; se actualiza a mano
# cuando Dependabot/Renovate lo proponga, no a ciegas.
FROM ${REGISTRO}/library/eclipse-temurin@sha256:92a2a4d7a928d057e7bd999c418d66c26a34eb9a0442f3ab67721c3f88110b2d AS construccion
ARG SERVICIO
ARG MODULO
WORKDIR /construccion

# Python, y no por gusto: `comun-web:erroresCatalogo` genera el catalogo
# `constraint_name -> R-XXX-nn` con scripts/generar_errores.py, y sin el la imagen no
# compila. Vive solo en la etapa de construccion — la de runtime no lo lleva.
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 \
    && rm -rf /var/lib/apt/lists/*

# Primero lo que casi nunca cambia: asi el cache sobrevive a un cambio de codigo.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY buildSrc buildSrc
COPY infra/bd infra/bd

# El catalogo de errores se GENERA desde `sql/` en cada build: es lo que impide que
# el mensaje de una restriccion y su codigo AP-CU se separen. Por eso `sql/` y
# `scripts/` entran a la imagen de construccion, aunque no al runtime.
COPY scripts scripts
COPY sql/40_reglas/restricciones.sql sql/40_reglas/restricciones.sql
COPY sql/50_verificacion/prueba_humo.sql sql/50_verificacion/prueba_humo.sql

# Solo plataforma/ y EL servicio que se empaqueta: settings.gradle.kts descubre
# servicios/ por barrido, asi que la imagen de un servicio no arrastra a los otros
# trece.
COPY plataforma plataforma
COPY ${MODULO}/${SERVICIO} ${MODULO}/${SERVICIO}

# Las clases de jOOQ salen de introspeccionar la base VIVA, y `.dockerignore` deja
# `**/build` afuera: lo que se genere en la maquina no entra al contexto. Entonces se
# generan aca adentro, y para eso la construccion necesita llegar a la base — de ahi
# el `network: aportaya-interna` en el bloque `build` del compose.
#
# Sin esto, `compileJava` fallaba con «package bo.aportaya.<servicio>.generado does
# not exist» y ninguna imagen de servicio se podia construir.
# El nombre `postgres` lo resuelve el DNS de Docker, que el paso RUN de buildkit NO
# usa aunque el constructor este en la red: se le pasa la IP del contenedor por
# --build-arg (ver README). El nombre queda como omision util para otros entornos.
#
# La clave de un entorno real llega como secreto (`--secret id=bd_clave_admin,…`) y no
# como --build-arg: buildkit imprime el RUN con los ARG ya expandidos, y asi la clave de
# TEST quedo en el log de despliegue (2026-10-30). El ARG queda para CI y el compose
# local, que usan la clave de desarrollo.
ARG BD_URL_ADMIN=jdbc:postgresql://postgres:5432/pasanaku
ARG BD_USUARIO_ADMIN=pasanaku
ARG BD_CLAVE_ADMIN=pasanaku
# `sharing=locked`: dos construcciones a la vez esperan su turno en lugar de pelear el lock de
# caches/journal-1 («Timeout waiting to lock journal cache», 5b391ff).
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    --mount=type=secret,id=bd_clave_admin,required=false \
    BD_URL_ADMIN=${BD_URL_ADMIN} \
    BD_USUARIO_ADMIN=${BD_USUARIO_ADMIN} \
    BD_CLAVE_ADMIN="$(cat /run/secrets/bd_clave_admin 2>/dev/null || echo "${BD_CLAVE_ADMIN}")" \
    ./gradlew --no-daemon --no-parallel --max-workers=2 \
      -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8" \
      :${MODULO}:${SERVICIO}:bootJar -x test

RUN mkdir -p /capas && cd /capas \
    && java -Djarmode=tools -jar /construccion/${MODULO}/${SERVICIO}/build/libs/*.jar extract --layers --launcher --destination /capas

# Los nativos de JNA (jnidispatch) y de argon2-jvm (libargon2), sacados de sus jars
# ACA y no en runtime. El runtime es `read_only` con `/tmp` en tmpfs, que Docker monta
# `noexec` (H2.S4.M3): JNA desempaquetaba en /tmp y el mmap fallaba con
# «UnsatisfiedLinkError … failed to map segment from shared object», e `identidad`
# no arrancaba. Vacio en los servicios que no usan JNA.
RUN mkdir -p /nativo /tmp/nativo && cd /tmp/nativo \
    && case "$(uname -m)" in x86_64) prefijo=linux-x86-64 ;; aarch64) prefijo=linux-aarch64 ;; *) prefijo=desconocido ;; esac \
    && for j in /capas/dependencies/BOOT-INF/lib/jna-[0-9]*.jar; do \
         [ -f "$j" ] && jar xf "$j" "com/sun/jna/${prefijo}/libjnidispatch.so" && cp "com/sun/jna/${prefijo}/libjnidispatch.so" /nativo/; done \
    && for j in /capas/dependencies/BOOT-INF/lib/argon2-jvm-[0-9]*.jar; do \
         [ -f "$j" ] && jar xf "$j" "${prefijo}/libargon2.so" && cp "${prefijo}/libargon2.so" /nativo/; done \
    ; ls -l /nativo

# --------------------------------------------------------------------- runtime --
# glibc y no Alpine. Argon2 —lo unico admisible para una credencial— llega por
# `argon2-jvm`, que carga su biblioteca nativa con JNA, y esa biblioteca esta
# compilada contra glibc. Sobre musl fallaba con «Error loading shared library
# ld-linux-aarch64.so.1» en la primera peticion de ingreso: el servicio levantaba
# sano y despues devolvia 500 al intentar verificar la contrasena.
# Fijada por digest (H2.S4.M2), mismo criterio que la etapa de construccion.
FROM ${REGISTRO}/library/eclipse-temurin@sha256:7739f0ffce786528961eea6bf46d9610ee968ac6127c9b2e93494757bdecce9f AS runtime
# La limpieza diaria de Coolify borra toda imagen sin contenedor que no lleve esta
# etiqueta, y esta imagen la construye el host, no Coolify: sin ella el despliegue
# siguiente falla con «No such image» (ver despliegue/TEST.md).
LABEL coolify.managed=true
ARG SERVICIO
ENV SERVICIO=${SERVICIO}

# Un proceso que corre como root dentro del contenedor convierte cualquier escape en
# un compromiso de la maquina.
# libssl3t64 se nombra para que tome el parche de seguridad de Ubuntu aunque la imagen base fijada
# traiga una version anterior (CVE-2026-84782, HIGH, corregida en 3.0.13-0ubuntu3.16; verificado el
# 2026-10-16 sobre este mismo digest: de ...3.15 pasa a ...3.16).
# libbrotli1, igual: Trivy (2026-10-30) marca CVE-2026-111497 (HIGH, escritura fuera de limites en el decodificador)
# en 1.1.0-2build2, que es la de este digest; el parche es 1.1.0-2ubuntu0.1. No se verifico la version resultante
# construyendo la imagen (sin Docker en la sesion): lo confirma el paso 17b2 del CI.
# apt y libapt-pkg6.0t64, igual: Trivy (2026-11-21) marca CVE-2026-109518 (HIGH) en 2.8.3; el parche es
# 2.8.4ubuntu0.1. Lo confirma el paso 17b2 del CI.
# libc6 y libc-bin, igual: Trivy (2026-12-09) marca CVE-2026-136270 (HIGH, OUTPUT_CHARSET sin sanear) en
# 2.39-0ubuntu8.9; el parche es 2.39-0ubuntu8.13. Lo confirma el paso 17b2 del CI.
# login y passwd, igual: Trivy (2026-12-25) marca CVE-2026-150246 (HIGH, shadow-utils --prefix) en
# 1:4.13+dfsg1-4ubuntu3.2; el parche es 4ubuntu3.4 (noble-security). Lo confirma el paso 17b2 del CI.
RUN groupadd --system app && useradd --system --gid app app \
    && apt-get update \
    && apt-get install -y --no-install-recommends wget libssl3t64 libbrotli1 apt libapt-pkg6.0t64 libc6 libc-bin login passwd \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app

# El orden importa: de lo que menos cambia a lo que mas.
COPY --from=construccion --chown=app:app /capas/dependencies/ ./
COPY --from=construccion --chown=app:app /capas/spring-boot-loader/ ./
COPY --from=construccion --chown=app:app /capas/snapshot-dependencies/ ./
COPY --from=construccion --chown=app:app /capas/application/ ./
COPY --from=construccion /nativo/ /app/nativo/

USER app
EXPOSE 8080

# La JVM conserva margen para metaspace, buffers directos, threads y memoria nativa.
# El valor porcentual se calcula contra el límite real del contenedor.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:InitialRAMPercentage=20 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

# Readiness mira base y Kafka; liveness solo el proceso.
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=6 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["java", \
            "-Djava.security.egd=file:/dev/urandom", \
            "-Djna.boot.library.path=/app/nativo", "-Djna.library.path=/app/nativo", \
            "-Djna.nounpack=true", \
            "org.springframework.boot.loader.launch.JarLauncher"]
