# automatica.sh <arbol> <true|false>: enciende o apaga la entrega automatica y recrea solo entregas
. $S/funciones.sh
pone ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA $2; pone ENTREGAS_ACH_SIMULADO_HABILITADO $2; pone ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO $2; pone ENTREGAS_METODO_DESEMBOLSO ACH_INTERBANCARIA
pone ENTREGAS_PROVEEDOR_DESEMBOLSO_ID "$(sql -tAc "SELECT id FROM aportes.proveedor_pago WHERE codigo='ACH_INTERBANCARIA'")"
grep -q ^ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO= $ENVF || pone ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO $(openssl rand -hex 32)
app $1 up -d --no-deps --wait entregas 2>&1 | tail -1
for i in $(seq 40); do [ "$(gateway_ve aportaya-d3-gateway-1 2>/dev/null | tail -1)" = SEGUIR ] && break; sleep 3; done; h "entregas con la automatica en $2: $(gateway_ve aportaya-d3-gateway-1 | tail -1)"
