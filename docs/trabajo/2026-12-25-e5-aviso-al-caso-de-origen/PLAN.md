# Plan — Que quien atiende el caso se entere de una devolución rechazada

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`tarifas`, `aportes`, `cumplimiento`, `conversaciones`, `apps/backoffice`) · Predecesor: `2026-12-25-e5-autorizar-reversos`
- Resultado observable: cuando se rechaza una devolución que nació de un reclamo o de un caso de soporte, quien lo atiende recibe
  una tarea con fecha límite; si a la persona ya se le había contestado, la tarea dice que es urgente.
- Kill-test: rechazar la devolución de un reclamo ya contestado y que Cumplimiento no tenga dónde verlo.

## Hallazgos (con ruta)
- `devolucion_comision.reclamo_id` existe y se guarda al pedirla (`DevolucionRepositorio`). El reembolso de cuota no guarda origen.
- `CU52AtenderReclamo.responder` lleva el reclamo directo a `CERRADO` y guarda `devolucion_comision_id` sin saber si se ejecutó.
  El caso «ya se le respondió» es entonces `fecha_respuesta` no vacía, no el estado `RESPONDIDO`.
- `cumplimiento` no tenía ningún consumidor de mensajes: este es el primero.
- `reclamo_id` de la devolución tiene clave foránea al reclamo: un aviso con un reclamo inexistente es un mensaje roto. No se marca como
  leído y termina en la cola de mensajes que no se pudieron procesar.
- «Urgente si se respondió después» se comprueba con M4, que es quien lee: la fila no lo guarda.
- El reclamo no tiene notas internas ni historial propio. El ticket de soporte sí tiene notas y asignación.

## Alcance
- IN: aviso por evento desde `tarifas` y `aportes`; tarea en `cumplimiento`; nota y reasignación en el ticket de `conversaciones`;
  dato de origen opcional en el reembolso; lista de tareas en el backoffice.
- IN (condición 184): cerrar un reclamo a favor y con monto exige una devolución que corresponda.
- OUT: reabrir el reclamo solo; contestarle a la persona solo.
- Ambigüedades registradas:
  - Plazo de la tarea y de la nueva respuesta: parámetro sin valor legal. La orquestadora lo lleva a Legal.
  - Que la devolución tenga que estar «autorizada» para cerrar es provisional: lo decide el usuario. Vive en un solo lugar.

## Revisión del diseño (R4)
- Urgente se calcula al leer, con la fecha de respuesta del reclamo: no se guarda.
- Única por clase de origen e identificador. Clave foránea solo al reclamo.
- Queda quién la tomó, quién la resolvió, con qué decisión y una nota. Quien rechazó la devolución no la cierra solo; si no hay
  otra persona, se dice y no se traba.
- Quien es la persona del reclamo no ve ni toma su tarea.
- Un aviso de un reclamo inexistente queda visible en una alarma, no solo en el registro.
- El mensaje lleva identificadores y motivo codificado; el texto del rechazo no viaja.
- La pantalla de respuesta muestra la tarea abierta.

## H1 — La devolución rechazada llega a quien atiende el reclamo
**CA:** Dada una devolución pedida por un reclamo, cuando se rechaza, entonces Cumplimiento tiene una sola tarea con su motivo y su
fecha límite, urgente si a la persona ya se le contestó.
**DoD:** suites de `tarifas` y `cumplimiento`, pacto de los dos lados, mensaje repetido, backoffice y E2E.
**Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

### H1.S1 — Aviso y tarea
**CA:** el aviso sale con el rechazo o no sale; la tarea se crea una vez. **DoD:** integración y pacto. **Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `tarifas` emite `devolucion_comision_rechazada` por outbox, solo con reclamo | identificadores y si la retiró quien la pidió; sin importe ni datos de la persona | integración + pacto → PASS | HECHO |
| H1.S1.M2 | Tabla `tarea_de_reclamo` | única por devolución; tomada y resuelta con quién y cuándo | base nueva y evolucionada iguales | HECHO |
| H1.S1.M3 | `cumplimiento` consume y crea la tarea | el mismo mensaje dos veces deja una; reclamo inexistente alarma; si se responde después del rechazo, pasa a urgente | integración → PASS | HECHO |
| H1.S1.M4 | Listar, tomar y resolver | dos personas a la vez: la toma una; sin permiso 403 | integración + web → PASS | HECHO |
| H1.S1.M5 | Alarma si vence sin que nadie la tome | métrica y aviso una vez por tarea | integración → PASS | HECHO |

### H1.S2 — Pantalla
**CA:** quien atiende reclamos la ve primero, con la fecha límite. **DoD:** unitarias, axe, E2E y capturas. **Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Tareas en la bandeja de reclamos | urgente dicho con palabras, no solo color | unitaria + E2E → PASS | HECHO (68cbc23fcf): `tareas-de-reclamo.spec.ts` y `tareas-de-reclamo.e2e.ts` (con axe), servidor simulado |
| H1.S2.M2 | Sacar del diálogo de rechazo «hoy no se entera solo» | dice que se le avisa | unitaria → PASS | HECHO (68cbc23fcf): `rechazar-lo-pendiente.spec.ts` |

## H2 — El reembolso de cuota sabe de qué caso vino
**CA:** Dado un reembolso pedido desde un caso de la misma persona, cuando se rechaza, entonces el caso recibe una nota y vuelve a
quien lo atendía; los viejos dicen que no tienen origen.
**DoD:** suites de `aportes` y `conversaciones`, pacto de los dos lados, mensaje repetido.
**Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

### H2.S1 — Origen y nota
**CA:** igual al del hito. **DoD:** igual al del hito. **Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Origen opcional al pedir: clase e identificador | van los dos o ninguno | integración + web → PASS | HECHO (68cbc23fcf, 82011bd407): `CU19CasoDeOrigenTest`, `PagosReembolsoConOrigenWebTest` |
| H2.S1.M2 | El dueño del caso comprueba que es de la misma persona | uno ajeno se rechaza sin decir si existe; si no contesta, no se pide | integración → PASS | HECHO (82011bd407): `CasoDeOrigenPorHttpTest`, `TareasDeReclamoWebTest` |
| H2.S1.M3 | `aportes` avisa el rechazo por outbox | solo con origen | integración + pacto → PASS | HECHO (68cbc23fcf): `CU19CasoDeOrigenTest` contra el pacto `aportes-casos-reembolso-rechazado` |
| H2.S1.M4 | `conversaciones` deja la nota y reasigna | repetido no duplica; la persona nunca la recibe | integración → PASS | HECHO (68cbc23fcf): `CU161ReembolsoRechazadoTest` |
| H2.S1.M5 | `cumplimiento` usa la misma tarea del H1 | única por reembolso | integración → PASS | HECHO (68cbc23fcf): `CU52TareaDeReclamoTest`, `ConsumidorDeReembolsosRechazadosKafkaTest` |

## H3 — No se le contesta «te lo devolvemos» a nadie sin una devolución que corresponda (condición 184)
**CA:** Dado un reclamo con monto, cuando se cierra a favor, entonces la devolución es de ese reclamo y persona, de la misma moneda e
importe, está autorizada y no se usó en otro reclamo.
**DoD:** suites de `tarifas` y `cumplimiento`, pacto, caída del otro servicio, base que también lo frena.
**Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

### H3.S1 — Comprobación
**CA:** igual al del hito. **DoD:** igual al del hito. **Estado:** HECHO contra dobles; el mensaje no cruzó un Kafka real

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `tarifas` informa la devolución a `cumplimiento` por ruta interna | reclamo, persona, importe, moneda y estado; sin token de servicio 401 | web + pacto → PASS | HECHO |
| H3.S1.M2 | `responder` la comprueba en un solo lugar | cada discordancia se rechaza; si `tarifas` no contesta, no se cierra | integración → PASS | HECHO |
| H3.S1.M3 | Una devolución sirve para un solo reclamo | índice único en la base; dos a la vez, entra uno | integración → PASS | HECHO |
| H3.S1.M4 | Lo pendiente de autorizar muestra la fecha límite del reclamo, con alarma antes de vencer | se ve en «por autorizar» | unitaria + integración → PASS | HECHO (68cbc23fcf): `CU33PendientesTest`, `pantalla-por-autorizar.spec.ts`, `por-autorizar.e2e.ts`; alarma ALR-77 en `probar_con_el_rol.py` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El aviso se atrasa | el reclamo sigue sin tarea | la tarea se crea con la fecha del rechazo, no con la de llegada |
| Se rechaza antes de que Cumplimiento cierre el reclamo como favorable | se contesta que se devuelve algo ya rechazado | la tarea ya está abierta; mostrarla en la pantalla de respuesta |
