#!/usr/bin/env bash
# Rompe una cosa por vez y mira que la etapa diga PARAR; al final, todo sano. Despues hay que volver a armar, o correr «reabrir».
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
listo() { rm -f pase/estado/*; for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
ver() { local r; r=$(echo "${3:-}" | bash pase/pase.sh "$2" 2>&1 | grep -E '^(PARAR|SEGUIR|No se)' | head -1 | cut -c1-150); printf '%-52s %s\n' "$1" "$r"; }
cerrar() { listo preparar canales; ver "$1" cerrar CERRAR; }
bash sim/deshacer
cp sim/coolify.env sim/c; sed -i /ALARMAS_SERVICIO_CLAVE/d sim/coolify.env; cerrar "falta una cuenta en Coolify"; cp sim/c sim/coolify.env
sed -i s/COMPRA_EXIGIR_SEGUNDO_FACTOR=true/COMPRA_EXIGIR_SEGUNDO_FACTOR=false/ sim/coolify.env; cerrar "un interruptor mal cargado"; cp sim/c sim/coolify.env
echo TRASPASO_DE_CUPO_HABILITADO=true >> sim/coolify.env; cerrar "un interruptor que va apagado"; cp sim/c sim/coolify.env
cp fake/systemctl sim/s; sed -i 's/echo inactive/echo active/' fake/systemctl; cerrar "el despliegue automatico sigue activo"; cp sim/s fake/systemctl
cp fake/date sim/d; sed -i 's/echo 8/echo 17/' fake/date; cerrar "son las 17"; cp sim/d fake/date
bash sim/fusionar; cerrar "alguien fusiono en test antes de tiempo"; bash sim/deshacer
docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "alter role pasanaku set statement_timeout='1ms'" > /dev/null 2>&1; cerrar "la base no contesta"; docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "set statement_timeout=0" -c "alter role pasanaku reset statement_timeout" > /dev/null
listo preparar canales; ver "sin escribir la palabra" cerrar no
cerrar "todo sano: cerrar"
listo cerrar; ver "sin fusionar" desplegar; bash sim/fusionar
cp fake/curl sim/u; sed -i 's/"target_commitish": "%s"/"target_commitish": "x%s"/' fake/curl; listo cerrar; ver "la app nueva no salio" desplegar; cp sim/u fake/curl
echo "# cambiado" >> bin/imagenes.sh; listo cerrar; ver "un guion del servidor no es el del pase" desplegar; for g in bin-antes; do git -C repo show "$P:despliegue/host/imagenes.sh" > bin/imagenes.sh; done
cp fake/reconstruir sim/r; printf '#!/bin/bash\necho "[2026-12-27T09:00:00] SIN DESPLEGAR - 1 construccion fallo" >> /opt/aportaya/logs/autodespliegue.log\nexit 1\n' > fake/reconstruir; listo cerrar; ver "el despliegue falla" desplegar; ver "reabrir despues de eso" reabrir; cp sim/r fake/reconstruir
( exec 9> reconstruir.lock; flock 9; listo cerrar; ver "hay un despliegue por detras" desplegar 9>&- )
listo cerrar; touch pase/estado/base-tocada; ver "todo sano: desplegar" desplegar
cp sim/topicos sim/t; sed -i '/entregas.desembolso_acreditado$/d;/campana_pausada$/d' sim/topicos; listo desplegar; ver "faltan canales" comprobar; cp sim/t sim/topicos
cp sim/interruptores sim/n; sed -i s/retiros.habilitados=false/retiros.habilitados=true/ sim/interruptores; listo desplegar; ver "retiros de negocios encendidos" comprobar; cp sim/n sim/interruptores
cp fake/curl sim/u; sed -i 's/echo "200/echo "503/' fake/curl; listo desplegar; ver "una pagina no contesta" comprobar; cp sim/u fake/curl
listo desplegar; ver "todo sano: comprobar" comprobar
touch sim/esquema-corriendo; listo desplegar; ver "el cambio de base sigue por detras" comprobar; rm sim/esquema-corriendo
# de «abrir» se deja solo su comando: los otros miran cargos y parametros que la demostracion no tiene
cp pase/bloques/indice.tsv sim/indice; grep -P '\tabrir\t' sim/indice > pase/bloques/indice.tsv; (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella)
listo confirmar; touch pase/estado/base-tocada; ver "abrir" abrir; ls respaldos | grep -c pase-en-curso; ver "volver despues de abrir" volver "BORRAR LO NUEVO"
