> **AVANCE: 5 / 8 — 62,5 %.** (microtareas de este trabajo en HECHO; `A MEDIAS` y `TODO` cuentan como no hechas. En el plan general `2026-11-21-plan-correcciones`: 3665/4025.)

# Reporte — dec6 · plan-correcciones H3.S4 y H3.S5

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-corr-h3c-20261210` (desde `origin/dev`, con merge de `dec5-correcciones-impares` y `dec5-correcciones-pares`)
- Peldaño de evidencia alcanzado: `TESTED` en `grupos` (regresión completa del servicio en verde, Postgres real) y `kyc` (pruebas nuevas + `test` y `webTest` completos). No se llegó a `VERIFIED` ni `REGRESSION_VERIFIED`: no se ejercitó nada contra servicios reales levantados juntos (regla 98.8), ni la app.

## Completado
| ID (plan general) | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S4.M6 | Condonación/expulsión/cambios de fecha, monto y reglamento fuera del contrato, modelo, DDL, catálogos y Postman; cesión de turno retirada de `grupos` | `./gradlew :servicios:grupos:test :servicios:grupos:integrationTest :servicios:grupos:webTest` · `grep` en `grupos/src/main` | PASS: 148 / 386 / 198 pruebas, 0 fallos (`evidencia/resultados-pruebas.txt`); `ck_acuerdo_tipo` solo admite los dos tipos y 0 filas con tipos retirados (`evidencia/ck_acuerdo_tipo.txt`) |
| H3.S4.M4 | Retiro voluntario sin persona: quien debe, 422 `AP-CU65-02`; sin nada que liquidar, al instante; quien no cobró, cupo libre ya y devolución al cierre del ciclo por un trabajo programado, una sola vez | `integrationTest --tests *CU65Test` + `test --tests *LiquidacionDeRetirosAlCierreDiariaTest` | PASS: 11 y 3 pruebas; la tercera vuelta no duplica el evento (`retiro_liquidado` = 1) |
| H3.S4.M1 | Sin invitación no se entra: la postulación directa responde 422 `AP-CU68-16` y no toca el caso de uso | `webTest --tests *IngresoSoloPorInvitacionWebTest` | PASS: 2 pruebas (con y sin sesión); `webTest` completo 198/0 |
| H3.S4.M3 | Sorteo con compromiso y revelación, orden por calificación, verificador público | `integrationTest --tests *CU137*` · `yarn test:front` en `packages/dominio-cliente` | PASS: 25 pruebas CU137; 44 del verificador TS. Ya estaba implementado (ADR-059); sin cambio de código |
| H3.S5.M1 | Puerto `VerificadorDeIdentidad` + aprobación automática de lo claro; lo dudoso, PEP, incompleto, vencido o con proveedor caído va a la bandeja; nunca rechaza solo | `integrationTest --tests *CUVerificacionAutomaticaTest` | PASS: 7 pruebas de los tres niveles contra un doble declarado |

## A medias
### H3.S4.M5 — votaciones solo de reemplazo y disolución
- Qué anda: solo `TRASPASO_CUPO` y `DISOLUCION` se pueden proponer (contrato 400 para el resto, `CHECK` estrechado, 5 pruebas de `TipoDeAcuerdoTest`); sin quórum al vencer el plazo expira (`CU63Test`); el reemplazo hereda el turno sin mover el calendario (`CU64HeredaElTurnoTest`).
- Qué no anda: aprobar una disolución no la ejecuta. `grupos.acuerdo_resuelto` no lleva el tipo y nadie lo consume; `garantia` CU-67 liquida pero recibe `masaDisponible` de quien llama, no del mayor.
- Qué falta exactamente: (1) el evento con `tipo`; (2) un consumidor idempotente en `garantia` que dispare CU-67 leyendo la masa del mayor; (3) prueba de duplicado y de caída (regla 98.8).
- Dónde quedó: rama `claude/dec6-corr-h3c-20261210`; compila y pasa su suite.

### H3.S5.M2 y H3.S5.M3 — no empezadas (estado `TODO`, no `A MEDIAS`)
Ver el detalle en el PLAN general (hallazgos y pasos exactos). Resumen: M2 necesita una columna nueva en `orden_retiro` (modelo → DDL → contrato → jOOQ) y un puerto de monitoreo; M3 necesita conectar el monitoreo LFT que ya existe a las operaciones reales y consumidores de eventos. Los umbrales son parámetros regulatorios sin fuente (regla 97.5.4): quedan abiertos hasta que Cumplimiento los firme. El código de M2 no se escribió por falta de tiempo en esta sesión, no por un bloqueo externo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S5.M2 | TODO | Escribirla (el contrato es nombrable, regla 65); sus umbrales, Cumplimiento |
| H3.S5.M3 | TODO | Escribirla; umbrales regulatorios firmados por Cumplimiento |

## Evidencia
- `evidencia/resultados-pruebas.txt` — conteos por servicio y tarea (leídos de los XML de resultados), más el verificador TS.
- `evidencia/ck_acuerdo_tipo.txt` — el `CHECK` aplicado en la base y el conteo de filas con tipos retirados (0).
- `evidencia/verificar_criterios.txt` — «Sin divergencias entre la boveda y el codigo.»
- Gates: `./gradlew spotlessApply testBarrido` BUILD SUCCESSFUL; `scripts/verificar_criterios.py` sin divergencias; `scripts/verificar_matriz_negativa.py` corrió (TOTAL con=185 huecos=98, sin cambios en `grupos`/`kyc` por esta sesión); `catalogo_de_datos.py --escribir`, `generar_ddl.py`, `generar_postman.py`, `generar_catalogo_operaciones.py` y `generar_compose.py` (con y sin `--coolify`) sin diff tras commitear.
- Aplicación del cambio de esquema: `sql/aplicar.sql` aplicado dos veces sobre Postgres 16 limpio (salida 0 ambas); el `CHECK` quedó angosto. Deriva: jOOQ se regeneró contra esa base y compiló sin diferencias.

## No cubierto
- `integrationTest` completo de `kyc` (solo se corrió la clase nueva) y de los demás servicios; sin regresión del monorepo.
- Nada contra servicios levantados juntos, ni correlationId entre servicios, ni caída del dependido (regla 98.8): el canje de invitación, el evento `grupos.retiro_liquidado` y `kyc.verificacion_requiere_cumplimiento` no tienen consumidor real todavía.
- La app móvil: `pantalla_pedir_cupo` usa la ruta ahora cerrada; el estado del KYC sigue consultándose cada 30 s.
- Ningún cambio visual (no se capturó nada).
- Ni la contabilidad ni el reembolso del retiro al cierre: el evento declara monto y moneda, pero el asiento de devolución no se ejercitó (regla 91.6: este reporte NO cumple los cinco puntos de dinero para H3.S4.M4; ese cierre queda para cuando exista el consumidor en `nucleo-financiero`).

## Desvíos del plan
- `H3.S4.M3` no tuvo código: ya estaba hecho; se cerró con evidencia de ejecución.
- `H3.S4.M6` se amplió a borrar 3 pruebas y 2 clases de la cesión en `grupos` (el productor ya no existe). Justificación: probaban un camino que ya no puede ocurrir.
- `H3.S5.M2` y `M3` no se empezaron.
- Hallazgo del arranque: las ejecuciones `test --tests X` de clases de integración/web no corren nada (están en `integrationTest`/`webTest`); se verificó leyendo los XML de resultados antes de afirmar nada.

## Riesgos residuales
- El interruptor `INGRESO_SOLO_POR_INVITACION` queda en true: la app actual no podrá pedir cupo por la pantalla vieja hasta que se actualice.
- Sin un servicio que marque `FINALIZADO` el grupo, la liquidación depende de la regla por periodos; si un periodo queda abierto para siempre, el retiro también.
- `ck_acuerdo_tipo` estrecha un `CHECK`: en TEST/producción hay que correr antes `SELECT count(*) FROM grupos.acuerdo WHERE tipo NOT IN ('ADMISION_REEMPLAZO','DISOLUCION_ANTICIPADA');` (debe dar 0) o `aplicar.sql` aborta. No se tocó TEST.

## Decisiones y ambigüedades
Supuestos tomados con la opción recomendada, **a confirmar con Pablo** (ver PLAN): ingreso solo por invitación vía interruptor; retiro con deuda rechazado (no con plan de pago); cierre del ciclo = grupo terminal o periodos liquidados; el que sale en un reemplazo vota con su peso; sin proveedor de identidad todo va a la bandeja y el automático nunca rechaza. Falta confirmar con Cumplimiento: umbrales de alerta de retiros y de monitoreo UIF.
