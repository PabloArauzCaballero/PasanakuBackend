# Plan — El retiro de un negocio se despacha solo y Tesorería ve lo que espera

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: condición 84 (`…-h26`) · Origen: condición 133
- Resultado observable: un retiro de un negocio sale con las mismas reglas que el de una persona, y Tesorería ve cada retiro sin terminar con su antigüedad.
- Kill-test: un retiro de un negocio AUTORIZADO sigue igual después de que corre el despacho.

## Hallazgos
- `ColaDeRetirosRepositorio` deja afuera a los negocios a propósito («tiene su propia bandera»), y ningún otro proceso los toma.
- El despacho en sí (`RetirosConProveedor`) ya sirve para los dos: enfriamiento, encaje y freno se miran por orden.
- En TEST, `simularDesembolso` termina un retiro solo si la billetera es de quien lo pide: el de un negocio no termina nunca.
- No hay una lista de retiros sin terminar para operadores.

## Diseño
1. El despacho incluye a los negocios cuando sus retiros están habilitados (`SOCIOS_RETIROS_HABILITADOS`). Apagados, no sale nada nuevo.
2. `GET /contabilidad/retiros-pendientes` (AUDITORIA_LEER, como el resto de Tesorería): del más viejo al más nuevo, con horas de espera y sin nombres ni cuentas.
3. En ambientes de prueba, el ADMIN del negocio también puede terminar su retiro con `simularDesembolso`.
4. Encender el despacho no manda lo acumulado: los pedidos antes de `SOCIOS_RETIROS_DESPACHO_DESDE` (o todos, si no hay fecha) esperan dos firmas de Tesorería, de a uno o en lote (pedido de la orquestadora). Las firmas son columnas de la orden y la base exige dos personas.
5. «En proceso» sale del estado que ya se informa: el texto es del portal (E9).

## Alcance
- IN: `nucleo-financiero` y su contrato. OUT: portal, backoffice (E6), proveedor real de pagos.
- Ambigüedades: ninguna.

## H1 — Ningún retiro queda olvidado
**CA:** Dado un retiro de un negocio autorizado, cuando corre el despacho, entonces sale con las mismas reglas que el de una persona. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** apagada la bandera no sale ninguno. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Despachar los de negocio | Encendida sale; apagada, en enfriamiento o frenado, espera | `*CU149Despacho*` | HECHO |
| H1.S1.M2 | La lista para Tesorería | Orden, antigüedad, páginas y 403 sin permiso | `*RetirosPendientes*` | HECHO |
| H1.S1.M3 | Terminarlo en TEST | El ADMIN sí; otro rol u otro negocio, no; en producción no existe | `*CU149Despacho*` | HECHO |
| H1.S1.M4 | Liberar lo acumulado | Con una firma, o dos de la misma persona, no sale; un lote es todo o nada; frenado, ni liberado sale | `*CU149Despacho*`, `*RetirosPendientes*` | HECHO |
| H1.S1.M6 | Quien lo pidió no firma, y sin liberar no sale por ningún camino (P2 y P3 de R1) | Ni propone ni autoriza, tampoco en la base; despachado por fuera de la lista, no sale | `*CU149Despacho*` | HECHO · 2026-12-30: `CU149DespachoDeNegocioTest` 10/10; `aplicacion/LiberarRetiros.java:128` (evidencia/cierre-2026-12-30.txt) |
| H1.S1.M7 | Una fecha vieja se nota (P3 de R5) | Al arrancar queda escrito cuántos esperan y cuántos salen solos | `*CU149Despacho*` | HECHO · 2026-12-30: `CU149DespachoDeNegocioTest` («al arrancar se sabe cuantos esperan») PASS |
| H1.S1.M8 | Quien es o fue parte del negocio no firma (condición 188) | Con parte, ni propone ni autoriza; sin respuesta, 503 y nadie firma; si quien propuso se sumó después, se propone de nuevo; lote todo o nada; sin declarar que no se tiene parte no se firma, y la declaración queda registrada | `*CU149FirmaConVinculo*`, `*VinculosPorHttp*` | HECHO · 2026-12-30: `CU149FirmaConVinculoTest` 5/5, `VinculosPorHttpTest` 2/2; `aplicacion/LiberarRetiros.java:137` |
| H1.S1.M9 | El freno se mira antes de cada envío | Frenado, no se manda; liberado, sale | `*CU149NegocioFrenado*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest` («el freno se mira antes de cada envío») PASS; `aplicacion/FrenoDelNegocio.java:122` |
| H1.S1.M10 | Un negocio que publicidad todavía no puede confirmar (AP-CU143-08) no deja sin salir a los demás | Ese no sale; el circuito sigue cerrado; una caída de verdad lo abre | `*FrenoPorHttp*` | HECHO · 2026-12-30: `FrenoPorHttpTest` 4/4; `socios/infraestructura/FrenoPorHttp.java:26` |
| H1.S1.M5 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO · 2026-12-30: nucleo-financiero, auditoria y `testBarrido`: 0 fallas (evidencia/cierre-2026-12-30.txt) |
