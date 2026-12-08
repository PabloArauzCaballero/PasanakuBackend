> **AVANCE: 10 / 70 — 14,3 %.** (`plan_status.py`, 2026-12-08, sesión impl2 de hitos impares.) 10 HECHO, 2 DESCARTADO, 9 A MEDIAS, 5 BLOQUEADO (`DECISION_REQUIRED`), 44 TODO.

# Reporte — Plan maestro de correcciones de raíz (cierre/conciliación 2026-12-08)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cierre-plan-correcciones-20261208` (desde `origin/dev` efe586a58)
- Peldaño de evidencia por área: documentación y gates de flujos/ADR = `VERIFIED` por comando; invariantes de base (H1.S1.M1–M3) = `VERIFIED` contra PostgreSQL 16 local (esquema + semillas de `dev`); API de aportes y TOTP/estado de cuenta = `TESTED` sin Docker (unit/webTest); cambio de código H1.S4.M2 = `WRITTEN` (compila, prueba no ejecutable aquí).
- Entorno: sin demonio Docker ni Flutter. Toda prueba `integrationTest` (Testcontainers) y todo `flutter test` queda **NO COMPROBADO** en esta sesión.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | `blocker_gate` sano | `python3 .claude/hooks/blocker_gate.py --self-test` | 11 PASS / 0 FAIL · [h0s1m1](evidencia/h0s1m1-blocker-gate.txt) |
| H0.S1.M3 | ADR-055 y banners en ADR-049/054 | `ls` + `grep Reemplazad` + `validar_flujos.py` | PASS · [h0s1m3m4-adr](evidencia/h0s1m3m4-adr.txt) |
| H0.S1.M4 | ADR-056 y ADR-051 reemplazado | ídem | PASS · ídem |
| H0.S1.M5 | Catálogo de flujos sin pasos de respaldo | `grep` + `validar_flujos.py` | 0 coincidencias, «Sin fallas» · [h0s1m5](evidencia/h0s1m5-flujos.txt) |
| H0.S1.M6 | Línea base de verificadores | `scripts/verificar_*.py` | 9/10 rc=0 · [h0s1m6](evidencia/h0s1m6-verificadores-hoy.txt) + F0 |
| H1.S1.M1 | Asiento descuadrado o tardío rechazado en base | `psql -f repro_*.sql` | R-AUD-14 / R-AUD-05 / CHECK · [h1s1-integridad-base](evidencia/h1s1-integridad-base.txt) |
| H1.S1.M2 | UPDATE/DELETE denegados en tablas append-only | `psql -f verificar_append_only.sql` | 113 tablas, 0 permitidas · ídem |
| H1.S1.M3 | Importe negativo rechazado en base y API | `psql` + `gradlew :servicios:aportes:webTest --tests *PagosControllerWebTest*` | CHECK + 400/422 · [h1s1m3](evidencia/h1s1m3-aportes-webtest.txt) |

## A medias
### H0.S1.M2 — Stack Docker local
- Qué anda: procedimiento escrito por F0. Qué no anda: sin ejecutar (sin Docker aquí). Qué falta: `docker compose ps` + health de cada servicio en la máquina de Pablo. Dónde quedó: sin cambios de código.
### H1.S1.M4 — Idempotencia en tablas de dinero
- Qué anda: 54 columnas con UNIQUE, violación 23505 capturada en 10 tablas. Qué no anda: sin demostrar el 200 con mismo `id` por HTTP. Qué falta: `integrationTest` de doble envío por operación (Docker); semillas para `fondeo_entrega` y `pago_a_proveedor`. Dónde quedó: `dev`, sin cambios.
### H1.S2.M1 — Cuatro ojos reales
- Qué anda: `CuatroOjos` (6 pruebas). Qué no anda: campos `aprobadoPor`/`revisadoPor` siguen en otros lotes (cumplimiento, PEP, tarifas). Qué falta: retirarlos y probar 422 por campo no declarado en cada uno. Dónde quedó: `dev`.
### H1.S3.M1 y H1.S3.M2 — Estado de cuenta en login y TOTP
- Qué anda: `PuedeAutenticarse` 20, `VerificadorTotp` 14, `SemillaTotp` 3 verdes. Qué no anda: sin ejecutar `CU04CuentaNoHabilitadaTest` ni `CU04TotpTest` (Docker). Qué falta: correrlos con Docker. Dónde quedó: `dev`.
### H1.S4.M1 — `CampoMonto` regional
- Qué anda: referencia TS y vectores. Qué no anda: Dart sin correr (sin Flutter). Qué falta: `flutter test` y golden. Dónde quedó: `dev`.
### H1.S4.M2 — Destino por identificador único
- Qué anda: `ConsultasRepositorio.usuarioDelAlias` ya no usa `LIMIT 1`; alias de dos personas no resuelve (SQL contra base local: 1/2/0 filas). Qué no anda: `AliasDeTransferenciaRepositorioTest` compila pero no corrió (Docker). Qué falta: correrlo con Docker. Dónde quedó: rama `claude/cierre-plan-correcciones-20261208`, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S3.M8, H3.S8.M6, H5.S1.M2, M4, M5 | BLOQUEADO (`DECISION_REQUIRED`) | Decisión de Pablo/Cumplimiento (ver `DECISIONES.md`) |
| H5.S1.M1, H5.S1.M3 | DESCARTADO | «superada; confirmar con Pablo» (marketplace-socios y corr-c-h5-compra) |
| 48 filas H1.S2.M2–M3, H1.S3 sin tocar, H2.*, H3.*, resto | TODO | Código: ver triage abajo |

**Triage contra `dev` (grep de código, 2026-12-08):** siguen presentes `respaldo` (33 archivos), `cubiertoEmpresa` (13), `aval_participante` (8), `comprobante_manual` (7), `EFECTIVO_AL_ORGANIZADOR` (5), `FONDO_GARANTIA` (40), `CU90` (19), `movimiento_reserva` (11), `subasta` (18); no existen `ProveedorDeDesembolso`, `VerificadorDeIdentidad`, niveles de puntualidad, rachas ni «Grupo perfecto». Es decir, H2.* y buena parte de H3.* son trabajo de implementación grande y no una conciliación de documentos.

## Evidencia
Carpeta [`evidencia/`](evidencia/). Salidas clave: `h1s1-integridad-base.txt` (psql), `h1s2m1-cuatro-ojos.txt` y `h1s3-identidad-tests.txt` (Gradle), `h1s1m3-aportes-webtest.txt`, `h0s1m5-flujos.txt`. Entorno: PostgreSQL 16 local con base en UTF8 (con SQL_ASCII las semillas fallan por longitud de `varchar`; no es defecto de `dev`).

## No cubierto
- Todas las `integrationTest` (Docker) y `flutter test`.
- Deriva contra entidades del ORM (97.2): no se tocó esquema.
- Casos 16–21 de `verificar_importes.sql` dan 42501: el guion viejo hace UPDATE sobre `pago` con `svc_aportes` y hoy la tabla es append-only; se comprobó el CHECK por catálogo. El guion quedó desactualizado (anotado, no arreglado).
- Compra/KYB/marketplace (H5): no se verificó código, solo se declaró superada.

## Desvíos del plan
- H1.S1.M3: el negativo responde 400 de contrato, no 422; 0.00 sí 422.
- H1.S4.M2 se implementó (código) en vez de solo triage; es el único cambio de código.

## Riesgos residuales
- El 11,4 % subestima trabajo ya hecho en planes de tanda (TESTED con Docker en CI) que aquí no se pudo re-ejecutar.

## Decisiones y ambigüedades
- «Superada» en H5.S1.M1 y M3: supuesto mío; confirmar con Pablo.
- Un alias duplicado se trata como «sin destino» (no como error distinto): confirmar con Pablo si debe haber un mensaje propio.


## Sesión de implementación, hitos impares (2026-12-08) — rama `claude/impl-correcciones-a-20261208`
- Entorno: sin demonio Docker ni Flutter. Sí hay PostgreSQL 16 local (esquema + semillas aplicados, UTF8) y Gradle; webTest corre con `BD_URL_ADMIN`.
- Resultado honesto: **no se cerró ninguna microtarea nueva**. H1 ya estaba hecho lo local; H3 (flujo nuevo) y H5 son implementación grande o decisión de negocio.
- H1.S2.M2 pasó de TODO a A MEDIAS: `CU23CoberturaManualRetiradaWebTest` y `GarantiaControllerWebTest` en verde (`BUILD SUCCESSFUL`, `evidencia/h1s2m2-garantia-webtest.txt`) prueban que cobertura manual y devolución con `grupoCerrado`/`deudasVivas` ya responden 410. Quedan datos del cliente en `EntradaDeclaracion`, `EntradaDisolucion` (garantia) y `EntradaLiquidacion.deducciones` (entregas).
- H1.S2.M1: se precisó que lo único que queda en petición es `aprobadoPor` de tarifas, deprecado hasta 2027-02-28 (compatibilidad).
- H1.S2.M3: el verificador estático no es la matriz negativa; sigue TODO.
- No cubierto: ninguna `integrationTest` (Docker), `flutter test`, ni el resto de H3/H5.
- Siguiente paso real: puerto de lectura del mayor/aportes para garantia y entregas con doble en tres niveles (regla 65), y versión nueva de los contratos.

## Sesión de implementación, hitos pares (2026-12-08, rama `claude/impl-correcciones-b-20261208`)

- **H2.S1.M2 → HECHO** (peldaño `TESTED`-equivalente de lectura de configuración, sin código nuevo): `scripts/listar_topicos.py` no lista `respaldo` ni `cobertura_empresarial` (`evidencia/F2/M2-topicos.txt`). No cubierto: arranque real del consumidor (sin Docker/Kafka acá).
- **H2.S1.M1 → A MEDIAS** con las cuatro respuestas en el `PLAN.md`: el respaldo ya responde 410 y no tiene consumidor; falta retirar `cubiertoEmpresa` (contrato `entregas`, columna, backoffice, simulado, postman), que es un cambio de contrato incompatible y exige versión mayor y coordinación (regla 96.4).
- **H2.S1.M3–M9 → siguen TODO.** Motivo concreto: son cambios de esquema (fuente `scripts/modelo.py` / `docs/entidades`, 12 archivos de `sql/62_volumen`), contrato y UI en 5+ servicios cuyas pruebas de integración usan Testcontainers (esta sesión no tiene Docker). M3 además exige consultar asientos 9.x en TEST antes de migrar (regla 91/97.3). Hacerlos sin poder correr esas pruebas sería declarar sin evidencia (regla 30).
- **H0.S1.M2 sigue A MEDIAS:** requiere `docker compose` (sin demonio).
- Hallazgo fuera de alcance: `gradlew.bat` aparece modificado en el árbol de trabajo por finales de línea; quedó guardado en `git stash` (no se tocó).
- No se simuló nada (regla 65): las pendientes no dependen de un servicio inexistente sino de Docker/TEST.


## Sesión impl2 (hitos impares, 2026-12-08)
- Peldaño `WRITTEN` + arnés ad hoc (`RUNS`): H3.S3.M5 — `ResiduoDeRedondeo` y su test JUnit; arnés javac/java PASS en tres niveles (`evidencia/h3s3m5-residuo.txt`).
- No cubierto: el test JUnit no corrió con Gradle (necesita Postgres en 5433 para `generateJooq`; sin Docker aquí); falta la corrida en TEST/Mac de Pablo.
- Sin avanzar en esta sesión: el resto de microtareas impares (H3.S1–S8, H1 A MEDIAS) por alcance enorme y falta de base/Docker; siguen como estaban en `PLAN.md`.