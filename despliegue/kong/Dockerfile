# aportaya/kong — Kong Gateway OSS 3.9.1 DB-less con la configuracion GENERADA (ADR-059).
#
#   docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.yml -t aportaya/kong:local despliegue/kong
#
# CONFIG: kong.yml (maquina de desarrollo, con replicas) o kong.desplegado.yml (TEST).
# Ninguna clave entra en la imagen: la publica de identidad llega por JWKS_URI al arrancar.
FROM kong:3.9.1

ARG CONFIG=kong.yml
COPY --chown=kong:kong ${CONFIG} /opt/aportaya/kong.yml
COPY --chown=kong:kong inyectar.lua arrancar.sh /opt/aportaya/

ENV KONG_DATABASE=off

ENTRYPOINT ["/opt/aportaya/arrancar.sh"]
