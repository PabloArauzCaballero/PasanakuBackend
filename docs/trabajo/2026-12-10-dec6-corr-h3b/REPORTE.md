> **AVANCE: 6 / 7 — 85,7 %.** (H3.S3.M1, M2, M3, M4, M6, M7 HECHO; M8 es externa —opinión de Cumplimiento— y no se tocó.)

# Reporte — H3.S3 modelo A «Tu garantía vuelve», filas abiertas

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-corr-h3b-20261210` (desde `origin/pablo/tren-20261209` + `dec5-*` + `origin/dev`)
- Peldaño de evidencia: **TESTED** (pruebas dirigidas y regresión del servicio `garantia` contra PostgreSQL 16 real; sin ejercicio de punta a punta con otros servicios, por eso no `VERIFIED`). Cierra contra DOBLES declarados (regla 65).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S3.M1 | Aporte al fondo: % por nivel del registro, asiento D caja custodia / H fondo, solo cuentas del modelo A, saldo por puerto del mayor | `./gradlew :servicios:garantia:test --tests '*AporteAlFondoDelModeloATest'` | 3/3 · `evidencia/h3s3m1-aporte-junit.xml` |
| H3.S3.M2 | Cobertura automática idempotente por obligación, saldo verificado con fondo bloqueado; sin saldo = RECHAZADA `FONDO_SIN_SALDO` | `integrationTest --tests '*CUCoberturaAutomaticaTest'` | 5/5 (incluye 8 hilos reales) · `evidencia/h3s3m2-cobertura-junit.xml` |
| H3.S3.M3 | Subrogación: deuda con el fondo; pago imputado primero a ella; el fondo solo recupera capital | `integrationTest --tests '*CUSubrogacionTest'` | 2/2 · `evidencia/h3s3m3-subrogacion-junit.xml` |
| H3.S3.M4 | Recargo automático a favor del pozo, anulable con contra-asiento | `test --tests '*RecargoPorMoraTest'` + `integrationTest --tests '*CURecargoPorMoraTest'` | 3/3 + 3/3 · `evidencia/h3s3m4-*` |
| H3.S3.M6 | Cierre: aporte − parte del incobrable (cascada + residuo), cuadre contra el mayor, devolución como solicitud de desembolso | `test --tests '*CierreDelCicloTest'` + `integrationTest --tests '*CUCierreDelCicloTest'` | 4/4 + 3/3 · `evidencia/h3s3m6-*` |
| H3.S3.M7 | Solvencia periódica + alerta `garantia.fondo_en_alerta` + trabajo diario | `integrationTest --tests '*CUSolvenciaPeriodicaTest'` | 3/3 · `evidencia/h3s3m7-solvencia-periodica-junit.xml` |

Regresión del servicio: `./gradlew :servicios:garantia:test :servicios:garantia:integrationTest` → 88/88 y 161/161, 0 fallos, BUILD SUCCESSFUL.
Gates a mano: `testBarrido` BUILD SUCCESSFUL (tras renombrar la clave del evento y quitar el literal 100); `scripts/verificar_criterios.py` «Sin divergencias»; `scripts/verificar_matriz_negativa.py` sin subir el tope; `spotlessApply` aplicado; `catalogo_de_datos.py --escribir` sin diff; no se tocó esquema ni generadores.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S3.M8 | BLOQUEADO | Opinión escrita de Cumplimiento (externa). No se tocó. |

## Evidencia
Ver `evidencia/*.xml` (reportes JUnit literales de cada corrida).

## No cubierto
- Adaptadores reales (HTTP) de `SaldoDelFondoEnElMayor` y `CriterioDeResiduo`: contratos ajenos (`nucleo-financiero`, `grupos`/reputación); se cerró contra dobles en tres niveles.
- Consumidor de `entregas` que convierte `garantia.devolucion_calculada` en desembolso (reglas F3.S2), y consumidor del mayor para los asientos propuestos en los eventos.
- Disparo de `CoberturaAutomatica`, `RecargoPorMoraAutomatico` y `CierreDelCicloDelFondo` (necesitan `finDeGracia`/`grupoCerrado` de otros servicios): son llamadas de aplicación listas, sin cron/consumidor.
- Prueba de caída apagando contenedores y traza multi-servicio (98.8.4/5), reembolso cuando el recargo ya se pagó, endpoint HTTP que muestre la deuda a la app.
- Verificación de deriva de esquema: no aplica (no se cambió el esquema).

## Desvíos del plan
- Las pruebas de integración se llaman `CU*Test` porque el corredor `integrationTest` solo recoge ese patrón.
- `CUCoberturaAutomaticaTest` se partió en `BaseDeCobertura` + `CUSubrogacionTest` por el límite de 300 líneas del barrido.

## Riesgos residuales
- Plazos legales de la deuda (`aportaya.garantia.deuda.dias-para-exigir`, `anios-de-prescripcion`) son obligatorios sin valor por defecto: faltan los valores de Cumplimiento (regla 97.5.4). Con el modelo A encendido y sin ellos, el servicio no arranca (intencional).
- Parámetros del modelo A: solo sintéticos de prueba (D32).

## Decisiones y ambigüedades (a confirmar con Pablo)
- S1 nombres lógicos de cuenta (`CAJA_CUSTODIA_POR_LIQUIDAR`, `FONDO_DEL_GRUPO`, `POZO_DEL_GRUPO`, `CUENTA_POR_COBRAR_AL_MOROSO`) — contador/Pablo.
- S2 sin saldo no se cubre parcialmente — Pablo.
- S3 el perjudicado del recargo es el pozo del grupo; se carga a la deuda con el fondo — Pablo/Cumplimiento.
- S4 alerta de solvencia por evento, una por día y fondo — Pablo.
- S5 incobrable en partes iguales con cascada — Pablo.
- Umbral de solvencia en PORCENTAJE y tope de recargo en otra unidad: DECISION_REQUIRED (se rechazan).
