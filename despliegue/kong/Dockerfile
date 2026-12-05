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

ENV KONG_DATABASE=off

ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
