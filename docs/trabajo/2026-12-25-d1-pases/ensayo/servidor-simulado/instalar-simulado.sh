#!/usr/bin/env bash
# Instala con el instalador REAL y despues cambia solo la llamada al despliegue por su doble; rehace la huella.
set -euo pipefail; . /opt/aportaya/sim/entorno; git -C gh.git update-ref refs/heads/guia "$1"
git -C repo fetch -q origin "$1"; git -C repo show "$1:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh" | bash -s -- "$1"
sed -i 's#^/opt/aportaya/bin/reconstruir-si-cambio.sh#/opt/aportaya/fake/reconstruir#' pase/bloques/*.sh
(cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella)
