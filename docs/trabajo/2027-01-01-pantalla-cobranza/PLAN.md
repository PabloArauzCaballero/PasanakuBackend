# Plan — pantalla para levantar una restricción de cobranza y cierre de filas

- Fecha: 2027-01-01 · Rama: `claude/f1-pantalla-cobranza-20270101` (desde `origin/dev` 54e1d62333) · Predecesor: `../2026-12-31-final-recorridos/`
- Resultado observable: COLLECTIONS_AGENT y COLLECTIONS_MANAGER ven las restricciones de cobranza vigentes y levantan una desde el backoffice, con motivo, y queda quién lo hizo.
- Kill-test: el recorrido contra la pila real no deja `retirado_por` y `motivo_retiro` en la fila.

## Alcance
- IN: `servicios/garantia` (listado y filtro del levantamiento), `apps/backoffice` (pantalla, ruta, menú, textos), generados que salgan del contrato, guiones de recorrido, flujo de Actions, filas de estado de los planes citados.
- OUT: servicio `entregas`, bandeja de excepciones, `apps/movil`, TEST, otros PR, `docs/trabajo/2026-12-25-d1-pases/`.
- Decisión del dueño (2027-01-01): la pantalla es para los dos cargos de Cobranza, con motivo obligatorio y registro de quién.
- Decisiones técnicas: la pantalla y el levantamiento alcanzan solo las restricciones de cobranza; cualquier otro pedido responde igual que uno sobre algo inexistente (`levantada: false`). Nadie levanta ni lista su propia restricción (R-SEG-04). La persona se muestra por identificador y código de expediente, sin nombre ni documento.

## H1 — Levantar una restricción de cobranza desde la pantalla
**CA:** dado un operador de Cobranza, cuando levanta una restricción vigente con motivo, entonces queda levantada a su nombre y deja de listarse. **DoD:** recorrido de los dos cargos + consulta a la base. **Estado:** HECHO

### H1.S1 — Servidor
**CA:** listado paginado y levantamiento acotado. **DoD:** pruebas de `garantia` en Actions. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato y `GET /cobranza/restricciones` | paginado, con `COBRANZA_GESTIONAR`, rastro de lectura | prueba web y con base | HECHO |
| H1.S1.M2 | El levantamiento alcanza solo a las de cobranza y no a la propia | la ajena al alcance responde igual que una inexistente | prueba con base | HECHO |
| H1.S1.M3 | Autorización negativa | otro cargo 403, sin sesión 401 | prueba web | HECHO |
| H1.S1.M4 | Generados y gates del contrato | sin deriva | CI | HECHO |

### H1.S2 — Backoffice
**CA:** pantalla con los cuatro estados y sin permiso. **DoD:** pruebas del backoffice. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Pantalla, ruta y menú | lista y levanta con confirmación, motivo obligatorio, sin doble envío | specs | HECHO: specs y recorrido con deuda viva |
| H1.S2.M3 | Una sola definición de deuda viva; castigada y sin fila nunca se muestran como «sin deuda» | lista y consulta propia dicen la verdad | `CU27CobranzaTest` + recorrido | HECHO: `evidencia/deuda-rojo-verde.txt`, `evidencia/g7-cobranza.txt` |
| H1.S2.M4 | Levantar no alcanza a una ya vencida ni avisa | sin escritura ni evento | `CU27CobranzaTest` | HECHO |
| H1.S2.M5 | Tres anchos y dos temas, capturas miradas | sin desborde de la página | recorrido | HECHO: `evidencia/g7-cobranza.txt`, corrida 53177486989 |
| H1.S2.M6 | Un expediente abierto sin fila de deuda, distinto del de origen, no deja decir «sin deuda» | el total queda sin confirmar | `CU27DeudaDeLaRestriccionTest`, rojo sin el cambio | HECHO |
| H1.S2.M7 | El aviso de la app dice la deuda dada por perdida y la sin confirmar, y solo promete que pagando se levanta cuando el servidor lo afirma | pruebas de pantalla | pruebas del aviso con `flutter test` | HECHO |
| H1.S2.M2 | Accesibilidad | sin violaciones | spec a11y | HECHO |

### H1.S3 — Recorrido
**CA:** los dos cargos hacen la tarea. **DoD:** salida del guion en Actions. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Recorrido de COLLECTIONS_AGENT y COLLECTIONS_MANAGER | fila con `retirado_por` del operador | guion + consulta | HECHO |
| H1.S3.M2 | Capturas miradas | se ven la lista y el resultado | capturas | HECHO |

## H2 — Cierre de filas con evidencia
**CA:** cada fila cierra solo si la evidencia cumple lo que pide. **DoD:** cita de la salida. **Estado:** HECHO

### H2.S1 — Filas
**CA:** estado actualizado. **DoD:** diff. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | final-recorridos H1.S6.M6 | evaluada contra su criterio | evidencia citada | HECHO |
| H2.S1.M2 | final-recorridos H1.S6.M5: tablero de sistemas con cifras | cifras vistas | recorrido con OpenTelemetry en Actions | HECHO |
| H2.S1.M3 | Suite de la app en Linux (dos filas) | salida literal del job | `gh run view` | HECHO |
| H2.S1.M4 | Filas que repiten el recorrido de los cargos | cierran solo con los 37 | matriz de cargos | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Mitigación |
|---|---|
| Sin Docker en la Mac | pruebas con base en Actions |
| Disco escaso | solo pruebas dirigidas |
