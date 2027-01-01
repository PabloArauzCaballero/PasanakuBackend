#!/usr/bin/env bash
# Rompe una cosa por vez y mira que la etapa diga PARAR; al final, todo sano. Despues hay que volver a armar, o correr «reabrir».
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE)
listo() { rm -f pase/estado/*; for e in "$@"; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done; }
ver() { local r e m=MAL; case $1 in "todo sano"* | abrir) e=SEGUIR ;; "sin escribir"*) e="No se" ;; *) e=PARAR ;; esac; r=$(echo "${3:-}" | bash pase/pase.sh "$2" 2>&1 | grep -E '^(PARAR|SEGUIR|No se)' | head -1 | cut -c1-150); [[ $r != "$e"* ]] || m=bien; printf '%-4s %-52s %s\n' "$m" "$1" "$r"; }
cerrar() { listo preparar canales; ver "$1" cerrar CERRAR; }
cp sim/coolify.env sim/c; sed -i /ALARMAS_SERVICIO_CLAVE/d sim/coolify.env; cerrar "falta una cuenta en Coolify"; cp sim/c sim/coolify.env
sed -i s/COMPRA_EXIGIR_SEGUNDO_FACTOR=true/COMPRA_EXIGIR_SEGUNDO_FACTOR=false/ sim/coolify.env; cerrar "un interruptor mal cargado"; cp sim/c sim/coolify.env
echo TRASPASO_DE_CUPO_HABILITADO=true >> sim/coolify.env; cerrar "un interruptor que va apagado"; cp sim/c sim/coolify.env
echo ENTREGAS_REENVIO_HABILITADO=true >> sim/coolify.env; cerrar "volver a enviar cargado en Coolify"; cp sim/c sim/coolify.env
cp fake/systemctl sim/s; sed -i 's/echo inactive/echo active/' fake/systemctl; cerrar "el despliegue automatico sigue activo"; cp sim/s fake/systemctl
cp fake/date sim/d; sed -i 's/echo 8/echo 17/' fake/date; cerrar "son las 17"; cp sim/d fake/date
git -C gh.git update-ref refs/heads/test cb3a47fbffff57f410215189741db5ea6101fa43; cerrar "en test hay algo que la guia no conoce"; bash sim/fusionar
docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "alter role pasanaku set statement_timeout='1ms'" > /dev/null 2>&1; cerrar "la base no contesta"; docker exec aportaya-postgres psql -U pasanaku -d postgres -qc "set statement_timeout=0" -c "alter role pasanaku reset statement_timeout" > /dev/null
listo preparar canales; ver "sin escribir la palabra" cerrar no
cerrar "todo sano: cerrar"
listo preparar cerrar; bash sim/deshacer; ver "sin fusionar" desplegar; bash sim/fusionar
cp fake/curl sim/u; sed -i 's/"target_commitish": "%s"/"target_commitish": "x%s"/' fake/curl; listo preparar cerrar; ver "la app nueva no salio" desplegar; cp sim/u fake/curl
echo "# cambiado" >> bin/imagenes.sh; listo preparar cerrar; ver "un guion del servidor no es el del pase" desplegar; for g in bin-antes; do git -C repo show "$P:despliegue/host/imagenes.sh" > bin/imagenes.sh; done
cp fake/reconstruir sim/r; printf '#!/bin/bash\necho "[2026-12-27T09:00:00] SIN DESPLEGAR - 1 construccion fallo" >> /opt/aportaya/logs/autodespliegue.log\nexit 1\n' > fake/reconstruir; listo preparar cerrar; ver "el despliegue falla" desplegar; ver "reabrir despues de eso" reabrir; cp sim/r fake/reconstruir
( exec 9> reconstruir.lock; flock 9; listo preparar cerrar; ver "hay un despliegue por detras" desplegar 9>&- )
listo preparar cerrar; touch pase/estado/base-tocada; ver "todo sano: desplegar" desplegar
cp sim/topicos sim/t; sed -i '/entregas.desembolso_acreditado$/d;/campana_pausada$/d' sim/topicos; listo desplegar; ver "faltan canales" comprobar; cp sim/t sim/topicos
cp sim/interruptores sim/n; sed -i s/retiros.habilitados=false/retiros.habilitados=true/ sim/interruptores; listo desplegar; ver "retiros de negocios encendidos" comprobar; cp sim/n sim/interruptores
cp fake/curl sim/u; sed -i 's/echo "200/echo "503/' fake/curl; listo desplegar; ver "una pagina no contesta" comprobar; cp sim/u fake/curl
listo desplegar; ver "todo sano: comprobar" comprobar
q() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -qc "$1" > /dev/null; }
q "alter trigger tg_orden_desembolso_anula_pedido on entregas.orden_desembolso rename to apartado"; listo desplegar; ver "falta un disparador del reenvio" comprobar
q "alter trigger apartado on entregas.orden_desembolso rename to tg_orden_desembolso_anula_pedido"
cp sim/variables sim/v0; echo ENTREGAS_REENVIO_HABILITADO=true >> sim/variables; listo desplegar; ver "volver a enviar, encendido" comprobar; cp sim/v0 sim/variables
listo desplegar; DOMINIO_DE_TEST='' ver "sin la direccion de TEST" comprobar
# «alarmas» esta arriba y usa la imagen del esquema. Sin el arreglo, toda etapa despues de desplegar daba PARAR: se lo saca y se comprueba que la prueba lo nota.
huella() { (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella); }
echo "   andando con la imagen del esquema: $(docker ps --filter ancestor=aportaya/esquema:test --format '{{.Names}}' | cut -d- -f1 | paste -sd' ')"
cp pase/pase.sh sim/p; sed -i "s/docker ps --filter ancestor=aportaya.esquema:test --format '{{.Names}}' | grep -qv '^alarmas-'/[ -n \"\$(docker ps -q --filter ancestor=aportaya\/esquema:test)\" ]/" pase/pase.sh; cmp -s sim/p pase/pase.sh && echo "MAL  no se pudo sacar el arreglo"; huella
listo desplegar; ver "sin el arreglo de alarmas: comprobar" comprobar; listo comprobar; ver "sin el arreglo de alarmas: confirmar" confirmar; listo confirmar; ver "sin el arreglo de alarmas: abrir" abrir; ver "sin el arreglo de alarmas: volver" volver no
cp sim/p pase/pase.sh; huella; listo comprobar; echo "   con el arreglo, confirmar corre $(bash pase/pase.sh confirmar 2>&1 < /dev/null | tee sim/confirmar.log | grep -c '^\[') comandos; dice «por detras» $(grep -c 'por detras' sim/confirmar.log) veces"
touch sim/esquema-corriendo; listo desplegar; ver "el cambio de base sigue por detras" comprobar; rm sim/esquema-corriendo
bash "$(dirname "$0")/volumen.sh" # la base y su volumen (paso 4-B)
# de «abrir» se deja solo su comando: los otros miran cargos y parametros que la demostracion no tiene
cp pase/bloques/indice.tsv sim/indice; grep -P '\tabrir\t' sim/indice > pase/bloques/indice.tsv; (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella)
listo confirmar; touch pase/estado/base-tocada; ver "abrir" abrir; ls respaldos | grep -c pase-en-curso; ver "volver despues de abrir" volver "BORRAR LO NUEVO"
[ ! -e sim/llamo-a-test ] && echo "bien ninguna llamada a la direccion publica" || echo "MAL  se llamo a TEST"
