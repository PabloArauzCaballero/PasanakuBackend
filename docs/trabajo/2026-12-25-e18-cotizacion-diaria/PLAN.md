# Plan — Cotización diaria para el control de umbrales (condición 102, E18)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: UIF (condición 88), `claude/e18-uif-eventos-20261225` en 99ea7709f
- Rama: `claude/e18-cotizacion-diaria-20261225` · Es de PRODUCCIÓN: sin turno hasta que salga TEST
- Resultado observable: cada operación en bolivianos se mide con la cotización oficial vigente de su día, y se puede ver cuál fue.
  Si la oficial falta, dos personas de Tesorería cargan una a mano; si nadie la carga, la operación se completa y queda pendiente de medir.
- Kill-test: cargar solo la oficial del día (dólar → boliviano) y avisar una operación de Bs 10.000: hoy queda pendiente de medir.

## Hechos
- `tarifas` descarga cada día la oficial del BCB (dólar → boliviano) y la guarda en `catalogo.tipo_cambio` con fuente, URL, fecha y hora. No deriva la inversa.
- `cumplimiento` busca boliviano → dólar en esa misma tabla. Solo la cargan las semillas, y no mira su antigüedad.
- `catalogo` es el catálogo compartido: todos los servicios lo leen; `cumplimiento` no escribe en él.
- La unicidad de la tabla es por par y fecha: hoy no entran una oficial y una manual del mismo día.
- CU-41 y CU-42 vuelven a calcular los dólares con el tipo de cambio en vez de usar lo medido.

## Alcance
- IN: freno y corrección de una manual, volver a medir lo medido con una corregida, conversión en un solo lugar, vigencia configurable, qué cotización se usó en cada medición, carga manual por dos personas, alarma antes de vencer.
- OUT: qué cotización corresponde (la define Cumplimiento), el cálculo de comisiones de `tarifas`.
- Ambigüedades:
  - Compra, venta u oficial única: se usa la oficial única que publica la portada del BCB. A confirmar: Cumplimiento.
  - Vigencia de 5 días: provisoria. A confirmar: Cumplimiento.
  - Una operación se mide con la última publicada y se vuelve a medir si llega la de su día. A confirmar: Cumplimiento.
  - Roles: piden y autorizan quienes tienen `TESORERIA_OPERAR` (hoy TESORERIA y FINANCE_MANAGER), siempre dos personas. D1 no tiene nada decidido. A confirmar: orquestadora y E13.

## H1 — Medir con la oficial vigente
**CA:** Dada una operación en bolivianos, cuando hay una oficial de hasta 5 días, entonces se mide con ella y queda guardado cuál fue; si no la hay, queda pendiente y se mide sola cuando llega.
**DoD:** `:servicios:cumplimiento:{test,integrationTest,webTest,testBarrido}` en verde; esquema aplicado dos veces; humo.
**Estado:** HECHO

### H1.S1 — Conversión y vigencia
**CA:** Un solo lugar convierte y nadie recalcula. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Función de conversión con el redondeo declarado | Divide por la oficial, al par, a 2 decimales; rechaza cero o negativa | `:servicios:cumplimiento:test --tests '*CotizacionDelDolar*'` → verde | HECHO |
| H1.S1.M2 | Elegir la cotización | La más nueva hasta el día de la operación y dentro de la vigencia; el mismo día, la oficial antes que la manual | `integrationTest --tests '*CotizacionDeUmbrales*'` → verde | HECHO |
| H1.S1.M3 | Guardar con qué se midió | Tasa, fecha y fuente en cada medición; la base rechaza una medición en bolivianos sin ellas | el mismo → verde | HECHO |
| H1.S1.M4 | Vencida o ausente queda pendiente y se recupera | A los 5 días mide, a los 6 no; al cargarla se mide sola | el mismo → verde | HECHO |
| H1.S1.M5 | CU-41 y CU-42 usan los dólares ya medidos | Ninguno multiplica ni divide | `:servicios:cumplimiento:integrationTest` → verde | HECHO |

## H2 — Carga manual por dos personas
**CA:** Dado un día sin oficial, cuando una persona de Tesorería pide una cotización con su fuente y otra la autoriza, entonces rige para ese día hasta que llegue la oficial.
**DoD:** suites de `tarifas` y backoffice en verde.
**Estado:** HECHO

### H2.S1 — Pedido y autorización
**CA:** Nadie autoriza la suya. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Una oficial y una manual del mismo día conviven | La oficial que llega después entra y gana; la manual no se borra | `:servicios:tarifas:integrationTest --tests '*Cotizacion*'` → verde | HECHO |
| H2.S1.M2 | Pedir | Exige fecha, valor y fuente a la vista; con oficial de ese día se rechaza | el mismo → verde | HECHO |
| H2.S1.M3 | Autorizar o rechazar | Otra persona; dos a la vez resuelven una sola vez; repetir no duplica | el mismo → verde | HECHO |
| H2.S1.M4 | Permisos | Sin token, otro rol o la misma persona no pueden | `:servicios:tarifas:webTest` → verde | HECHO |
| H2.S1.M5 | Pantalla | Pedir, ver la fuente y autorizar, en tres anchos y dos temas | pruebas y capturas miradas del backoffice | HECHO |

## H3 — Aviso antes de vencer
**CA:** Dada una última cotización con 3 días o más, cuando corre la alarma, entonces avisa a quien puede cargarla.
**DoD:** ensayo de alarmas en verde.
**Estado:** DESCARTADO

### H3.S1 — Alarma
**CA:** Suena antes de vencer y calla con una nueva. **DoD:** ensayo. **Estado:** DESCARTADO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regla y guía | Suena a los 3 días y calla a los 2 | `despliegue/ensayos/alarmas/ensayo_alarmas.sh` → PASS | DESCARTADO |

H3.S1.M1 se descarta: la ALR-25 de E6 (condición 100) ya vigila la misma cotización, a los 3 días, con aviso a Tesorería. Se le pidió que
su texto nombre también las operaciones sin medir.

## H4 — Una manual equivocada se frena, se corrige y se vuelve a medir
Agregado el 2026-12-25 por pedido de la orquestadora y de la revisión de dinero (R7).
**CA:** Dada una cotización manual equivocada, cuando dos personas la corrigen, entonces lo medido con ella se vuelve a medir y quedan las dos medidas a la vista, sin tocar lo ya informado.
**DoD:** suites de `tarifas`, `cumplimiento` y backoffice en verde; esquema aplicado dos veces.
**Estado:** HECHO

### H4.S1 — Freno y corrección
**CA:** Nadie corrige ni autoriza solo. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Freno por desvío | Pasado el umbral provisorio, o sin oficial, autorizar exige motivo | `:servicios:tarifas:integrationTest --tests '*Cotizacion*'` → verde | HECHO |
| H4.S1.M2 | Corregir con otra | Dos personas; la anterior queda; dos a la vez dejan una vigente | el mismo → verde | HECHO |
| H4.S1.M3 | Pantalla | Muestra el desvío, pide el motivo y permite corregir | pruebas y capturas miradas del backoffice | HECHO |

### H4.S2 — Volver a medir
**CA:** Nada se duplica ni se pisa. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Volver a medir operaciones y ventanas | Medida de más y de menos; repetir y correr dos a la vez no duplica; no falta ningún formulario | `:servicios:cumplimiento:integrationTest --tests '*CotizacionCorregida*'` → verde | HECHO |
| H4.S2.M2 | Las dos medidas a la vista | El control las muestra, sin personas, y deja rastro de quien miró | el mismo, `webTest` y capturas miradas | HECHO |
| H4.S2.M4 | Volver a medir si la cotización del día llega después (pedido de R4) | La medida no depende de la hora en que se cargó; si vale lo mismo no se toca | el mismo → verde | HECHO |
| H4.S2.M3 | Distinguir los dos sentidos del tipo de cambio guardado | Cada registro dice con qué fila del catálogo se midió | el mismo → verde | HECHO |

### H4.S3 — Cuántas esperan
**CA:** Tesorería ve si hace falta cargar una. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S3.M1 | Contar en la pantalla las sin medir por falta de cotización | Total y días, sin personas ni importes | `webTest --tests '*OperacionesUifWeb*'` y pantalla → verde | HECHO |
| H4.S3.M2 | Cargar una a mano mide las que esperaban | Las de ese día y las siguientes mientras sirva | `integrationTest --tests '*CotizacionDeUmbrales*'` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un ambiente sin salida al BCB | Todo queda pendiente de medir | La alarma y la carga manual; el dinero nunca se frena |
| Mediciones anteriores guardaron la inversa | Volver a calcular con ellas daría otro importe | Se usa el importe ya medido; solo se vuelve a medir lo hecho con una manual corregida |
