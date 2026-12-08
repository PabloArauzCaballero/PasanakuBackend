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
**Estado:** HECHO — H3.M1 a M5 cerradas (H3.M2 por D8, ver su fila)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | transparencia · CU-75: el titular no podía emitir su certificado (RLS ocultaba `snapshot_reputacion`) → `SnapshotRepositorio.disponiblesDelTitular` lee con `Datos.comoSistema`, filtrando por titular + test negativo de foto ajena | rojo sin arreglo, verde con arreglo | `--tests CUTransparenciaRolRealTest` | HECHO |
| H3.M2 | transparencia · CU-71: `DELETE componente_score/puntaje_reputacion` sin GRANT para `svc_transparencia` | reproducción SQL + propuesta probada y revertida | `evidencia/grant-delete-faltante.txt` | HECHO — cierre 2026-12-08 por D8 (Pablo: los GRANT de cada servicio se generan en `scripts/generar_ddl.py`). En `dev` el generador ya trae `BORRABLES`/`NO_BORRABLES` (EJEC-9) y #791 agregó `scripts/test_generar_permisos.py`, que cruza el generador con `sql/00_base/03_permisos.sql` y con `APPEND_ONLY`. Re-corrido hoy: `OK · 1 BORRABLES, 5 NO_BORRABLES, 63 APPEND_ONLY verificadas`, exit 0 (`2026-12-08-impl4-conciliacion/evidencia/d8-test-generar-permisos.txt`) |
| H3.M3 | cumplimiento · CU-03: INSERT `declaracion_pep` bajo PARTICIPANTE violaba RLS → la declaración PROPIA se registra con `Datos.comoSistema` + test negativo (A declara por B → rechazo) | rojo sin arreglo, verde con arreglo | `--tests CUCumplimientoRolRealTest` | HECHO |
| H3.M4 | cumplimiento · CU-03: `DELETE beneficiario_final` sin GRANT → no se emite si no hay beneficiarios previos (primera declaración) | rojo (permission denied) → verde | `--tests CUCumplimientoRolRealTest` | HECHO |
| H3.M5 | cumplimiento · CU-03: volver a declarar CON beneficiarios previos | re-declarar funciona con el rol real | resuelto por H7 (B-27): se sustituye, no se borra | HECHO |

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

## H6 — Correcciones pedidas por REV-6 (`claude/mvp-rev6-rls` @ b17a6d61, `docs/trabajo/2026-12-01-rev6-rls/INFORME.md`)
**CA:** Dado el informe de REV-6, cuando se aplican las correcciones, entonces ATQ-8 deja de reproducirse, la elevación de
CU-75 no depende de un `UUID` suelto, cada prueba negativa nueva falla sin el arreglo, y las bajas quedan aplicadas o
registradas con su ID.
**DoD:** cada microtarea con su rojo → verde pegado en `evidencia/rev6-*.txt`; regresión única de los 4 módulos en verde.
**Estado:** A MEDIAS (H6.S4.M4 cerrada por D4; ver el estado de las demás filas de H6)

### H6.S1 — R6-01 (ALTA): CU-03 no puede bajar la calificación de riesgo
**CA:** Dada una calificación ALTO de un analista, cuando la persona se declara «no PEP» con `svc_cumplimiento`, entonces
la declaración queda registrada y la calificación vigente sigue siendo la del analista.
**DoD:** `integrationTest --tests CUCumplimientoRolRealTest` rojo con el CU-03 de 842a7b16, verde con la corrección.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Elevar a sistema solo declaración + beneficiarios; recalificación monotónica (máximo de nivel y diligencia; sin cambio si no sube; diligencia nunca baja) | ATQ-8 verde | `--tests CUCumplimientoRolRealTest --tests CU03Test --tests CU02Test` | HECHO |
| H6.S1.M2 | ATQ-8 como prueba permanente con rol real | rojo con 842a7b16 (`but was: "BAJO/SIMPLIFICADA/-"`), verde con la corrección | `evidencia/rev6-r601-cumplimiento.txt` | HECHO |
| H6.S1.M3 | Prueba de que la autodeclaración PEP SÍ sube BAJO → ALTO/REFORZADA | verde | ídem | HECHO |

### H6.S2 — R6-02 (MEDIA): CU-75 sin `UUID` suelto y con la mutación M1 detectada
**CA:** Dado el repositorio con el rol real, cuando A pide la foto de B, entonces vuelve vacío; quitar el filtro de
titular hace fallar una prueba.
**DoD:** `--tests CUTransparenciaRolRealTest` verde; sin `comoSistema` → rojo; con M1 → rojo.
**Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S2.M1 | `SnapshotRepositorio.disponiblesDelTitular` recibe `ContextoSesion` (no `UUID`) | compila y la unitaria de CU-75 sigue verde | `:servicios:transparencia:test` | HECHO |
| H6.S2.M2 | Prueba de repositorio con rol real que mata M1 | M1 → rojo | `evidencia/rev6-r602-transparencia.txt` | HECHO |
| H6.S2.M3 | Leer bajo la política nativa (`lectura_por_titular`) y quitar `comoSistema` | `SnapshotRepositorio.disponiblesDelTitular` lee con la sesión del titular; otro usuario no ve nada; el titular no escribe | `./gradlew :servicios:transparencia:integrationTest --rerun` + mutación sin política | HECHO (2026-12-07, conciliación): la política `lectura_por_titular` ya está en `dev` (`sql/40_reglas/restricciones.sql`, EJEC-9) y se quitó el `Datos.comoSistema`. `integrationTest` transparencia 172 tests / 0 fallos contra PostgreSQL 16 real ([evidencia](../2026-12-07-conciliacion-planes/evidencia/h6s2m3-integrationTest.txt)); matriz negativa en `CU71SnapshotTitularRolRealTest` (otro usuario ve 0 filas, el titular no escribe, nadie retoca) y `CUTransparenciaRolRealTest` (foto ajena → vacío); mutación: sin `snapshot_reputacion` en `lectura_por_titular` 4 de 9 pruebas dirigidas ponen rojo ([mutación](../2026-12-07-conciliacion-planes/evidencia/h6s2m3-mutacion-sin-politica.txt)) |

### H6.S3 — Ítem 3: las pruebas negativas fallan sin el arreglo
**CA:** Dado el código de `dev`, cuando corren las negativas, entonces fallan; con el arreglo pasan.
**DoD:** salidas «sin arreglo» en `evidencia/rev6-*.txt`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S3.M1 | `declararPorOtraPersona…` y `fotoAjena…` primero ejercitan lo propio (rojo en dev) y después lo ajeno; siguen matando M2 y M1 | rojo en dev, rojo con M1/M2, verde con arreglo | `evidencia/rev6-r601-…`, `rev6-r602-…` | HECHO |

### H6.S4 — Bajas
**CA:** cada baja aplicada o registrada con su ID. **DoD:** archivos y pruebas citados. **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S4.M1 | R6-06.1: el control negativo afirma `current_user = svc_grupos`, `rolsuper = f`, `rolbypassrls = f` | verde | `--tests CU69CicloRolRealTest` | HECHO |
| H6.S4.M2 | R6-06.2/3/4 y R6-05 (nombre de la prueba de #556) en la propuesta | texto corregido | `evidencia/propuesta-base-rol-real.md` | HECHO |
| H6.S4.M3 | R6-05: palabras del REPORTE al peldaño real, evidencia del cierre, corrida única de regresión | REPORTE corregido | `REPORTE.md`, `evidencia/regresion.txt` | HECHO |
| H6.S4.M4 | R6-04: rechazar en el caso de uso a un no privilegiado que declara por otro, con error de contrato | — | — | HECHO — cierre 2026-12-08 por D4 (Pablo: recurso ajeno en CU-03 = 404 sin código nuevo), implementada en #791: declarar PEP por otra persona sin ser privilegiado responde 404 `AP-VAL-05` (código ya existente) y el caso de uso lo rechaza antes de abrir nada. Re-corrido hoy: `AmbitoDeLaPersonaWebTest` 8/8, 0 fallos (`2026-12-08-impl4-conciliacion/evidencia/conteos-tests.txt`, `gradle-web-unit.txt`); `CU03RecursoAjenoRolRealTest` (integración con rol real) no se re-corrió hoy, lo cubre el CI de #791 |
| H6.S4.M5 | R6-07: check-then-act del DELETE y re-declaración 500 | sin DELETE; candado por persona en `reemplazarBeneficiarios` | H7 (B-27) | HECHO |

### H6.S5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S5.M1 | Regresión única de los 4 módulos (spotless + test + integrationTest) | verde | `evidencia/regresion.txt` | HECHO |
| H6.S5.M2 | Push y aviso a la orquestadora | push aceptado | salida de `git push` en el REPORTE | HECHO |

### H6.S6 — REV-6 segunda vuelta (`claude/mvp-rev6-rls` @ 75712d14): R6-08 y R6-09
**CA:** Dada una revisión agendada por un analista, cuando la persona se declara PEP, entonces la fecha no se aleja; y
quien tiene una diligencia COMPLETA de un solo revisor puede declararse PEP sin 500 y con una REFORZADA nueva pendiente.
**DoD:** ATQ-11 y ATQ-12 rojos con el código de 8476fa73 y verdes con la corrección (`evidencia/rev6-r608-r609-cumplimiento.txt`).
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S6.M1 | R6-08: `proxima_revision = min(vigente, ahora + meses)` (sobrecarga de `CalificacionRiesgoRepositorio.calificar` con la fecha) + ATQ-11 permanente | rojo `but was: 2027-06-02` → verde | `--tests CUCumplimientoRolRealTest` | HECHO |
| H6.S6.M2 | R6-09: diligencia menor y terminada → REFORZADA nueva EN_PROCESO; en curso → se eleva solo esa fila (`DiligenciaRepositorio.elevarTipoDe`) + ATQ-12 permanente | rojo `R-UIF-10: falta segunda revisión independiente` → verde | ídem | HECHO |
| H6.S6.M3 | Regresión forzada de los 4 módulos | verde | `evidencia/regresion.txt` | HECHO |
| H6.S6.M4 | Push y aviso | push aceptado | salida en REPORTE | HECHO |

### H6.S7 — REV-6 tercera pasada (`claude/mvp-rev6-rls` @ f62b8dcb): R6-10 y R6-11
**CA:** Dadas dos declaraciones PEP simultáneas, o una elevación de CU-02 en paralelo, entonces ninguna falla y la
diligencia nunca baja; y el analista puede elevar a un PEP con una diligencia vieja COMPLETA de un revisor sin 500.
**DoD:** `CU03ConcurrenciaRolRealTest` rojo con el código de 81660253 y verde con la corrección; regresión forzada de cumplimiento.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S7.M1 | R6-10: `CalificacionRiesgoRepositorio.vigenteParaCambiar` (candado consultivo por persona + `FOR UPDATE`, UPDATE verificado en `svc_cumplimiento`), usado por CU-03 y CU-02 | compila; serializa | `evidencia/rev6-r610-r611-cumplimiento.txt` | HECHO |
| H6.S7.M2 | Carrera CU-03 × CU-03 con rol real, x10, sin ninguna falla | rojo con 81660253 (EXCLUDE) → verde | `--tests CU03ConcurrenciaRolRealTest` | HECHO |
| H6.S7.M3 | Carrera CU-02 × CU-03 con rol real, x10, la diligencia no baja | verde (pasa también sin el arreglo: guarda, no prueba del defecto) | ídem | HECHO |
| H6.S7.M4 | R6-11: CU-02 eleva solo la diligencia vigente en curso; terminada → nueva; se elimina `elevarTipo` (sin llamadores) + ATQ permanente | rojo `R-UIF-10: falta segunda revisión` → verde | ídem | HECHO |
| H6.S7.M5 | Regresión forzada de cumplimiento, push y aviso | verde, push aceptado | `evidencia/regresion.txt` | HECHO |

### H6.S8 — REV-6 cuarta pasada (`claude/mvp-rev6-rls` @ b83125e7): R6-12
**CA:** Dado que CU-03 o CU-02 espera el candado mientras otro abre una vigente, cuando continua, entonces cierra y abre
sin rango invertido y la operacion no se pierde.
**DoD:** intercalado determinista rojo con 2c178c93 (`range lower bound…`) y verde ahora; regresion forzada de cumplimiento.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S8.M1 | `instanteDeCambio` = max(reloj despues del candado, `vigente_desde`), en CU-03 y CU-02 | compila | `:servicios:cumplimiento:test` | HECHO |
| H6.S8.M2 | Intercalado determinista con rol real para CU-03 y para CU-02 (candado tomado por fixture, espera por `pg_locks`) | rojo → verde | `--tests CU03ConcurrenciaRolRealTest` | HECHO |
| H6.S8.M3 | Carrera real x20 CU-02 (CONTINUA) × CU-03 (PEP) que reemplaza la carrera que no escribia: declaracion nunca perdida, solo el rechazo de negocio R-UIF-10 admitido | verde (guarda) | ídem | HECHO |
| H6.S8.M4 | Regresion forzada de cumplimiento, push y aviso | verde | `evidencia/regresion.txt` | HECHO |

### H6.S9 — REV-6 quinta pasada (`claude/mvp-rev6-rls` @ 39149a5e): R6-13 y R6-14
**CA:** Dadas dos re-declaraciones simultaneas, ninguna falla ni se pierde y queda una sola foto vigente; la carrera
CONTINUA×PEP ejercita el orden en que escriben los dos.
**DoD:** intercalado determinista y carrera x20 rojos con bea1352d, verdes ahora; regresion forzada de cumplimiento.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S9.M1 | R6-13: `sustituido_en = GREATEST(clock_timestamp(), registrado_en)` despues del candado | compila | `:servicios:cumplimiento:test` | HECHO |
| H6.S9.M2 | R6-13: intercalado determinista + carrera x20 de re-declaraciones con rol real (0 fallas, 3 declaraciones, foto 1/3) | rojo (`ck_beneficiario_final_sustitucion`) → verde | `--tests CU03ConcurrenciaRolRealTest` | HECHO |
| H6.S9.M3 | R6-14: entradas armadas antes de la barrera; exige `ambosEscribieron > 0` | rojo con la version anterior de la prueba → verde (20/20 ambos) | ídem | HECHO |
| H6.S9.M4 | Barrido de `now()`/instantes antes de candado en cumplimiento | solo 2 restricciones entre transacciones, ambas cubiertas | `evidencia/rev6-r613-r614-cumplimiento.txt` | HECHO |
| H6.S9.M5 | Regresion forzada de cumplimiento, push y aviso | verde | `evidencia/regresion.txt` | HECHO |

## H7 — B-27: `beneficiario_final` se versiona en vez de borrarse (pedido de la orquestadora, hallazgo de EJEC-9)
**Ampliación de alcance (declarada):** la orquestadora asigna a EJEC-6 la fuente del esquema de esta tabla:
`docs/entidades/12_cumplimiento_asfi.puml`, `docs/Restricciones.md`, `scripts/generar_ddl.py` y el `sql/` REGENERADO
(nunca a mano). Sigue fuera: `plataforma/**`, otros servicios.
**CA:** Dada una persona con beneficiarios declarados, cuando vuelve a declarar con `svc_cumplimiento`, entonces las filas
anteriores quedan marcadas `sustituido_en` (no se borran: R-AUD-08, Ley 393, 10 años), las nuevas quedan vigentes, las
lecturas ven solo las vigentes y el titular no ve las de otra persona.
**DoD:** generar ×2 con la misma huella; `sql/aplicar.sql` ×2 en base nueva y en base existente (EXIT=0); jOOQ
regenerado sin deriva; tests con rol real rojo → verde; regresión forzada de cumplimiento.
**Estado:** HECHO

### H7.S1 — Fuente del esquema
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | `sustituido_en : TIMESTAMPTZ <<NULL>>` en el `.puml` + `COLUMNAS_AGREGADAS` del generador | la columna existe en base nueva y en existente | `generar_ddl.py` ×2 misma huella; `aplicar.sql` ×2 ×2 | HECHO |
| H7.S1.M2 | `docs/Restricciones.md` (R-AUD-08): índice `ix_beneficiario_final_vigentes`, CHECK `ck_beneficiario_final_sustitucion`, trigger que impide modificar una fila sustituida | objetos nombrados en la base | `extraer_sql.py`; consulta a `pg_indexes`/`pg_constraint`/`pg_trigger` | HECHO |
| H7.S1.M3 | Verificar que `svc_cumplimiento` tiene UPDATE y NO DELETE sobre la tabla | privilegios esperados | `has_table_privilege` con la base aplicada | HECHO |

### H7.S2 — Código y pruebas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S2.M1 | `reemplazarBeneficiarios`: UPDATE `sustituido_en` de las vigentes + INSERT de las nuevas; sin DELETE; lecturas `sustituido_en IS NULL` | compila | `:servicios:cumplimiento:test` | HECHO |
| H7.S2.M2 | Pruebas con rol real: primera declaración, re-declaración (rojo antes / verde después), historial conservado, lectura solo de vigentes, titular no ve las de otro, fila sustituida inmutable | rojo → verde | `--tests CU03BeneficiariosRolRealTest` (5/5; 4/5 rojos con el repositorio de e9ccdc69) | HECHO |
| H7.S2.M3 | Regresión forzada de cumplimiento + push + aviso | verde | `evidencia/regresion.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El arreglo exige cambiar una política (`sql/`) o `plataforma` | Fuera de alcance | Se registra como propuesta con la reproducción SQL; no se aplica |
| Una lectura bajo RLS no falla: devuelve menos filas | Defecto silencioso | Las pruebas comparan conteos, no solo ausencia de excepción |
| Testcontainers lento en esta máquina | Tiempo | Un solo `integrationTest` a la vez (regla 70) |
