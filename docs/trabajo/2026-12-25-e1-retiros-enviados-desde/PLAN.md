# Plan — Saber cuándo se mandó un retiro al banco, y mostrárselo a Cumplimiento

- Fecha: 2026-12-25 · `nucleo-financiero` · Predecesor: condición 175 (`…-h38`) · Origen: E7 y la orquestadora (PRODUCCIÓN, previa a encender los retiros de negocios)
- Resultado observable: quien lleva un caso ve qué retiros de un negocio pasaron al banco desde una hora dada.
- Kill-test: un retiro mandado después de esa hora no aparece en la lista.

## Hallazgos (leídos en el código)
- La orden guarda cuándo se pidió y cuándo se pagó, no cuándo se mandó.
- Al banco se le habla en un solo lugar, `RetirosConProveedor.despachar`, y una orden puede quedar en camino sin haberse mandado, o mandarse otra vez más tarde.
- `comun.registro_acceso_datos` pide nombrar a la persona afectada: acá sería alguien del negocio.

## Diseño
1. Columna `orden_retiro.enviada_en`, opcional. Se escribe en su propia transacción justo antes de **cada** pedido al banco (ajuste de E7): si se vuelve a mandar, queda la última. Si no se puede escribir, o la orden se cerró en el medio, no se manda.
2. Las órdenes de antes quedan vacías. No se calcula ni se inventa: vacía es «no se sabe», nunca «no se mandó».
3. La hora es la del reloj de la base al escribirla (`clock_timestamp()`), no la del comienzo de la transacción: esa puede ser anterior.
4. Mandado antes de la hora no quiere decir terminado antes: también se muestra el que seguía en curso, o se pagó después. Se muestra de más, con las tres horas, y decide una persona.
5. La lectura exige `CUMPLIMIENTO_CASOS_DECIDIR`, la usa el backoffice con la sesión de la persona, y contesta exacto desde la hora pedida. El margen de 60 segundos entre relojes lo resta la pantalla.
6. Un negocio sin billetera es una lista vacía, no un 404: «no salió ninguno» y «no se pudo saber» se ven distinto.
7. El rastro va a `comun.bitacora_evento` (`ACCESO_DATOS`, como los cribados): quién, qué negocio, desde cuándo y cuántos vio. Ni el motivo ni la cuenta de destino aparecen en ningún lado.

## Alcance
- IN: la columna, su escritura y la lectura (contrato 3.34.0); y los dos P3 de R1 sobre las firmas, para no mover una punta que está revisando.
- OUT: la pantalla, de E7.
- Ambigüedades: ninguna. Permiso, margen y forma los confirmó E7; F1 dio el número.

## H1 — Cumplimiento sabe qué salió
**CA:** Dado un negocio con retiros mandados antes y después de una hora, cuando Cumplimiento pregunta, entonces ve los de después y los que no tienen hora, y queda registrado que miró. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — La hora y la lectura
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La hora de envío | Ya está escrita cuando el banco recibe el pedido; al reenviar queda la última; sin mandar, vacía | `*CU11HoraDeEnvio*` | TODO |
| H1.S1.M2 | El esquema | Se aplica dos veces sobre base nueva y sobre la de la rama anterior, sin tocar filas | `base.sh` y verificación de deriva | TODO |
| H1.S1.M3 | La lectura | Los de después, los sin hora y los que a esa hora seguían en curso; sin permiso, 403; deja rastro | `*CU149RetirosEnviados*` | TODO |
| H1.S1.M5 | Los dos P3 de R1 en #1125 | Una propuesta retirada queda en el rastro; lo que se pregunta para una firma tiene un tope de 10 segundos y el lote, de 20 retiros | `*QuienTieneParte*`, `*CU149FirmaConVinculo*` | TODO |
| H1.S1.M4 | Regresión | 0 fallas | `nucleo-financiero`, `auditoria`, `testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Relojes distintos entre servicios | Un cruce de décimas no aparece | Mostrar de más: quien pregunta resta un margen |
