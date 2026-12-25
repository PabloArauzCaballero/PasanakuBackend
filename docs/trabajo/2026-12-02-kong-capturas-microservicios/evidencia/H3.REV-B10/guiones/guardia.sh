#!/usr/bin/env bash
# guardia.sh <config>: corre SOLO la guardia (inyectar.lua) de la imagen revb10 con APORTAYA_ENTORNO=produccion
docker run --rm -e APORTAYA_ENTORNO=produccion -e APORTAYA_CORS_ORIGENES=https://app.example.test -v "$1:/opt/aportaya/kong.yml:ro" --entrypoint resty aportaya/kong:revb10 --errlog-level error /opt/aportaya/inyectar.lua /opt/aportaya/kong.yml /tmp/k.json 0 2>&1 | tail -1 | cut -c1-260
echo "guardia exit=${PIPESTATUS[0]}"
