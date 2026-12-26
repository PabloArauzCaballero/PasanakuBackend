. $S/funciones.sh; mkdir -p $P/salida $R
stk w-viejo w-viejo infra 2>&1 | tail -2; docker update --memory 1536m --memory-swap 1536m $K >/dev/null
stk w-viejo w-viejo viejo 2>&1 | tail -12
h "303: la semilla vieja, otra vez como si fuera el dia anterior (y dos antes)"
for z in 24 48 72; do for f in 03-limites-operativos 05-impuestos 06-umbrales-uif; do docker exec -i -e PGUSER=pasanaku -e PGPASSWORD="$(clave BD_CLAVE_ADMIN)" -e PGDATABASE=pasanaku -e PGOPTIONS="-c timezone=<x>$z -c search_path=aportes,auditoria,conversaciones,cumplimiento,entregas,erp,garantia,grupos,identidad,inversiones,kyc,notificaciones,nucleo_financiero,organizador,publicidad,tarifas,transparencia,catalogo,comun,public" aportaya-d3-infra-postgres-1 psql -q -f /sql-viejo/60_semillas/$f.sql 2>&1 | grep -m1 ERROR | cut -c1-160; done; done
sql -c "select codigo,vigente_desde,vigente_hasta from catalogo.impuesto order by 1,2"
h cuentas; cta 2>&1 | grep creadas; cargar_ctas; b64 > $P/coolify.b64; h fin-ida
