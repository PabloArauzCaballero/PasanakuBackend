# aportaya/kong — Kong Gateway OSS 3.9.1 DB-less con la configuracion GENERADA (ADR-060).
#
# FALLA CERRADO (H3.S2.M6): sin --build-arg, la imagen sale con la config de PRODUCCION. TEST y la
# maquina de desarrollo pasan la suya siempre de forma explicita; scripts/test_generar_gateway.py
# falla si un despliegue de produccion construye con un artefacto que tenga rutas del simulador.
#
# CONFIG, una por perfil (scripts/generar_gateway.py, H3.S2.M6):
#   kong.desplegado.yml PRODUCCION (default): sin rutas del simulador; /qr/simulador/** -> 404 en el borde
#     despliegue/kong/construir_produccion.sh <version>   (aportaya/kong:<version>, verifica la config adentro)
#   kong.test.yml       TEST (aportaya/kong:test, compose de Coolify), con la pasarela simulada
#     docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml -t aportaya/kong:test despliegue/kong
#   kong.yml            maquina de desarrollo, con replicas y la pasarela simulada (compose/base.yml)
#     docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.yml -t aportaya/kong:local despliegue/kong
# Ninguna clave entra en la imagen: la publica de identidad llega por JWKS_URI al arrancar.
FROM kong:3.9.1

ARG CONFIG=kong.desplegado.yml
COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml
# rutas-solo-test.yml: la lista de rutas que solo existen en local/test; la lee la guardia de inyectar.lua (H3.S2.M7).
COPY --chown=kong:kong inyectar.lua arrancar.sh rutas-solo-test.yml /opt/aportaya/
# salud.sh: el healthcheck que prueba el PROXY (GET /api/v1/version -> 200), no solo el master ni el status (H3.S4.M7).
COPY --chown=kong:kong salud.sh /opt/aportaya/

ENV KONG_DATABASE=off
# H3.S4.M7: workers FIJOS. Con `auto` (el default de nginx_worker_processes) NGINX levanta uno por nucleo que VE, y
# en un contenedor ve los del host (12 en TEST, 10 en la Mac), no el limite del cgroup. Con los 512 MiB / 0.5 CPU del
# gateway (compose de Coolify y despliegue/infra.yml) y sin swap, 10 workers con la config declarativa no entran: el
# cgroup los mata en bucle (signal 9, 0 workers vivos, proxy sin respuesta); con 2, el contenedor queda en ~212 MiB
# (docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H3.S4.M7.txt). Con 0.5 CPU mas de un worker no suma
# rendimiento; el segundo esta para que la caida de uno no deje el proxy sin nadie mientras el master lo reemplaza. Unico lugar donde se fija: vale para TEST, la maquina de desarrollo y la imagen de produccion.
ENV KONG_NGINX_WORKER_PROCESSES=2
# Regla 90.2.1: con el nivel de fabrica, un servicio caido hace que NGINX escriba el pedido entero, con lo que va
# despues del «?». Desde `crit` no; la falla se ve en el registro de accesos: 502, a quien se llamo y el rid.
# Se prueba con despliegue/kong/probar_registro.sh <imagen>.
ENV KONG_LOG_LEVEL=crit

ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
