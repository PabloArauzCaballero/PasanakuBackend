# Plan — EJEC-6 (B-04b, S1): caminos con RLS de grupos, organizador, cumplimiento y transparencia con el rol real

- Fecha: 2026-12-01 · Repo: PasanakuBackend · Base: `dev` (da44e755) · Rama: `claude/mvp-ejec6-rls-otros-servicios`
- Predecesor: #555/#556 (`docs/trabajo/2026-11-30-gu-b-stepup-rls`): el step-up consumía la evidencia antes de fijar el
  contexto de sesión → 42501 con `svc_identidad`; las pruebas como superusuario no lo veían.
- Resultado observable: cada camino del ciclo central de los cuatro servicios que lee o escribe una tabla con RLS tiene
  una prueba de integración que lo corre con `SET LOCAL ROLE svc_<servicio>` contra PostgreSQL real, y los caminos que
  fallaban quedan corregidos con el contexto fijado antes de tocar la tabla.
- Kill-test: correr el caso de uso con `SET LOCAL ROLE svc_<servicio>` y obtener 42501 / 0 filas donde el superusuario
  obtiene la fila.

## Alcance
- IN: `servicios/grupos/**`, `servicios/organizador/**`, `servicios/cumplimiento/**`, `servicios/transparencia/**`,
  esta carpeta.
- OUT: `plataforma/**` (si un arreglo lo exige se registra y no se hace), `sql/**` y `docs/entidades/**` (fuente de
  verdad del esquema; un cambio de política se registra como propuesta), otros servicios, `apps/**`.
- Ambigüedades registradas: ver REPORTE.md §Decisiones.

## H1 — Inventario tabla con RLS → camino de código
**CA:** Dado el esquema aplicado, cuando se consulta `pg_policy`, entonces cada tabla con RLS de los cuatro esquemas
tiene listados los caminos de código que la tocan y si ya hay prueba con rol real.
**DoD:** `evidencia/politicas-pg_policy.txt` (salida de la consulta) + `evidencia/inventario.md`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Listar tablas con RLS de los 4 esquemas desde la base real | 31 filas con política | `psql … pg_policy` → `evidencia/politicas-pg_policy.txt` | HECHO |
| H1.M2 | Mapear tabla → clases que la tocan y prueba con rol real existente | inventario escrito | `evidencia/inventario.md` | HECHO |

## H2 — Caminos del ciclo con el rol real (pruebas de integración)
**CA:** Dado el rol `svc_<servicio>` y la sesión real, cuando se ejecuta el caso de uso, entonces persiste lo mismo que
como superusuario y no hay 42501.
**DoD:** `./gradlew :servicios:<s>:integrationTest --tests <clase>` en verde, salida en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | grupos · CU-68 postular con `svc_grupos` | crea `solicitud_ingreso`, sin 42501 | `integrationTest --tests CU68CicloRolRealTest` | HECHO |
| H2.M2 | grupos · CU-68 el organizador decide el ingreso con `svc_grupos` | participante creado | idem | HECHO |
| H2.M3 | grupos · CU-69 firmas + CU-60 sorteo con `svc_grupos` | turnos asignados | `--tests CU69CicloRolRealTest` | HECHO |
| H2.M4 | grupos · detalle del grupo (integrantes) como participante no creador con `svc_grupos` | lista igual que superusuario | `--tests CU69CicloRolRealTest` | HECHO |
| H2.M5 | organizador · CU-90 postular, aprobar, habilitación básica y consulta con `svc_organizador` | filas creadas/leídas | `--tests CU90CicloRolRealTest` | HECHO |
| H2.M6 | transparencia · CU-61 verificación pública, CU-70, CU-75 con `svc_transparencia` | veredicto igual que superusuario | `--tests CUTransparenciaRolRealTest` | HECHO |
| H2.M7 | cumplimiento · caminos del participante con ruta HTTP (CU-03, CU-05) con `svc_cumplimiento` | sin 42501 | `--tests CUCumplimientoRolRealTest` | HECHO (CU-41/52 sin ruta de participante: ver inventario) |

## H3 — Correcciones (se agrega una microtarea por cada camino que falle)
**CA:** Dado un camino que falla con el rol real, cuando se aplica el contexto antes de tocar la tabla, entonces la
prueba pasa y sin el arreglo falla.
**DoD:** prueba en rojo sin arreglo (salida) + en verde con arreglo (salida).
**Estado:** A MEDIAS — H3.M1, M3, M4 HECHO; H3.M2 y H3.M5 BLOQUEADO (DECISION_REQUIRED)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | transparencia · CU-75: el titular no podía emitir su certificado (RLS ocultaba `snapshot_reputacion`) → `SnapshotRepositorio.disponiblesDelTitular` lee con `Datos.comoSistema`, filtrando por titular + test negativo de foto ajena | rojo sin arreglo, verde con arreglo | `--tests CUTransparenciaRolRealTest` | HECHO |
| H3.M2 | transparencia · CU-71: `DELETE componente_score/puntaje_reputacion` sin GRANT para `svc_transparencia` | reproducción SQL + propuesta probada y revertida | `evidencia/grant-delete-faltante.txt` | BLOQUEADO (DECISION_REQUIRED: GRANT en `sql/` vía `scripts/generar_ddl.py`, fuera del alcance de EJEC-6; dueño: Pablo / quien mantiene el generador) |
| H3.M3 | cumplimiento · CU-03: INSERT `declaracion_pep` bajo PARTICIPANTE violaba RLS → la declaración PROPIA se registra con `Datos.comoSistema` + test negativo (A declara por B → rechazo) | rojo sin arreglo, verde con arreglo | `--tests CUCumplimientoRolRealTest` | HECHO |
| H3.M4 | cumplimiento · CU-03: `DELETE beneficiario_final` sin GRANT → no se emite si no hay beneficiarios previos (primera declaración) | rojo (permission denied) → verde | `--tests CUCumplimientoRolRealTest` | HECHO |
| H3.M5 | cumplimiento · CU-03: volver a declarar CON beneficiarios previos sigue necesitando DELETE | reproducción SQL | `evidencia/grant-delete-faltante.txt` | BLOQUEADO (DECISION_REQUIRED, mismo GRANT que H3.M2) |

## H4 — Propuesta: base de pruebas con el rol real por defecto
**CA:** Queda escrita una propuesta concreta, aplicable sin tocar `plataforma/**`, para que las bases de prueba de estos
módulos ejecuten el caso de uso con el rol real.
**DoD:** `evidencia/propuesta-base-rol-real.md`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.M1 | Escribir la propuesta | archivo existe | `ls evidencia/propuesta-base-rol-real.md` | HECHO |

## H5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.M1 | Regresión `spotlessCheck` + `test` + `integrationTest` de los 4 módulos | verde | `evidencia/regresion.txt` | HECHO |
| H5.M2 | REPORTE.md + push + mensaje a la orquestadora | push hecho | `git push` | HECHO |

### Simulación de los tres niveles (regla 65) para los BLOQUEADO H3.M2 / H3.M5
El contrato que falta es un privilegio de base (`GRANT DELETE`). Se simuló contra PostgreSQL real aplicándolo dentro de
una transacción revertida (`evidencia/grant-delete-faltante.txt`): **correcto** (con el GRANT, `svc_transparencia` y
`svc_cumplimiento` borran: `DELETE 0`); **límite** (primera declaración sin filas previas: cubierta en código, sin
DELETE); **inválido** (sin el GRANT: `permission denied`, reproducido; con el GRANT y sesión PARTICIPANTE la política de
fila sigue mandando). Lo que queda abierto es la decisión de cambiar el esquema, no la ejecución.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El arreglo exige cambiar una política (`sql/`) o `plataforma` | Fuera de alcance | Se registra como propuesta con la reproducción SQL; no se aplica |
| Una lectura bajo RLS no falla: devuelve menos filas | Defecto silencioso | Las pruebas comparan conteos, no solo ausencia de excepción |
| Testcontainers lento en esta máquina | Tiempo | Un solo `integrationTest` a la vez (regla 70) |
