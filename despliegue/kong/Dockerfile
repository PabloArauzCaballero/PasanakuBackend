# aportaya/kong — Kong Gateway OSS 3.9.1 DB-less con la configuracion GENERADA (ADR-060).
#
#   docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.yml -t aportaya/kong:local despliegue/kong
#
# CONFIG, una por perfil (scripts/generar_gateway.py, H3.S2.M6):
#   kong.yml            maquina de desarrollo, con replicas y la pasarela simulada
#   kong.test.yml       TEST (aportaya/kong:test, compose de Coolify), con la pasarela simulada
#   kong.desplegado.yml PRODUCCION: sin rutas del simulador; /qr/simulador/** -> 404 en el borde
#     docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.desplegado.yml -t aportaya/kong:<version> despliegue/kong
# Ninguna clave entra en la imagen: la publica de identidad llega por JWKS_URI al arrancar.
FROM kong:3.9.1

ARG CONFIG=kong.yml
COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml
COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/

ENV KONG_DATABASE=off

ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
