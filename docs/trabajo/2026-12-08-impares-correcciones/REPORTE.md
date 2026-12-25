> **AVANCE: 3 / 3 — 100,0 % del plan de esta sesión. Plan maestro (`2026-11-21-plan-correcciones`): 13 / 70 — 18,6 %** (antes 10 / 70). Los hitos impares del maestro siguen con 44 filas TODO y 6 A MEDIAS: esta sesión cerró lo que solo esperaba Docker y las decisiones; no abordó las construcciones de F3.

# Reporte — Correcciones, hitos impares (impl4)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl4-correcciones-impares-20261208`
- Peldaño de evidencia alcanzado: `TESTED` en identidad y garantía (pruebas de integración y unitarias dirigidas con base real, salida pegada). No se llegó a `VERIFIED` ni se corrió regresión del módulo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | H5.S1.M2, M4 y M5 pasan a DESCARTADO citando D15 | `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-plan-correcciones/PLAN.md` | PASS, `evidencia/h1s1m1-plan-status.txt` |
| H1.S1.M2 (maestro H1.S3.M1 y H1.S3.M2) | Suspendido no entra ni renueva; TOTP real, `000000` rechazado | `./gradlew :servicios:identidad:integrationTest --tests '*CU04*'` | PASS, 14 suites, `CU04CuentaNoHabilitadaTest` 9/9, `CU04TotpTest` 6/6, `evidencia/h1s1m2-suites.txt` |
| H1.S1.M3 (maestro H3.S3.M5) | El residuo de redondeo suma el total, de a un centavo | `./gradlew :servicios:garantia:test --tests '*ResiduoDeRedondeoTest'` | PASS 5/5, `evidencia/h1s1m3-residuo-junit.txt` |

## A medias
### Plan maestro H1.S1.M4 — idempotencia por operación
- Qué anda: 54 columnas `clave_idempotencia` con UNIQUE; doble envío con base real en `aportes` (webhook 9/9, `CU19` 6/6, `CU99` 4/4, `CU21` 11/11, reversa 6/6), `evidencia/h1s1m4-aportes-idempotencia.txt`.
- Qué no anda: no se ejercitó el doble envío de `entregas`, `garantia`, `nucleo-financiero` ni retiros.
- Qué falta exactamente: una prueba de doble envío (200 + mismo id) por cada operación de dinero de esos servicios; filas semilla para `fondeo_entrega` y `pago_a_proveedor`.
- Dónde quedó: esta rama, solo documentos; compila.

### Plan maestro H1.S2.M1, H1.S2.M2, H1.S4.M1 — sin cambios
Siguen A MEDIAS tal como estaban (retiro de `aprobadoPor` de tarifas con fecha 2027-02-28; campos de cliente de declaración y liquidación; `CampoMonto` sin Flutter en este contenedor). No se tocaron.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M3 | TODO | Escribir la matriz negativa por endpoint |
| H3.S1.M1–M6, H3.S2.M1–M4, H3.S3.M1–M4, M6, M7, H3.S4.M1–M6, H3.S5.M1–M3, H3.S6.M1–M2, H3.S7.M1–M4, H3.S8.M1–M5 | TODO | Construcción del flujo nuevo; no se empezó. Cada una se cierra contra su doble en tres niveles (regla 65) |
| H3.S3.M8, H3.S8.M6 | BLOQUEADO DECISION_REQUIRED | Opinión de Cumplimiento y valores de parámetros: siguen sin decidir según `DECISIONES.md` |
| H5.S1.M2, M4, M5 | DESCARTADO | D15, después del piloto |

## Evidencia
Índice en `evidencia/` (copias también en `../2026-11-21-plan-correcciones/evidencia/`): `h1s1m1-plan-status.txt`, `h1s1m2-identidad-integration.txt` (salida 0), `h1s1m2-suites.txt`, `h1s1m3-residuo-junit.txt` (salida 0), `h1s1m4-aportes-idempotencia.txt` (salida 0).
Entorno: `dockerd` levantado con `sudo`, imagen `postgres:16`, Postgres local 5433 con `sql/aplicar.sql`.

## No cubierto
- Regresión completa de `identidad`, `garantia` y `aportes`; solo las pruebas dirigidas.
- Verificación de deriva (regla 97.2): no se cambió esquema ni seeds.
- Sin cambios de código de producto: no aplican los cinco puntos de 91.6.

## Desvíos del plan
Ninguno. Se trabajó en un worktree porque el árbol principal tenía un cambio local ajeno en `gradlew.bat` que no se tocó.

## Riesgos residuales
Las filas cerradas verifican comportamiento ya existente; si cambió el código después de las corridas, hay que repetirlas.

## Decisiones y ambigüedades
Ninguna nueva. Se aplicó D15 tal como la decidió Pablo.
