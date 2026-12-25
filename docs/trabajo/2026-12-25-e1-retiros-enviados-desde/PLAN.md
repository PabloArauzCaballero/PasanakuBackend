# Plan — Saber cuándo se mandó un retiro al banco, y mostrárselo a Cumplimiento

- Fecha: 2026-12-25 · `nucleo-financiero` · Predecesor: condición 175 (`…-h38`) · Origen: E7 y la orquestadora (PRODUCCIÓN, previa a encender los retiros de negocios)
- Resultado observable: quien lleva un caso ve qué retiros de un negocio pasaron al banco desde una hora dada.
- Kill-test: un retiro mandado después de esa hora no aparece en la lista.

## Hallazgos (leídos en el código)
- La orden guarda cuándo se pidió y cuándo se pagó, no cuándo se mandó.
- Un solo lugar la pone en camino: `OrdenRetiroRepositorio.enviarAlProveedor`, en su transacción y antes de hablarle al banco. Reenviar vuelve a pasar por ahí.

## Diseño
1. Columna `orden_retiro.enviada_en`, opcional. La escribe el mismo `UPDATE` que pone la orden en camino, solo la primera vez: reenviar no la mueve.
2. Las órdenes de antes quedan vacías. No se calcula ni se inventa: la lectura las muestra sin hora, para que una persona las mire.
3. La hora es la del reloj de la base al escribirla (`clock_timestamp()`), no la del comienzo de la transacción: esa puede ser anterior.
4. Mandado antes de la hora no quiere decir terminado antes: también se muestra el que a esa hora seguía en curso, o se pagó después. Se muestra de más, con las tres horas, y decide una persona.
5. La lectura es de solo lectura, con permiso de Cumplimiento y rastro de quién miró, qué negocio y cuántos vio. Ni el motivo ni la cuenta de destino aparecen.

## Alcance
- IN: la columna y su escritura; la lectura cuando E7 confirme la forma.
- OUT: la pantalla.
- Ambigüedades: qué permiso y qué margen entre relojes. Se lo pregunté a E7. Número de base: a pedir a F1.

## H1 — Cumplimiento sabe qué salió
**CA:** Dado un negocio con retiros mandados antes y después de una hora, cuando Cumplimiento pregunta, entonces ve los de después y los que no tienen hora, y queda registrado que miró. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — La hora y la lectura
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La hora de envío | Se guarda al ponerla en camino; reenviar no la cambia; sin mandar, vacía | `*CU11HoraDeEnvio*` | TODO |
| H1.S1.M2 | El esquema | Se aplica dos veces sobre base nueva y sobre la de la rama anterior, sin tocar filas | `base.sh` y verificación de deriva | TODO |
| H1.S1.M3 | La lectura | Los de después, los sin hora y los que a esa hora seguían en curso; sin permiso, 403; deja rastro | `*RetirosEnviados*` | TODO |
| H1.S1.M4 | Regresión | 0 fallas | `nucleo-financiero`, `auditoria`, `testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Relojes distintos entre servicios | Un cruce de décimas no aparece | Mostrar de más: quien pregunta resta un margen |
