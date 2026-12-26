. $S/funciones.sh
huella pasanaku huella-despues-del-pase.txt; h "filas perdidas en el pase:"; join -t'|' -a1 -e 0 -o 0,1.2,2.2 $P/salida/huella-antes-del-pase.txt $P/salida/huella-despues-del-pase.txt | awk -F'|' '$3<$2 {print "PIERDE " $0; n++} END {print n+0 " tablas pierden filas"}'
h "cuentas nuevas"; cta alarmas notificaciones 2>&1 | grep -E "creadas|ERROR|FALLA" ; cargar_ctas; app w-nuevo up -d --no-deps --wait alarmas notificaciones 2>&1 | tail -2; b64 > $P/coolify2.b64
h "cuentas de servicio, token de cada una"; cta --comprobar coolify < $P/coolify2.b64 2>&1 | grep -E "\] [a-z-]+: " | sed -E 's/token.*/token/' | sort | uniq -c | awk '{print $3,$4}' | tr '\n' ' '; echo
h canales; canales w-nuevo; h apagados; apagados; h "gateway: $(gateway_ve aportaya-d3-gateway-1 | tail -1)"; docker logs --tail 3 aportaya-d3-alarmas-1 2>&1 | cut -c1-160
curl -s --noproxy '*' http://localhost:18080/api/v1/version; echo; h fin-despues
