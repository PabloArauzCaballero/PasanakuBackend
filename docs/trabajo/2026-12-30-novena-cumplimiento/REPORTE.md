> **AVANCE: 12 / 15 — 80 %.**

# Reporte — Novena tanda, lote cumplimiento

- Fecha: 2026-12-30 · [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-cumplimiento-20261230`
- Peldaño: `TESTED`. Primera corrida de CI (`ac61a82c6`): en verde salvo dos fallos (un dato de prueba y un archivo de 300 líneas), corregidos.

## Completado
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H3.M1 a M4, H9.M1 | La configuración reservada llega del entorno, se valida al arrancar; sin ella no se coteja (503) y con el control encendido no arranca. Toda coincidencia la sigue revisando una persona y el control sigue apagado | `*cribados*` (`test` e `integrationTest`) | PASS salvo la prueba que necesita Kafka |
| H3.M5, H3.M6 | Sin detalle en los textos tocados; variables en el compose y en `despliegue/TEST.md`, sin valores | `test_generar_compose.py` 26/26 | PASS |
| H1.M1, H1.M2 | Cantidad de pedidos vencidos sin respuesta, solo con `REQUERIMIENTO_AUTORIDAD_VER` | `PedidosVencidosControllerWebTest`, `CU45ColaTest`, `pedidos-vencidos.spec.ts` | PASS |
| H4.M1 | `/cumplimiento/participantes/sin-aviso` con sus cuatro estados; ALR-58 lleva ahí | `medidas-sin-aviso.spec.ts`; portal 2869/2869, `typecheck` y `lint` | PASS |
| H2.M1 | Ya lo exigía el servidor (`DERECHOS_DATOS_ATENDER`, solo cargos de Cumplimiento); se agregó la prueba negativa por cargo | `CargaDePedidosAjenosWebTest` | 14/14 |
| H5.M1 | La bitácora reservada la leen los tres cargos de Cumplimiento | `CU58BitacoraReservadaTest`, `BitacoraControllerWebTest` | PASS |

## A medias
### H6.M1 — Cotización para el umbral de la UIF
- Qué anda: usa la cotización del Banco Central o la manual; sin ninguna dentro de la vigencia la operación queda pendiente; un
  formulario ya pedido no se borra si la cotización cambia (`*Cotizacion*`, `*PrimeraCorrida*`).
- Qué no anda: si falta la del día, usa la última de hasta 5 días antes. La decisión pide no calcular con otra.
- Qué falta exactamente: poner la vigencia en 0 en `cumplimiento` (`application.yml`, `vigencia-dias`), en `tarifas`
  (`antiguedad-maxima-dias`), en `scripts/generar_compose.py` y en `despliegue/ensayos/formularios_primera_corrida.sql`, y ajustar
  `PrimeraCorridaRepositorioTest`. La variable es compartida con `tarifas`, fuera de este lote.
- Dónde quedó: sin cambios; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.M1 · liberar una sola devolución de un negocio frenado | TODO, no se empezó | Cambio en tres servicios: en `cumplimiento`, pedido y aprobación por dos personas distintas, idempotente, con aviso por outbox de una autorización de un solo uso (negocio, devolución, importe); en `nucleo-financiero`, `FrenoDelNegocio.exigirLibre` la consume con la billetera bloqueada; el negocio sigue frenado. Nace apagado |
| H8.M1 · declaración de no tener relación | BLOQUEADO | El código es de `publicidad`. Cambio: tabla de solo agregar `publicidad.declaracion_sin_vinculo` (persona, negocio, firmada_en, representantes_huella); `VinculosConElNegocio.vinculado` exige documento o una declaración de menos de un año cuya huella de representantes sea la actual; sin ninguna, no firma |

## Evidencia
Salidas de Gradle y del portal en la máquina de la sesión; no se versionan.

## No cubierto
- `CribadoDePuntaAPuntaRepositorioTest` necesita Kafka: lo corre la CI.
- Capturas y revisión visual del indicador y de la lista nueva: no se hicieron.
- Nada se probó contra el servidor ni contra `identidad` real: la lista se probó contra un doble de su contrato.

## Desvíos del plan
- Los datos de prueba se parecían a la configuración reservada hasta el último cambio de la rama; ahora son inventados.
- Se sacó `ComparadorDePersonas` a su archivo por el límite de 300 líneas.
- Se neutralizaron frases en reportes y evidencias anteriores.

## Riesgos residuales
- **Antes de desplegar:** sin las cinco variables, el cribado de contrapartes responde 503.
- El historial de git no se reescribió: lo ya publicado sigue ahí.
- La vigencia del descarte viaja a la base como parámetro de la transacción: quien tenga el rol del servicio puede fijarlo.
- `BandejaDeCribadosRepositorioTest` falló una vez junto con las demás (una persona repetida en la bandeja) y pasó sola y en las
  corridas siguientes: depende de datos que dejan otras pruebas en la misma base.

## Decisiones y ambigüedades
| Pregunta | Recomendación | A quién |
|---|---|---|
| ¿Cotización del día sin excepción, también fines de semana y feriados? Con 0 esas operaciones esperan una carga manual | Confirmar antes de cambiar `tarifas` y `cumplimiento` | Dueño y Cumplimiento |
| ¿El analista y el supervisor de Cumplimiento ven también el indicador de vencidos? | Dejarlo en quienes ya ven los requerimientos | Dueño |
| Las decisiones de este lote sobre bitácora, cotización, devolución y declaración son provisorias | Confirmarlas antes de usar plata real | Cumplimiento |
