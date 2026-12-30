# Plan — Detección de umbral UIF y eventos sin datos sensibles (E18)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-permisos-reales`
- Rama: `claude/e18-uif-eventos-20261225` · Revisan: R4 (acceso y reserva), R6 (el resto)
- Resultado observable: cada operación de billetera confirmada se evalúa sola contra los umbrales vigentes; Cumplimiento
  ve en el backoffice los formularios generados y los pendientes; ningún evento lleva identidad con condición PEP ni montos.
- Kill-test: confirmar en el libro operaciones que sumen el umbral y mirar si existe el registro. Si no existe, no está hecho.

## Alcance
- IN: `servicios/cumplimiento` (motor, oyente, puesta al día, control, lecturas), `servicios/nucleo-financiero` (evento con
  identificador y lectura de servicio), modelo y reglas SQL de UIF desde su fuente, backoffice de cumplimiento, esquemas de
  eventos, fichas CU-41, CU-42 y CU-03.
- OUT: remisión real a la UIF (CU-43), cambiar importes legales, `.github`, versiones de dependencias. El formulario para
  la persona y las alertas de operación inusual (CU-44) son etapas posteriores, con su propio plan.

## Hechos (fase 1)
- Norma: R.A. UIF/050/2026, arts. 52 y 53, leída en
  <https://www.uif.gob.bo/wp-content/uploads/2026/06/R.A.50.2026-f-con-anexos-y-firma-colores.pdf> el 2026-12-25
  (sha256 `dd4882e0ea5eeb2c03a1dc5371eefa3bea5798d56ce0697a64140f4252f02e7f`). Importes y ventanas de
  `infra/seeders/minimos/06-umbrales-uif.json` coinciden para los conceptos que ofrece el producto.
- Art. 52 I i): carga «y/o» retiro acumulan «en su conjunto». Art. 53 I d): acumulan solo las menores al umbral individual.
  Los dos: la ventana empieza en la operación posterior a la última que superó el umbral.
- GAFI, Recomendaciones (edición octubre 2025, copia en
  <https://www.cr.gov.hk/en/compliance/aml_cft/FATF/FATF_Recommendations.pdf>): R.20 (reportar sospechas), R.21 b)
  (prohibido revelar que se presenta un reporte de sospecha o información relacionada), nota interpretativa de la R.29 §2
  (la unidad recibe además declaraciones por umbral que exija la ley nacional).
- El libro inserta transacciones en un solo punto: `LibroDeBilletera.escribir`.
- `registro_operacion_relevante` es append-only y con RLS forzada (rol privilegiado o sistema).
- Fuera de cumplimiento, el único oyente de sus eventos es `cribado_resuelto` (publicidad).

## Ambigüedades registradas (a confirmar con Cumplimiento)
| # | Pregunta | Supuesto tomado |
|---|---|---|
| A1 | Texto del formulario de origen y destino para la persona (art. 52 II y CU-41 paso 5) | Decidido por la orquestadora: segunda etapa, formulario neutro e igual para todos, sin frenar la operación. Hasta que Cumplimiento valide el texto, el PCC-01 queda con declaración pendiente |
| A2 | Fecha de publicación de la norma en prensa, que es su vigencia | No se inventa: se usa la vigencia del catálogo |
| A3 | ¿Una carga por transferencia bancaria cuenta además como operación electrónica? | No: se mantiene la clasificación de `Restricciones.md` |
| A4 | Tratamiento de socios comerciales (persona jurídica) | Se guardan como «sin titular persona» y se muestran; no generan formulario |
| A5 | Art. 53 I e) y f) (giro, remesa) figuran como acumulados en el catálogo | No aplican al producto (ADR-039); no se tocan |
| A7 | Suma por inciso, «solo menores» y reinicio por operación (H1.S2.M2) | Se aplican según el texto de los artículos, provisorias hasta el visto de Cumplimiento |
| A6 | ¿El instructivo de entidades de intermediación financiera aplica tal cual? | Sí, como dice `docs/Cumplimiento.md` |

## Orden de entrega (decisión de la orquestadora, 2026-12-25)
1. H0 y H1 a H3 van juntas en un PR (cambio del mismo día, por el costo medido en H0.S1.M10). El commit `ac67c38c`, con H0 solo,
queda de reserva. El motor de cumplimiento entra y el de la base sale juntos, con prueba de que ven las mismas operaciones,
incluidas las que se confirman durante el cambio.

## H0 — Alcanzar un umbral no frena la operación y deja su registro
**CA:** Dada una persona cuya operación alcanza un umbral, cuando la confirma, entonces se completa como cualquier otra y
queda un registro para Cumplimiento.
**DoD:** pruebas con `svc_nucleo_financiero`, por HTTP, y migración sobre una base con el esquema de dev.
**Estado:** HECHO

### H0.S1 — Registro en la misma transacción
**CA:** el de H0. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H0.S1.M1 | El registro nace completo: motivo de declaración pendiente y ventana que cita el registro anterior | Carga, retiro, transferencia y aporte, justo debajo, en y sobre el umbral: se completan, con 0 o 1 registro | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU41OperacionesEnElUmbral*'` → verde | HECHO |
| H0.S1.M2 | Dos operaciones a la vez | Se completan las dos y queda un registro, también desde dos billeteras de la misma persona | el mismo comando | HECHO |
| H0.S1.M3 | Por HTTP | La respuesta no se distingue de la de una operación común | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU41EnElUmbralPorHttp*'` → verde | HECHO |
| H0.S1.M4 | Base con el esquema de dev y datos | Aplicar `sql/` encima dos veces termina en 0 y la operación se registra | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` dos veces → 0 | HECHO |
| H0.S1.M5 | Regresión y verificadores | nucleo-financiero y cumplimiento en verde | `integrationTest` de los dos, `testBarrido`, `verificar_*.py` | HECHO |
| H0.S1.M6 | La ventana siguiente empieza en la operación posterior a la que alcanzó el umbral | El mismo día y en el mismo instante: 1.000 y 5.000 → 2 registros; 1.000 y 400 → 1; ninguna operación queda sin contar ni cuenta dos veces | `integrationTest --tests '*CU41VentanaSiguiente*'` → verde | HECHO |
| H0.S1.M7 | La secuencia del libro es el orden en que se confirman las transacciones | Cuatro de 5.000 a la vez, 25 vueltas → 4 registros siempre; diez de 250 a la vez → 2; una con fecha anterior también se mide | `integrationTest --tests '*CU41VentanaSiguiente*'` → verde | HECHO |
| H0.S1.M8 | El control no decide si la operación se completa | Con el control sin poder evaluar, la operación se completa, queda la constancia y al reintentar aparece un solo registro | `integrationTest --tests '*CU41ControlNoFrena*'` → verde | HECHO |
| H0.S1.M9 | Alarma ALR-07 | Suena con una constancia abierta, no se repite y se resuelve | `bash despliegue/ensayos/alarmas/ensayo_alarmas.sh` → PASS | HECHO |
| H0.S1.M10 | El acumulado parte de las operaciones de la persona | Lee casi las mismas páginas con 100 y con 20.000 operaciones ajenas; ocho a la vez de tipos mezclados, 200 vueltas, sin perdidas, repetidas ni fallidas | `integrationTest --tests '*AcumuladoDeUnaPersona*' --tests '*CU41MuchasALaVez*'` → verde | HECHO |

## H1 — Las operaciones reales generan su registro
**CA:** Dado un umbral vigente, cuando las operaciones confirmadas de una persona lo alcanzan, entonces existe un registro por
umbral, una sola vez, aunque el aviso llegue repetido, tarde, desordenado o después de una caída.
**DoD:** suites de cumplimiento y nucleo-financiero en verde con su rol de base; punta a punta con Kafka real; deriva vacía.
**Estado:** HECHO

### H1.S1 — nucleo-financiero publica el hecho y responde por él
**CA:** cada transacción confirmada avisa solo con su identificador y Cumplimiento puede leerla. **DoD:** pruebas del
servicio. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Evento `transaccion_aplicada` por outbox en la escritura del libro | La carga tiene solo `transaccionId`; si la transacción falla no hay evento | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*OperacionesConfirmadas*'` → verde | HECHO |
| H1.S1.M2 | Lectura de servicio: una operación y página por secuencia | Solo `SERVICIO_CUMPLIMIENTO`; otra identidad recibe 403 | `./gradlew :servicios:nucleo-financiero:webTest --tests '*OperacionesConfirmadas*'` → verde | HECHO |

### H1.S2 — Cumplimiento evalúa
**CA:** el registro sale del motor con ventana, tipo de cambio y umbral aplicados. **DoD:** pruebas del motor y del caso de
uso con `svc_cumplimiento`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Tabla `operacion_evaluada_uif` desde el modelo | Una fila por transacción, con RLS y rol real | `python3 scripts/verificar_boveda.py` y aplicar `sql/` dos veces → sin error | HECHO |
| H1.S2.M2 | Motor puro de ventanas | Reinicio por operación, bordes, menores, tardíos | `./gradlew :servicios:cumplimiento:test --tests '*VentanaDeAcumulacion*'` → verde | HECHO |
| H1.S2.M3 | Caso de uso con inbox y candado por persona | Repetido, desordenado, simultáneo y reverso: un registro por umbral | `./gradlew :servicios:cumplimiento:integrationTest --tests '*EvaluacionDeOperaciones*' --tests '*OperacionesSimultaneas*'` → verde | HECHO |
| H1.S2.M4 | Oyente de Kafka | Mensaje mal formado va a la cola muerta; el válido se evalúa | `./gradlew :servicios:cumplimiento:integrationTest --tests '*OperacionesPorKafka*'` → verde | HECHO |
| H1.S2.M5 | Puesta al día por secuencia y reintento de pendientes | Tras una caída no falta ninguna operación | `./gradlew :servicios:cumplimiento:integrationTest --tests '*PuestaAlDiaDeOperaciones*'` → verde | HECHO |
| H1.S2.M6 | Un solo motor: el de cumplimiento reemplaza al de la base | La operación se confirma y su registro aparece | `./gradlew :servicios:nucleo-financiero:integrationTest` → verde | HECHO |
| H1.S2.M7 | Sin umbral vigente con norma no arranca fuera de local y test | El arranque falla y dice cuál falta | `./gradlew :servicios:cumplimiento:integrationTest --tests '*GuardiaDeUmbrales*'` → verde | HECHO |
| H1.S2.M8 | Orden de confirmación y cruzadas | 1.600 transferencias cruzadas entre dos personas: ninguna falla y hay un aviso por cada una | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciasCruzadas*' --tests '*OperacionesConfirmadas*'` → verde | HECHO |

## H2 — Cumplimiento lo ve y se entera si falta
**CA:** Dada una persona con el permiso, cuando abre la pantalla, entonces ve generados, pendientes y faltantes, y queda rastro.
**DoD:** pruebas web, de backoffice y capturas inspeccionadas. **Estado:** HECHO

### H2.S1 — Lecturas y control
**CA:** la comparación entre debidos y generados se consulta y alarma. **DoD:** pruebas del servicio. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Listado con permiso propio y rastro de lectura | Sin permiso 403; con permiso, una fila de rastro por persona vista | `./gradlew :servicios:cumplimiento:webTest --tests '*OperacionesUif*'` → verde | HECHO |
| H2.S1.M2 | Comparación de debidos y generados | Un faltante provocado aparece | `./gradlew :servicios:cumplimiento:integrationTest --tests '*PuestaAlDiaDeOperaciones*'` → verde | HECHO |
| H2.S1.M3 | Métrica y alarma | La alarma existe y nombra la métrica real | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*Alarmas*'` → verde | HECHO |
| H2.S1.M4 | Declaración que llega después y reporte mensual | La declaración se une por la operación, con origen y destino; al preparar el reporte se ve cuántas faltan | `./gradlew :servicios:cumplimiento:integrationTest --tests '*FormulariosDeOperaciones*' --tests '*CU43*'` → verde | HECHO |

### H2.S2 — Pantalla
**CA:** cuatro estados resueltos, en tres anchos y dos temas. **DoD:** pruebas y capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Página de formularios UIF en el backoffice | Solo la ve quien tiene el permiso | pruebas de `apps/backoffice` del módulo → verde | HECHO |
| H2.S2.M2 | Prueba visual | Capturas inspeccionadas, consola sin errores | observación de las capturas publicadas como artifact | HECHO (2026-12-30): 36 pasan sin errores de consola y las 36 capturas miradas; salida en `evidencia/capturas-uif-20261230.txt` (las imágenes no se versionan; no se publicó artifact) |

## H3 — Los eventos no llevan datos sensibles y nadie delata
**CA:** ningún evento de estos temas lleva condición PEP, nivel de riesgo ni montos; la persona no se entera.
**DoD:** esquemas verificados y prueba de reserva. **Estado:** HECHO

### H3.S1 — Eventos y reserva
**CA:** lo de arriba, demostrado. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Eventos UIF, PEP y límites: identificadores o fuera | El esquema extraído no tiene esos campos | `./gradlew :servicios:cumplimiento:contractTest --tests '*EventosReservados*'` → verde | HECHO |
| H3.S1.M2 | Prueba de reserva | Al cruzar el umbral, respuesta, avisos y eventos de la persona son iguales a los de quien no lo cruza | `./gradlew :servicios:cumplimiento:integrationTest --tests '*ReservaDeOperaciones*'` → verde | HECHO |
| H3.S1.M3 | Fichas CU-41, CU-42, CU-03 y reglas al día | La documentación dice lo que el código hace | `python3 scripts/verificar_boveda.py` → 0 | HECHO |
| H3.S1.M4 | Barridos y generados antes de subir | Todo verde, un solo push | `./gradlew :plataforma:comun-pruebas:testBarrido` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Retirar el motor de la base sin tener activo el oyente | Operaciones sin evaluar | Mismo PR; la puesta al día por secuencia cubre el hueco |
| Cambios de E15 y E1 en el libro | Conflicto | Avisado; cambio mínimo en un punto |
| Falta el tipo de cambio del día | No se puede convertir | Queda pendiente, se reintenta y alarma; nunca se descarta |
