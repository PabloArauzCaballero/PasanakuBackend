> **AVANCE: 30 / 30 — 100 %.**

# Reporte — Detección de umbral UIF y eventos sin datos sensibles (E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-uif-eventos-20261225`
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en el servidor de TEST.

Alcanzar un umbral de la UIF no frena la operación de la persona. El libro avisa cada operación confirmada, solo con su
identificador, y `cumplimiento` la mide después y registra el formulario que corresponde. Si algo se cae, una puesta al día lo
recupera. Cumplimiento lo ve en una pantalla propia y una alarma avisa si falta algo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Carga, retiro, transferencia y aporte se completan justo debajo, en y sobre el umbral, con 0 o 1 registro | `integrationTest --tests '*CU41OperacionesEnElUmbral*'` | PASS, `evidencia/H0.S1-pruebas.txt` |
| H0.S1.M2 | Dos operaciones a la vez: se completan las dos y queda un registro | el mismo | PASS |
| H0.S1.M3 | Por HTTP, la respuesta no se distingue de la de una operación común | `integrationTest --tests '*CU41EnElUmbralPorHttp*'` | PASS |
| H0.S1.M4 | Se aplica sobre una base con el esquema de dev y datos, dos veces | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` | PASS, `evidencia/H0.S1.M4-migracion.txt` |
| H0.S1.M5 | Regresión y verificadores | ver «Evidencia» | PASS |
| H0.S1.M6 | La ventana siguiente empieza en la operación posterior a la que alcanzó el umbral, por la secuencia del libro | `integrationTest --tests '*CU41VentanaSiguiente*'` | PASS, `evidencia/H0.S1.M6-ventana.txt` |
| H0.S1.M7 | La secuencia del libro es el orden en que se confirman las transacciones; varias a la vez quedan todas contadas | `integrationTest --tests '*CU41VentanaSiguiente*'` | PASS, `evidencia/H0.S1.M7-orden-y-pendientes.txt` |
| H0.S1.M8 | Si no se puede evaluar, la operación se completa y queda pendiente con su constancia | `integrationTest --tests '*CU41ControlNoFrena*'` | PASS, el mismo |
| H0.S1.M9 | Alarma ALR-07 para Cumplimiento, con su procedimiento | `ensayo_alarmas.sh` | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H0.S1.M10 | El costo del control no crece con las operaciones ajenas; ocho a la vez de tipos mezclados quedan exactas | `integrationTest --tests '*AcumuladoDeUnaPersona*' --tests '*CU41MuchasALaVez*'` | PASS, `evidencia/H0.S1.M10-costo.txt` |
| H1.S1.M1 | Evento `transaccion_aplicada` por outbox en la escritura del libro | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*OperacionesConfirmadas*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S1.M2 | Lectura de servicio: una operación y página por secuencia | `./gradlew :servicios:nucleo-financiero:webTest --tests '*OperacionesConfirmadas*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M1 | Tabla `operacion_evaluada_uif` desde el modelo | `python3 scripts/verificar_boveda.py` y aplicar `sql/` dos veces → sin error | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M2 | Motor puro de ventanas | `./gradlew :servicios:cumplimiento:test --tests '*VentanaDeAcumulacion*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M3 | Caso de uso con inbox y candado por persona | `./gradlew :servicios:cumplimiento:integrationTest --tests '*EvaluacionDeOperaciones*' --tests '*OperacionesSimultaneas*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M4 | Oyente de Kafka | `./gradlew :servicios:cumplimiento:integrationTest --tests '*OperacionesPorKafka*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M5 | Puesta al día por secuencia y reintento de pendientes | `./gradlew :servicios:cumplimiento:integrationTest --tests '*PuestaAlDiaDeOperaciones*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M6 | Un solo motor: el de cumplimiento reemplaza al de la base | `./gradlew :servicios:nucleo-financiero:integrationTest` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M7 | Sin umbral vigente con norma no arranca fuera de local y test | `./gradlew :servicios:cumplimiento:integrationTest --tests '*GuardiaDeUmbrales*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H1.S2.M8 | Orden de confirmación y cruzadas | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciasCruzadas*' --tests '*OperacionesConfirmadas*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H2.S1.M1 | Listado con permiso propio y rastro de lectura | `./gradlew :servicios:cumplimiento:webTest --tests '*OperacionesUif*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H2.S1.M2 | Comparación de debidos y generados | `./gradlew :servicios:cumplimiento:integrationTest --tests '*PuestaAlDiaDeOperaciones*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H2.S1.M3 | Métrica y alarma | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*Alarmas*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H2.S1.M4 | Declaración que llega después y reporte mensual | `./gradlew :servicios:cumplimiento:integrationTest --tests '*FormulariosDeOperaciones*' --tests '*CU43*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H2.S2.M1 | Página de formularios UIF en el backoffice | pruebas de `apps/backoffice` del módulo → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H3.S1.M1 | Eventos UIF, PEP y límites: identificadores o fuera | `./gradlew :servicios:cumplimiento:contractTest --tests '*EventosReservados*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H3.S1.M2 | Prueba de reserva | `./gradlew :servicios:cumplimiento:integrationTest --tests '*ReservaDeOperaciones*'` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H3.S1.M3 | Fichas CU-41, CU-42, CU-03 y reglas al día | `python3 scripts/verificar_boveda.py` → 0 | PASS, `evidencia/H1-H3-segunda-entrega.txt` |
| H3.S1.M4 | Barridos y generados antes de subir | `./gradlew :plataforma:comun-pruebas:testBarrido` → verde | PASS, `evidencia/H1-H3-segunda-entrega.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Formulario neutro de origen y destino en la app | Etapa posterior, fuera de este plan | Que Cumplimiento valide el texto |
| Oyente de operación inusual (CU-44) | Etapa posterior, fuera de este plan | Sigue después de esta entrega |

## Cierre del 2026-12-30 (rama `claude/cien-avisos-20261230`)
H2.S2.M2: `playwright test e2e/visual-operaciones-uif.e2e.ts` → 36 pasan (backend simulado, datos sintéticos). Las hojas quedan
en un artifact privado: https://claude.ai/artifact/XeGyGQdypjvWqkrh6nJxFq (el repo ignora imágenes en `evidencia/`). Visto al mirarlas: en tablet la última columna de la tabla se alcanza con desplazamiento.

## Evidencia
Salidas completas en `evidencia/H1-H3-segunda-entrega.txt`.
- Los nombres de prueba de H0 son los del commit `ac67c38c`. En esta entrega el motor de la base se retira y esos casos se prueban
  contra el nuevo: `EvaluacionDeOperaciones`, `OperacionesSimultaneas`, `EquivalenciaDeMotores` y `OperacionesConfirmadas`.
- Artifact de capturas: se publica con el PR. Miradas en móvil, tablet y escritorio, claro y oscuro, con datos, control
  incompleto, vacío, error y cargando (30 capturas, sin errores de consola). El backend de esas pruebas es simulado.

### Dinero (regla 91.6)
No cambia ningún importe, asiento ni redondeo: cambia lo que se escribe en el registro de cumplimiento al confirmar.
- **Asientos y cuadre:** `CU10AsientoEspejoTest` y `CUConsumoDeAportesTest`, dentro de la regresión.
- **Saldo exacto:** cada caso compara el saldo antes y después con el importe movido.
- **Idempotencia:** `CU10Test` (mismo webhook tres veces) y `CU12Test` (misma clave dos veces). El registro es único por
  transacción y umbral (R-UIF-13).
- **Reversa:** sin cambios; `CU14Test` en la regresión.
- **Redondeo:** el que ya existía, dos decimales por operación al pasar a dólares; no se reparte nada.

### Seguridad (regla 90.6)
1. **Amenaza:** que la respuesta o un error le revele a la persona que su operación generó un registro.
2. **Control:** el registro se escribe sin alterar la respuesta; la tabla sigue reservada por política de fila.
3. **Prueba:** `CU41EnElUmbralPorHttpTest` compara la forma de las dos respuestas y busca palabras que la delaten.
4. **Resultado:** PASS.
5. **Riesgo residual:** la prueba compara campos y texto, no tiempos de respuesta.

### Saltos entre servicios (regla 98.8)
1. `nucleo-financiero` confirma la transacción y, en la misma transacción, deja el aviso en su bandeja de salida.
2. Kafka lleva `nucleo_financiero.transaccion_aplicada` con `transaccionId` y la traza.
3. `cumplimiento` lee la operación y la ventana de la persona por contrato, con su identidad de servicio, y registra.

Contrato probado de los dos lados con el mismo pacto. Repetido: un solo efecto. Libro caído: el aviso no se consume y se
reintenta. Servicio apagado: al encenderlo toma todo lo que esperó. Mientras tanto falta el registro, no la operación.

### Qué control queda de cada lado
| Antes de mover la plata, sin cambios | Después |
|---|---|
| Titularidad, estado de la cuenta, topes, saldo, retenciones, segundo factor, confirmación del proveedor | Registro PCC-01 y ROG, que por diseño no frena (CU-10 5a, CU-12 4a) |

## No cubierto
- El servidor de TEST, y la pantalla contra el servicio real: las pruebas de interfaz usan un backend simulado.
- El libro en las pruebas de `cumplimiento` es un doble declarado de su contrato; el lado productor se prueba en su servicio.
- La reserva se comprobó en eventos, bitácora, sesión de la persona y respuesta; no en tiempos de respuesta.
- La exportación desde el backoffice que menciona la ficha CU-42.

## Desvíos del plan
- Las dos entregas van juntas por decisión de la orquestadora, después de medir el costo de H0.
- ALR-07 escala a la Jefatura de cumplimiento y no a sistemas: las alarmas de esta área son reservadas (orquestadora). Lo exige `AlarmasContratoTest`.
- Unión con `dev` (09133123a), con la regresión repetida: `evidencia/union-dev.txt`. Después, unión sobre #1162 (e49283b03): `evidencia/union-1162.txt`.
- La lista de eventos retirados creció: también salieron los de PEP, límites, perfil, caso y alerta, que nadie escuchaba.

## Riesgos residuales
- La alarma cuenta lo que falta medir desde que rigen los umbrales. Lo anterior se muestra aparte, con la fecha, como dato. Esa
  fecha es provisoria en TEST (la de la siembra); en producción la fija Cumplimiento y sin umbral vigente el servicio no arranca.
- La cotización a dólares todavía se carga a mano; sin ella la operación se completa y queda pendiente.
- Una operación que llega tarde puede sumar un registro a los que ya había. Nunca quita uno.

## Decisiones y ambigüedades
- La ventana siguiente cuenta desde la operación posterior a la que alcanzó el umbral; carga y retiro suman juntos; en la
  acumulación electrónica entran solo las menores. Las tres son provisorias, con su artículo citado, hasta el visto de
  Cumplimiento.
- «Declaración pendiente» usa el motivo del registro (CU-41 5a, art. 52 par. II). A confirmar con Cumplimiento.
- Qué hacer con un mes ya remitido si entra una operación tardía: lo decide Cumplimiento (CU-43).
- El resto, en la tabla de ambigüedades del plan; las lleva la orquestadora a Cumplimiento.

## Qué le falta a CU-43 (fuera de este plan)
- El formato oficial del envío y el canal real.
- Decidir cómo se informan los registros exentos y los que siguen sin declaración. Hoy, al preparar, se ve cuántos son.
