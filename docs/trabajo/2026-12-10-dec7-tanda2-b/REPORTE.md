# Reporte — dec7 tanda2-b

> **AVANCE: 5 / 6 — 83,3 %.** (microtareas de este plan; la sexta queda BLOQUEADA por decisión.) Sobre los planes de origen: L4L6 sigue 28/30 (H1.S3.M9 y H1.S4.M4 A MEDIAS: avanzan 5 de sus fichas, no se cierran), impl4 12/13 (H3.S1.M2 A MEDIAS), dec4-recarga 6/10 y cierre-tanda2 1/5 sin cambio.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-tanda2-b-20261210` (desde `origin/pablo/tren2-20261210`, + dec6-tanda2-b + dev)
- Peldaño de evidencia alcanzado: **TESTED por ficha, contra Postgres 16 real y con kill-test**; no se declara `VERIFIED` (no se ejercitó el camino HTTP de punta a punta) ni `REGRESSION_VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El login de un usuario inexistente (o sin credencial) paga el mismo Argon2; mismo mensaje AP-CU04-01. Medición: existente 108,1 ms · inexistente 97,5 ms (margen declarado 50 %) | `./gradlew :servicios:identidad:integrationTest --tests '*CU04SinEnumeracionTest'` | PASS · evidencia/F1L4M13-login-sin-enumeracion.txt · kill-test: 3 FAILED |
| H1.S1.M2 | 12 hilos con clave errónea y tope 5 → 1 bloqueo, 4 CREDENCIAL_INVALIDA, 1 DEMASIADOS_INTENTOS, 7 CUENTA_BLOQUEADA (advisory lock por usuario); la comprobación del último administrador espera al candado | `... --tests '*CU04ConcurrenciaTest' --tests '*CU08ContinuidadConcurrenteTest' --tests '*CU08GobiernoTest'` | PASS · evidencia/F1L4M14-*.txt · kill-test: 0 bloqueos / FAILED |
| H1.S1.M3 | Una foto no reemplaza la evidencia de un expediente APROBADA/RECHAZADA/VENCIDA (precondición en el UPDATE) | `... :servicios:kyc:integrationTest --tests '*CUEvidenciaInmutableTest' --tests '*CU02*' --tests '*CUDocumentosDelAltaTest'` | PASS · evidencia/F1L4M20-evidencia-inmutable.txt · kill-test FAILED |
| H1.S1.M4 | `fn_bil_exigir_encaje` solo frena el alta y el paso a AUTORIZADA, y solo por la moneda de la orden (fuente `docs/Restricciones.md`, regenerado con `scripts/extraer_sql.py`) | `... :servicios:nucleo-financiero:integrationTest --tests '*CU11EncajePorMonedaYTransicionTest' --tests '*CU11RechazosTest' --tests '*CU11Test'` | PASS · evidencia/F1L4M22-encaje.txt · kill-test: 2 de 3 FAILED |
| H1.S1.M5 | Gates | `./gradlew testBarrido` → BUILD SUCCESSFUL in 1m 20s · `verificar_criterios.py` → «Sin divergencias entre la boveda y el codigo» · `verificar_matriz_negativa.py` TOTAL con=218 huecos=67 (= tope) · `spotlessApply` sin diff · generadores (ddl, semillas, catálogo de operaciones, postman, gateway, compose, k8s, catálogo de datos, matriz) sin diff tras regenerar | PASS |

## A medias
### H1.S3.M9 (L4L6) — resto del anexo L4
- Qué anda: M13 (solo login), M14 (tope y último administrador), M20, M22, con prueba y kill-test.
- Qué no anda: M13 alta/verificación de correo siguen con respuesta distinta; M20 no hace las fotos append-only ni abre verificación nueva en la recaptura, y responde 422 (no 409 del anexo); M04, M08–M11, M15–M17, M19, M21, M23, M24 sin tocar.
- Qué falta exactamente: una microtarea por ficha restante con su prueba; M15/M16/M17/M19 piden pacto entre servicios; M23 pide la evidencia 91.6 (asientos, idempotencia, cuadre, reversa, redondeo).
- Dónde quedó: rama arriba, compila, gates verdes.

### H3.S1.M2 (impl4) — merge, gates y PR
- Qué anda: merge con `origin/dev`, gates y PR único. Qué no: el CA pedía «sin conflictos»; hubo conflictos solo en archivos generados (se regeneraron). Falta: nada más que la revisión del PR.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| dec4 H2.S1.M1 | BLOQUEADO — DECISION_REQUIRED | Pablo/Contabilidad: ver Decisiones. Implica tres productores con pacto (98.1) |
| dec4 H3.S1.M1 | BLOQUEADO — 97.5.4 | saldo máximo de la recarga: parámetro financiero sin fuente |
| dec4 H3.S1.M2 | BLOQUEADO — entorno | Flutter + emulador (no disponibles aquí) |
| dec4 H3.S1.M3 | A MEDIAS | iPhone/TestFlight, Pablo en persona |
| L4L6 H1.S4.M4, cierre-tanda2 H1.S1.M2–M5 | A MEDIAS | L6 M05–M11 pide Java + Playwright; las filas de cierre son recuentos de otros planes |

## Evidencia
Ver `evidencia/` de esta carpeta: F1L4M13-login-sin-enumeracion.txt, F1L4M14-tope-sin-carrera.txt, F1L4M14-ultimo-administrador.txt, F1L4M20-evidencia-inmutable.txt, F1L4M22-encaje.txt. Entorno: Postgres 16 en Docker (`mirror.gcr.io/library/postgres:16`, puerto 5433, `sql/aplicar.sql` aplicado), `APORTAYA_TEST_DB_URL` apuntando a él.

## No cubierto
- Ningún camino HTTP de punta a punta ni E2E; solo integración contra la base real.
- Prueba de tiempo del login: 6 repeticiones en una máquina compartida (indicativa; la prueba determinista es el conteo de verificaciones).
- Escenario «dos últimos administradores revocados en paralelo»: se probó la serialización, no la cuenta global (la base de pruebas es compartida).
- Matriz de autorización negativa: no aplica, no se tocaron endpoints.
- Goldens Flutter, Playwright: no corridos (sin cambios de UI).

## Desvíos del plan
- PLAN.md escrito después del código (el candado `plan_gate` no corría en el entorno remoto). Verificado después: testBarrido y criterios en verde.
- `sql/40_reglas/restricciones.sql` es generado: la primera edición se perdió al regenerar; se rehízo en `docs/Restricciones.md` (fuente).
- Merge con dev y con dec6-tanda2-b: conflictos solo en generados (matrices, metadata, `modelo.py` conservó ambos CK estrechados).

## Riesgos residuales
- El advisory lock por usuario serializa ingresos del mismo usuario hasta el fin de la transacción: correcto, pero un Argon2 lento sostiene el candado ~100 ms.
- M22 cambia cuándo se frena un retiro (ya no al pasar a PAGADA/REVERSADA): supuesto A3, ver abajo.

## Decisiones y ambigüedades
- **A1 (a confirmar con Pablo):** M20 responde 422 AP-CU01-08 (mismo código de «expediente ya resuelto») en vez de 409.
- **A2 (a confirmar con Pablo/Cumplimiento):** M13 se cierra solo en la parte del login; la respuesta uniforme en el alta puede cambiar el contrato de la app.
- **A3 (a confirmar con Pablo/Riesgos):** el encaje frena el alta y la autorización por moneda, no el cierre de órdenes ya en curso (el anexo y la regla 91 lo respaldan: no dejar dinero retenido).
- **dec4 H2.S1.M1 — propuesta, no implementada:** (1) «recibido» = entrega neta (D23: deducciones solo deuda propia cubierta por el fondo); (2) «aportado» = aportes cobrados confirmados, sin recargos ni cobertura del fondo (D24: va al mayor aparte); (3) «masa» = suma desde el mayor (regla 91.1.5), no el saldo de la billetera; (4) prelación del CU-67 si Contabilidad la confirma, si no el cálculo simple aportado − recibido. Confirmar con Pablo/Contabilidad antes de escribir los tres productores (97.5.4).

## Merge con el tren 3 (#881, `pablo/tren3-20261210`)

Peldaño: TESTED en nucleo-financiero (integración contra PostgreSQL real); sin E2E ni prueba visual.

- **F2.L4.M01 vigente**: D5 (`docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md`) fija step-up en TODOS los retiros y no hay decisión posterior que reponga la aprobación humana. Se retira la aprobación (bandeja, `aprobarRetiro`, `EN_REVISION`, `requiere_doble_aprobacion`, `StepUpDeAprobacion`, y las pruebas y el rastro D9 de la bandeja que dependían de ello).
- **Conservado del tren 3**: el puerto `MonitoreoDeRetiros` y `orden_retiro.motivo_retencion`. Una alerta ya NO frena el retiro (no hay quien lo libere): la orden nace AUTORIZADA con el motivo registrado, visible en `consultarRetiro` (AUDITORIA_LEER). Si el monitoreo cae, el retiro falla cerrado (nada escrito, saldo intacto). El step-up de quien retira se mantiene.
- `MonitoreoDeRetirosPorMonto`: el umbral pasa a `aportaya.retiro.monitoreo.monto-alto-desde`; sin esa clave nunca alerta (no se inventa un monto, regla 97.5.4).
- **Supuestos a confirmar con Pablo**: (1) que la alerta de monitoreo no bloquee; (2) que el umbral de `MONTO_ALTO` lo fije Cumplimiento. 
- `barrido-3x2.e2e.ts` (del tren 3): se quitó `/operacion/retiros` y `RETIRO_APROBAR`. No se ejecutó.
- PLAN dec5-atlas H1.S1.M4: se conservan los dos dobles del analizador de cuadros.
- Generados regenerados, no editados: `generar_ddl.py` + `inyectar_metadata.py` (382 tablas, 4123 columnas), `generar_catalogo_operaciones.py`, `catalogo_de_datos.py --escribir` (438 tablas), `generar_postman.py`, `verificar_matriz_negativa.py --escribir`.

### Evidencia
```text
psql -f sql/aplicar.sql (base 5433) corrida 1 rc=0, corrida 2 rc=0; requiere_doble_aprobacion=0 columnas, motivo_retencion=1
./gradlew spotlessApply -> BUILD SUCCESSFUL
:servicios:nucleo-financiero:test            32 clases, 151 tests, 0 fallos
:servicios:nucleo-financiero:webTest         28 clases, 156 tests, 0 fallos
:servicios:nucleo-financiero:integrationTest 135 clases, 690 tests, 0 fallos (BUILD SUCCESSFUL in 3m 18s)
./gradlew testBarrido -> BUILD SUCCESSFUL
verificar_boveda: TODO OK · verificar_criterios: sin divergencias · verificar_seguridad: TODO OK (0 bloquean) · verificar_matriz_negativa: rc=0
```
### No cubierto
Otros servicios (solo se regeneraron sus catálogos/postman), E2E del backoffice, CI remoto.

### Corrección tras el CI (semillas)
El job «Esquema, semillas y prueba de humo» falló: la semilla de roles de dev traía la asignación FINANCE_MANAGER→RETIRO_APROBAR, permiso que esta rama retira (`permiso_id` nulo en `rol_permiso`). Se quitó de la fuente `infra/seeders/minimos/10-roles-y-permisos.json` y se regeneró el SQL. `sembrar.sql` aplicado dos veces sobre la base 5433: rc=0 y rc=0.
