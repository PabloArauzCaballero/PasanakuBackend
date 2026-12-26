. $S/funciones.sh; . $S/v.sh; export PATH=$S/sdk/flutter/bin:$PATH
stk w-viejo w-nuevo vuelta 2>&1 | tail -22
h "303 tras la vuelta (los datos de antes)"; sql -tAc "select codigo,count(*) from catalogo.impuesto where vigente_hasta is null group by 1"
echo "invitacion y compras hechas despues del respaldo: $(sql -tAc "select (select count(*) from grupos.invitacion)||'|'||(select count(*) from publicidad.compra_a_aliado)")"
curl -s --noproxy '*' http://localhost:18080/api/v1/version; echo
h "app NUEVA contra el servidor viejo"; v w-nuevo; h "app DE HOY contra el servidor viejo"; v w-viejo
$P/venv/bin/python $S/pago.py pago 1 2>&1 | tail -4 | cut -c1-160
h fin-vuelta
