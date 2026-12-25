# Plan — Avisar de verdad a las personas afectadas por un incidente (condición 137, primera parte)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12q-avisos-de-resoluciones` (H3)
- Resultado observable: Seguridad carga a quién afectó un incidente, otra persona lo confirma, cada afectado recibe su aviso y la pantalla dice a cuántos les llegó y a cuántos no
- Kill-test: marcar «titulares notificados» sin que nadie haya recibido nada (hoy se puede)

## Alcance
- IN: `cumplimiento` (CU-55), `notificaciones` (un aviso nuevo y su constancia), pantalla de incidentes del backoffice
- OUT: `cumplimiento.uif_*`, `caso_*`, `alerta_*`: nunca avisan a la persona. El aviso de cambio de tarifas (condición 137, segunda parte) va aparte
- Ambigüedades registradas: ver abajo

## Decisiones (orquestadora, 2026-12-25, provisorias)
La lista se carga por identificador de persona, nunca datos; la confirma otra persona; sin lista no se marca notificado; «notificado» sale del conteo real, con los fallidos a la vista; lo ya marcado sin destinatarios se muestra «sin constancia de aviso»; acceso solo de Seguridad y Cumplimiento, con rastro.

Supuestos míos, a confirmar con Cumplimiento:
- «Cumplimiento» es el rol `OFICIAL_CUMPLIMIENTO`. Los analistas no entran.
- A las 24 h sin constancia, una persona se muestra como «no le llegó». Es configurable y no es un plazo legal.
- Se cierra solo si les llegó a todos y son los declarados. Si no, lo piden y confirman dos personas (orquestadora; lo confirma Cumplimiento).

## H1 — «Notificado» significa que les llegó
**CA:** no hay forma de marcarlo sin entregas. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Servidor
**CA:** lista de dos personas, un evento por afectado, constancia de vuelta. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Modelo y reglas en la base (R-SEG-21) | la base rechaza confirmar lo propio y notificar sin entregas | esquema dos veces y `AvisoALosAfectadosRepositorioTest` → verde | HECHO |
| H1.S1.M2 | Cargar, confirmar, descartar y leer, con permisos y rastro | nadie confirma lo que cargó; otro rol recibe 403 | `CU55AvisoALosAfectadosTest`, `AvisoALosAfectadosRepositorioTest` y prueba web → verde | HECHO |
| H1.S1.M3 | Aviso por persona y su constancia en `notificaciones` | un aviso por persona aunque el evento se repita | prueba con el pacto → verde | HECHO |
| H1.S1.M4 | La constancia vuelve a `cumplimiento` | repetida no cuenta dos veces; de otra persona se rechaza | `ConsumidorDeAvisosGuardadosKafkaTest` y recorrido con Kafka real → verde | HECHO |
### H1.S2 — Pantalla
**CA:** se ve a cuántos les llegó, a cuántos no y qué falta. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Detalle del incidente con carga, confirmación, conteo y «sin constancia de aviso» | cuatro estados, tres tamaños, dos temas | specs, accesibilidad y capturas miradas | HECHO |
### H1.S3 — Cierre
**CA:** nada roto alrededor. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Recorrido con los dos servicios reales | con `notificaciones` apagado el conteo no avanza; al volver, llega a todos una vez | `evidencia/recorrido.txt` | HECHO |
| H1.S3.M2 | Regresión | 0 fallos | suites, controles y barrido | HECHO |
| H1.S3.M3 | Las pruebas de `notificaciones` con Kafka limpian con el proceso detenido (agregada: fallaron dos en la regresión) | tres corridas seguidas sin fallos | `integrationTest --rerun` tres veces → verde | HECHO |

## H2 — Que el aviso sirva y llegue a todos (pedido de la orquestadora, 2026-12-25)
**CA:** la persona lee qué tipo de datos se alcanzaron, desde cuándo, qué hacer y dónde consultar; a quien no tiene canal le avisa una persona y queda constancia aparte. **DoD:** la tabla. **Estado:** HECHO
### H2.S1 — Texto, correo y otro medio
**CA:** igual que el hito. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Tipos de datos y fecha en la lista, confirmados por las dos personas, y en el aviso | un tipo desconocido se rechaza; el texto más largo entra en la bandeja | `AvisoALosAfectadosRepositorioTest` de los dos servicios y `AvisoEntraEnLaBandejaTest` → verde | HECHO |
| H2.S1.M2 | Con la cuenta bloqueada, el correo aceptado es constancia; el push no | prueba con los dos canales | igual → verde | HECHO |
| H2.S1.M3 | Aviso por otro medio: quién, cuándo y cómo, contado aparte | no se puede cambiar ni registrar dos veces | `CU55AvisoALosAfectadosTest` → verde | HECHO |
| H2.S1.M4 | Pantalla | capturas miradas | `test:front`, `test:a11y`, `aviso-a-afectados.e2e.ts` → verde | HECHO |
| H2.S1.M5 | Repetir el recorrido con servicios reales y la regresión completa | sin fallos | `evidencia/recorrido.txt` nuevo | HECHO |

## H3 — Que «notificado» no mienta con dos listas ni con números distintos (revisión de R3 y orquestadora, 2026-12-25)
**CA:** no se cierra con una lista sin confirmar, ni solo si los declarados no son los de las listas. **DoD:** la tabla. **Estado:** HECHO
### H3.S1 — Cierre con dos personas
**CA:** igual que el hito. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Con una lista sin confirmar no se cierra ni solo ni a mano; al confirmar más gente se reabre | cada camino con su prueba | `CierreDelAvisoRepositorioTest` → verde | HECHO |
| H3.S1.M2 | Lo piden y confirman dos personas, con motivo, sobre los mismos números, y queda en la bitácora | si los números cambian, se rechaza | igual, y `CU55AvisoALosAfectadosTest.criterio9` → verde | HECHO |
| H3.S1.M3 | La base impide el alta ya avisada, descartar a uno confirmado, mover la fila y reescribir la lista | cada escritura se rechaza | `CierreDelAvisoRepositorioTest.loQueImpideLaBase` → verde | HECHO |
| H3.S1.M4 | Pantalla: los dos números, el motivo y el pedido | capturas miradas | `test:front`, `test:a11y`, `aviso-a-afectados.e2e.ts` → verde | HECHO |

## H4 — La cantidad puede cambiar y nadie cierra lo que avisó (R3 y orquestadora, 2026-12-25)
**CA:** la estimación se actualiza sin pisar la anterior, y quien avisó por otro medio no confirma el cierre. **DoD:** la tabla. **Estado:** HECHO
### H4.S1 — Estimación y avisos a mano
**CA:** igual que el hito. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Estimaciones: vale la última; bajar pide dos personas | la primera no se pisa; a solas, la base lo rechaza | `CU55AvisoALosAfectadosTest.criterio10` y `CierreDelAvisoRepositorioTest` → verde | HECHO |
| H4.S1.M2 | Aviso por otro medio solo a quien «no le llegó», con rastro, sin cerrar solo | en camino se rechaza | `otroMedioSoloAlQueNoLeLlego` → verde | HECHO |
| H4.S1.M3 | El cierre lo confirma alguien que no registró esos avisos | el servicio y la base lo rechazan | igual → verde | HECHO |
| H4.S1.M4 | Al reabrir queda la fecha anterior | figura en la bitácora | `subirLaCantidad` → verde | HECHO |
| H4.S1.M5 | Pantalla | capturas miradas | `test:front`, `test:a11y`, `aviso-a-afectados.e2e.ts` → verde | HECHO |
| H4.S1.M6 | Lo escrito sobrevive a un corte, a «Actualizar» y a lo que se guarda en otra tarjeta; «Actualizar» siempre a mano; el foco va al resultado (revisión de R2) | 40 identificadores y su casilla siguen después de releer | `pantalla-de-incidente.conserva.spec.ts` y `aviso-a-afectados.e2e.ts` → verde | HECHO |
| H4.S1.M7 | Una estimación nace sin resolver y la cantidad del incidente no se pisa (revisión de R3) | la base rechaza las dos | `estimacionesInvalidas` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El aviso dice de más | alerta a quien atacó o expone a otra persona | texto fijo, sin tipo, causa ni cantidad de afectados |
| Lista equivocada | asustar a gente sin motivo | segunda persona y tope por lista |
