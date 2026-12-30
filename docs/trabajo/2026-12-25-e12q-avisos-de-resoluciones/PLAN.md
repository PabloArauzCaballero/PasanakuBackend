# Plan — La persona se entera de lo que se resolvió sobre ella (condición 75)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12n-avisos-apagados` (#1114)
- Resultado observable: quien reclama, quien recibe una sanción y quien tiene un expediente sobre su cuenta recibe un aviso con lo que se decidió y cómo seguir
- Kill-test: se responde un reclamo y a la persona no le llega nada

## Alcance
- IN: los eventos ya publicados que hoy nadie avisa; campos aditivos en el productor para saber de quién son
- OUT: pantallas nuevas en la app; hechos de la UIF, casos y alertas de cumplimiento (**nunca** se avisan) y saldo bloqueado por autoridad
- **Va después de TEST y sin PR hasta entonces** (orquestadora, 2026-12-25)
- Ambigüedades registradas: H3

## Hallazgos
- Solo `identidad.medida_cuenta_*`, `garantia.usuario_restringido` y `cumplimiento.diligencia_observada` dicen de quién son. Los demás traen un identificador que `notificaciones` no puede resolver.
- Las causales de una medida de cuenta excluyen lavado, mora y orden de autoridad (`CausalDeMedida`): avisar no alerta a nadie investigado.
- La app no tiene pantalla para una sanción de organizador ni para una medida de cuenta: el aviso lleva a Ayuda.

## H1 — Reclamos, sanciones y expedientes de cuenta
**CA:** cada resolución avisa una vez a su persona. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Productores (aditivo)
**CA:** el evento dice de quién es. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `cumplimiento`: `usuarioId` y `codigo` en respondido, prorrogado e instancia resuelta | están en el evento | pruebas de CU-52 y CU-53 → verde | DESCARTADO (2026-12-30): reemplazada por H1.S1.M4. Los eventos no pueden llevar a la persona (`EventosReservadosContratoTest`); se sigue la propuesta del REPORTE del 2026-12-25 |
| H1.S1.M4 | (agregada) `cumplimiento` dice de quién es un reclamo o una instancia, solo a `notificaciones` y con rastro | otra identidad 403; cada lectura deja fila | `CU52DestinatarioDelAvisoTest`, `AvisoDeReclamoPactoWebTest` → verde | HECHO (2026-12-30): `DestinatarioDelAvisoDeReclamo.java`, `RutasDeAvisoDeReclamo.java`; `evidencia/reclamo-y-tarifa.txt` |
| H1.S1.M2 | `organizador`: `usuarioId` en sanción y apelación resuelta | están en el evento | `CU93Test` → verde | HECHO |
| H1.S1.M3 | `identidad`: `resultado` en la decisión de la medida | está en el evento | pruebas de CU-134 → verde | HECHO |
### H1.S2 — Avisos
**CA:** el texto dice qué pasó y cómo seguir, sin motivo libre ni datos de otros. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lectura, textos y pantalla bloqueada | cada pacto avisa a su persona; un evento viejo, a nadie | `LecturaDeResolucionesTest` → verde | HECHO (2026-12-30): los tres del reclamo en `ConsumidorDeReclamosKafka.java`; `LecturaDeReclamosTest` y `CU80AvisosDeReclamoYTarifaKafkaTest`; `evidencia/reclamo-y-tarifa.txt`. Se prende con `NOTIFICACIONES_CONSULTAS_HABILITADO` |
| H1.S2.M2 | Regresión de los cuatro servicios | 0 fallos | suites completas | HECHO |
| H1.S2.M3 | «Rechazamos tu apelación» a quien tiene la cuenta suspendida no dice «quedó firme» (pedido de la orquestadora) | dice que el plazo sigue detenido; al volver sale el definitivo | `AvisosAlRecuperarElAccesoRepositorioTest` → verde | HECHO |
| H1.S2.M4 | Recorrido con servicios reales | con `notificaciones` apagado el aviso espera; repetido, sale uno | `evidencia/recorrido-servicios-reales.txt` | HECHO |

## H2 — Restricción por deuda y recargo
**CA:** la persona sabe que quedó restringida, que puede pagar igual, y cuándo se le levantó. **DoD:** la tabla. **Estado:** HECHO
### H2.S1 — Garantía y aportes
**CA:** un aviso por hecho. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `garantia.usuario_restringido` y `restriccion_levantada`, cuando entre #1065 (E4 está cambiando ese código) | un aviso por restricción | prueba con el pacto → verde | HECHO |
| H2.S1.M2 | `aportes.recargo_generado` | un aviso por recargo, con su importe solo en la app y el correo | prueba con el pacto → verde | HECHO |

## H3 — A mucha gente a la vez (condición 137, PRODUCCIÓN)
Decisiones de la orquestadora del 2026-12-25, provisorias: la lista de afectados la carga Seguridad por identificador de persona y la confirma otra
persona; sin lista no se marca como notificado, y «notificado» sale del conteo real de entregas con los fallidos a la vista; lo ya marcado sin
destinatarios se muestra «sin constancia de aviso»; acceso solo `RESPONSABLE_SEGURIDAD` y `CUMPLIMIENTO`, con rastro. El cambio de tarifas va a la
app y al teléfono de todos, con constancia por persona, y el preaviso no empieza a contar hasta que el aviso esté guardado.

**CA:** quien tiene que enterarse recibe el aviso y queda constancia por persona. **DoD:** la tabla. **Estado:** HECHO
### H3.S1 — Incidente con datos personales
**CA:** «notificado» es lo que se entregó. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Modelo y carga de la lista, con segunda persona | nadie confirma lo que cargó | pruebas de CU-55 con el rol real → verde | DESCARTADO |
| H3.S1.M2 | Aviso por persona y conteo real | el estado sale de las constancias | recorrido con dos servicios → verde | DESCARTADO |
| H3.S1.M3 | Pantalla con fallidos y «sin constancia de aviso» | se ven | specs y capturas | DESCARTADO |
Las tres se hicieron en `docs/trabajo/2026-12-25-e12s-aviso-a-afectados`; se descartan acá para no contarlas dos veces.
### H3.S2 — Cambio de tarifas
**CA:** el preaviso cuenta desde que el aviso está guardado. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Aviso a todas las personas activas, por tandas | una vez por persona aunque se corte en el medio | prueba con dos tandas y un corte → verde | HECHO (2026-12-30): a las personas con billetera activa o limitada (`ConsultarTitularesActivos.java`), por tandas de 200 (`RecorridoDelAvisoDeTarifario.java`); `AvisoDeTarifarioRepositorioTest` y la prueba con Kafka y un corte; `evidencia/reclamo-y-tarifa.txt`. Nace apagado |
| H3.S2.M2 | El preaviso arranca con la constancia | sin constancia no entra en vigencia | prueba de CU-34 → verde | HECHO (2026-12-30): `CU34AvisoDeTarifarioTest` 7/7 (ya estaba en `dev`); `evidencia/reclamo-y-tarifa.txt`. Nace apagado (`TARIFAS_PREAVISO_DESDE_CONSTANCIA`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El texto libre de un analista llega a la persona | datos de terceros | el aviso nunca lo incluye |
