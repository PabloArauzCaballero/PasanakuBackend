. $S/funciones.sh; I=$(date +%s)
docker stop aportaya-d3-gateway-1 >/dev/null; for i in $(seq 20); do n=$(sin_publicar | awk -F'|' '{s+=$2} END {print s+0}'); [ "$n" = 0 ] && break; sleep 5; done; h "pendientes $n"
app w-viejo stop -t 30 $(ls $P/w-viejo/servicios) >/dev/null 2>&1; h "paso 6: detenidos, quedan $(docker ps --format '{{.Names}}' | grep -cE "d3-($(ls $P/w-viejo/servicios | paste -sd'|'))-1") en marcha"
huella pasanaku huella-antes-del-pase.txt; h "huella: $(wc -l < $P/salida/huella-antes-del-pase.txt) tablas"
stk w-viejo w-nuevo pase 2>&1 | tail -30; h "desde el cierre hasta aca $(( $(date +%s)-I ))s"; grep -aE "esquema: listo|deadlock|FRENADO|ERROR" $P/salida/esquema-pase.log | head -4
h "303 despues"; impuestos despues; sql -c "select codigo,vigente_desde,vigente_hasta from catalogo.impuesto order by 1,2"
h fin-pase
