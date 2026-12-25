# piezas <repo git> <commit>: ¿el pase trae todo lo que hace falta para exigir el código al transferir y al comprar?
piezas() {
  local r=$1 c=$2 f=0
  mira() { git -C "$r" show "$c:$2" 2>/dev/null | grep -qE "$3" && echo "bien   $1" || { echo "FALTA  $1"; f=1; }; }
  mira "servidor (#1037)" servicios/identidad/src/main/resources/openapi/identidad.yaml 'enum: \[.*TRANSFERENCIA, COMPRA'
  mira "app, transferir (E2)" apps/movil/lib/dominio/cu12_transferir_saldo.dart "'evidenciaMfa'"
  mira "app, comprar (E4, #1033)" apps/movil/lib/pantallas/alianzas/dominio/cu139_comprar_a_aliado.dart evidenciaMfa
  mira "publicidad (E3, #977)" servicios/publicidad/src/main/java/bo/aportaya/publicidad/infraestructura/BilleteraPorHttp.java evidenciaMfa
  mira "cuenta destino, servidor (E1)" servicios/entregas/src/main/resources/application.yml 'CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR'
  mira "cuenta destino, app (E2 -h7)" apps/movil/lib/dominio/operacion_a_confirmar.dart CUENTA_DESTINO
  mira "cuenta destino, app conectada" apps/movil/lib/pantallas/pasanaku/cobro/dominio/cobro_por_api.dart '/cuentas-bancarias/confirmacion'
  mira "aviso de version nueva (#1049)" apps/movil/lib/dominio/verificacion_contrato.dart "versionDeContratoCompilada = '2'"
  [ $f = 0 ] && echo SEGUIR || echo "PARAR: no empezar el pase y avisar a la orquestadora"
}
