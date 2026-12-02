# Reporte — B-08: DELETE legítimo sin GRANT en los roles `svc_*`

> **AVANCE: 12 / 12 — 100 %.** Quedan abiertas 3 decisiones de Pablo (ver Pendiente): CU-03 sigue sin funcionar con el rol real hasta que se rediseñe `beneficiario_final`.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec9-grant-delete` (base `dev` da44e755, sin PR)
- Peldaño de evidencia alcanzado: esquema/permisos `TESTED` (tests dirigidos con el rol real, antes rojo / después
  verde) · regresión de los 4 módulos: regresión en verde (1.102 tests de `test` + `integrationTest` en notificaciones, identidad, transparencia y cumplimiento; transparencia se volvió a correr tras ATQ-7: 179) · no `VERIFIED` de punta a punta: ningún servicio se levantó
  contra la base (ver No cubierto).

## Decisión por tabla

| Tabla (rol) | Sitio que borra | Decisión | Criterio |
|---|---|---|---|
| `notificaciones.cola_envio` (`svc_notificaciones`) | `EnvioRepositorio.java:150` (`aColaMuerta`), `:168` (`sacarDeLaCola`) | **GRANT DELETE** | cola técnica: el envío queda en `envio_notificacion`, el agotado en `cola_muerta` |
| `identidad.rol_permiso` (`svc_identidad`) | `RolesPersonalizadosRepositorio.java:143` (`quitarPermisos`) | **GRANT DELETE** | tabla de enlace sin datos propios; lo quitado queda en el evento `identidad.rol_editado` (`EventosDeRoles.detalleDeEdicion`, outbox) y, con cuatro ojos, en la solicitud |
| `transparencia.puntaje_reputacion` (`svc_transparencia`) | `ReputacionRepositorio.java:198` (`borrarPuntaje`) | **GRANT DELETE** | proyección recalculable desde `evento_reputacion` (append-only, intacto); un solo puntaje por usuario (R-REP-02). RLS sigue: solo privilegiado/sistema |
| `transparencia.componente_score` (`svc_transparencia`) | `ReputacionRepositorio.java:192` | **GRANT DELETE** | desglose del puntaje, se recalcula con él |
| `cumplimiento.beneficiario_final` (`svc_cumplimiento`) | `DeclaracionPepRepositorio.java:47` (`reemplazarBeneficiarios`) | **SIN DELETE — rediseño** | declaración de debida diligencia: R-AUD-08 (`docs/Restricciones.md:81`, Ley 393, 10 años) prohíbe depurarla. `DECISION_REQUIRED` |
| `identidad.factor_mfa` (`svc_identidad`) | `FactorTotpRepositorio.java:60` (`iniciar`) | **SIN DELETE** | tabla de factores de autenticación; ejec2 (H2.S1.M5, rama `claude/mvp-ejec2-seguridad-rls`) ya reemplaza el DELETE por UPDATE de la fila pendiente. Roto en `dev` hasta ese merge |
| `identidad.borrador_onboarding` (`svc_identidad`) | `BorradorOnboardingRepositorio.java:79` | ya tenía GRANT | `sql/15_infra/borradores.sql:51`, sin cambio |
| `notificaciones.envio_notificacion` | — (ningún DELETE en el código) | sin cambio | ejec2 lo listó en la reproducción, pero no hay sitio que lo borre; el test de CU-83 verifica que sigue sin DELETE |

Append-only: ninguna de las 6 tablas borradas por el código está en `modelo.APPEND_ONLY`, y la base confirma
`total svc_* con DELETE sobre tablas append-only: 0`. `ON CONFLICT … DO UPDATE`: 8 sitios, todos con UPDATE y
ninguno sobre append-only — sin el mismo problema.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario de los 8 `DELETE` de `servicios/**/src/main` y `plataforma/**` contra `has_table_privilege` | `python3 evidencia/inventario.py` | PASS — `evidencia/h1s1m1-inventario-antes.txt` (6 tablas sin DELETE) |
| H1.S1.M2 | `ON CONFLICT DO UPDATE` cruzado con UPDATE y APPEND_ONLY | `psql` + `grep` | PASS — 8/8 con UPDATE, 0 append-only (`evidencia/h1s1m2-on-conflict-do-update.txt`) |
| H1.S2.M1 | `BORRABLES` en la sección de permisos de `scripts/generar_ddl.py` → 4 `GRANT DELETE` en `sql/00_base/03_permisos.sql`; el generador aborta (exit 1) con un borrable append-only o inexistente | `python3 scripts/generar_ddl.py` | PASS — exit 0, diff solo en `03_permisos.sql` (`h1s2m1-generar.txt`); guardián 4/4 abortos + corrida completa exit 1 (`h1s2m1-guardian.txt`) |
| H1.S2.M2 | Aplicación ×2 en base existente y en base nueva; deriva 0 | `psql -f sql/aplicar.sql` ×2 ×2 · regenerar ×2 | PASS — 4× EXIT=0, privilegios esperados en ambas, huella de `sql/` idéntica (`h1s2m2-aplicar-x2.txt`) |
| H1.S3.M1 | CU-83 con `svc_notificaciones`: un envío sale una vez y deja la cola; agotado y sin proveedor van a cola muerta | `gradlew :servicios:notificaciones:integrationTest --tests '*CU83RolRealTest'` | ANTES 3/4 rojos (`permission denied for table cola_envio`) → DESPUÉS 4/4 (`h1s3m1-cu83-rol-real.txt`) |
| H1.S3.M2 | CU-135 editar con `svc_identidad`: el permiso quitado sale de `rol_permiso` | `… :servicios:identidad:integrationTest --tests '*CU135QuitarPermisoRolRealTest'` | ANTES 2/2 rojos (`permission denied for table rol_permiso`) → DESPUÉS 2/2 (`h1s3m2-cu135-rol-real.txt`) |
| H1.S3.M3 | CU-71 con `svc_transparencia` (sesión BACKOFFICE): un solo puntaje, componentes del último cálculo, eventos intactos; RLS sigue negando a PARTICIPANTE | `… :servicios:transparencia:integrationTest --tests '*CU71RecalcularRolRealTest'` | ANTES 2/2 rojos (`permission denied for table componente_score`, incluso en el PRIMER cálculo) → DESPUÉS 2/2 (`h1s3m3-cu71-rol-real.txt`) |
| H1.S3.M4 | `beneficiario_final` sigue protegido con `svc_cumplimiento` | `… :servicios:cumplimiento:integrationTest --rerun --tests '*CU03BeneficiarioFinalRolRealTest'` | 2/2 verde antes y después, por diseño (`h1s3m4-cu03-rol-real.txt`) |
| H1.S4.M1 | `cola_envio`: reenvío infinito reproducido y orden envío/commit demostrado | caracterización temporal | ANTES: 3 lotes = 3 envíos al proveedor; DESPUÉS: COMMIT fallido tras aceptar el proveedor = 2 envíos (`h1s4m1-cola-envio-orden.txt`) |
| H1.S5.M1 | Verificadores del repo | `python3 scripts/verificar_boveda.py` · `verificar_seguridad.py` | EXIT=0 ambos; 7 avisos preexistentes, mismo conteo en `dev` (`h1s5m1-verificadores.txt`) |
| H1.S3.M5 | (pedido de la orquestadora, ATQ-7) `snapshot_reputacion` en `lectura_por_titular` (`docs/Restricciones.md` R-SEG-03 → `sql/40_reglas/restricciones.sql` regenerado): el titular lee su foto, otro usuario no la ve, el titular no la escribe | `… :servicios:transparencia:integrationTest --rerun --tests '*CU71SnapshotTitularRolRealTest'` | ANTES 1/3 rojo (el titular veía la foto vacía) → DESPUÉS 3/3; aplicar ×2 en las dos bases, deriva 0, verificadores EXIT=0 (`h1s3m5-snapshot-titular-rol-real.txt`, `h1s3m5-aplicar-deriva-gates.txt`) |
| H1.S5.M2 | Regresión de los 4 módulos | `./gradlew --continue :servicios:<s>:test :servicios:<s>:integrationTest --rerun`, en serie | 1.102 tests, 0 fallos, 0 saltados; transparencia otra vez tras ATQ-7: 179, 0 fallos (`h1s5m2-regresion.txt`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Rediseño de `beneficiario_final` (CU-03) | `DECISION_REQUIRED` — fuera del alcance de esta sesión (cambio de columnas y de lógica) | Pablo / oficial de cumplimiento confirman que la declaración previa se conserva. Propuesta: columna `sustituido_en TIMESTAMPTZ NULL` en `docs/entidades/12_cumplimiento_asfi.puml` (vigente = `sustituido_en IS NULL`) y `reemplazarBeneficiarios` hace `UPDATE … SET sustituido_en = now() WHERE usuario_id = ? AND sustituido_en IS NULL` en vez de `DELETE`. Si en cambio deciden que se puede borrar, es una línea en `BORRABLES` |
| CU-83: enviar después del commit (96.3.4) | `TODO` — cambio de lógica, fuera de alcance | dueño de notificaciones: tomar (marcar TOMADO y confirmar) → enviar fuera de la transacción con la clave de idempotencia del envío → marcar en transacción corta (ADR-018) |
| CU-04 TOTP con rol real (`factor_mfa`) | depende del merge de `claude/mvp-ejec2-seguridad-rls` (H2.S1.M5) | merge de ejec2 |

## Evidencia
Todo en `evidencia/`:
`inventario.py` · `h1s1m1-inventario-antes.txt` · `h1s1m2-on-conflict-do-update.txt` · `h1s2m1-generar.txt` ·
`h1s2m1-guardian.txt` · `h1s2m2-aplicar-x2.txt` · `resultado_junit.py` · `h1s3m1-cu83-rol-real.txt` ·
`h1s3m2-cu135-rol-real.txt` · `h1s3m3-cu71-rol-real.txt` · `h1s3m4-cu03-rol-real.txt` ·
`h1s3m4-CU03CaracterizacionTest.java.txt` · `h1s4m1-cola-envio-orden.txt` · `h1s4m1-CU83CaracterizacionTest.java.txt` ·
`h1s5m1-verificadores.txt` · `h1s3m5-snapshot-titular-rol-real.txt` · `h1s3m5-aplicar-deriva-gates.txt` · `h1s5m2-regresion.txt`

```text
$ BEGIN; SET LOCAL ROLE svc_* ; has_table_privilege(...)        (base nueva, sql/ de esta rama, aplicada ×2)
svc_notificaciones notificaciones.cola_envio DELETE=true
svc_identidad identidad.rol_permiso DELETE=true
svc_transparencia transparencia.puntaje_reputacion DELETE=true
svc_transparencia transparencia.componente_score DELETE=true
svc_cumplimiento cumplimiento.beneficiario_final DELETE=false
svc_identidad identidad.factor_mfa DELETE=false
total svc_* con DELETE sobre tablas append-only: 0
```

## No cubierto
- Ningún servicio se levantó como proceso contra la base: los casos de uso se ejercitaron en pruebas de integración
  (Testcontainers, PostgreSQL 16 real, `sql/aplicar.sql` real, `SET LOCAL ROLE svc_*`), no por HTTP.
- `CU83DespacharLote.ejecutar` **no tiene ningún llamador en `src/main`** (ni `@Scheduled` ni controlador): el
  reenvío infinito existe en cuanto alguien lo cablee; hoy no hay un trabajador que lo dispare en producción.
- El caso de uso completo de CU-03 con sesión PARTICIPANTE choca antes con la política de fila de
  `declaracion_pep` (`new row violates row-level security policy`): ajeno a B-08, no se tocó ni se diagnosticó.
- CU-135 solo se ejercitó en la rama sin cuatro ojos (permisos de riesgo bajo); la aprobación de una solicitud
  pendiente llega al mismo `quitarPermisos` pero no se corrió con el rol real.
- `rol_permiso` y `cola_envio` no tienen RLS: con el GRANT, `svc_*` puede borrar cualquier fila de esas tablas; el
  acotamiento depende del `WHERE` del repositorio.

## Desvíos del plan
- Ampliación del alcance a pedido de la orquestadora (mensajes de 00:34 y 00:43): ATQ-7, política de lectura del
  titular sobre `snapshot_reputacion`. Se agregó como H1.S3.M5. Mientras corría la regresión solo se editó
  `docs/Restricciones.md` (commit 3355b2e4, «en curso»): `sql/` se regeneró al terminar, para no cambiar el esquema
  que cada módulo aplica al arrancar.
- H1.S3.M4: el plan esperaba que la re-declaración fallara; la evidencia muestra que falla **toda** declaración
  (`CU03DeclararPep.java:113` borra siempre). Se agregó la caracterización del caso de uso completo.
- `integrationTest` no declara `sql/` como entrada: con solo `03_permisos.sql` cambiado, Gradle dio la tarea por
  `UP-TO-DATE`. Desde H1.S3.M4 todas las corridas usan `--rerun`; se verificó en los logs que las corridas
  anteriores sí ejecutaron (ninguna `UP-TO-DATE`).
- Las caracterizaciones de CU-83 y CU-03 se corrieron como pruebas temporales y se guardaron como `.java.txt` en
  `evidencia/`: documentan defectos, no requisitos, y no se versionan como tests.

## Riesgos residuales
- CU-03 sigue inutilizable con el rol real hasta que se decida el rediseño (impacto: alta de cualquier titular
  que pase por la declaración PEP).
- CU-83 envía dentro de la transacción: un COMMIT fallido después de que el proveedor aceptó reenvía el mensaje
  (reproducido). El GRANT elimina el bucle infinito, no el duplicado por fallo de commit.
- `integrationTest` sin `sql/` como entrada: cualquier cambio solo de esquema puede pasar el CI local con
  resultados viejos (preexistente, no corregido: fuera de alcance).

## Decisiones y ambigüedades
1. `beneficiario_final` sin DELETE (R-AUD-08). Supuesto tomado; **confirmar con Pablo / oficial de cumplimiento**.
2. `rol_permiso` con DELETE (ejec2 lo había dejado `DECISION_REQUIRED`: DELETE o vigencia). Supuesto: enlace sin
   datos propios, con rastro en el evento de bitácora. **Confirmar con Pablo**.
3. `factor_mfa` sin DELETE: se prefiere el cambio de lógica de ejec2 (mínimo privilegio). **Confirmar con Pablo**.
4. Mecanismo: `BORRABLES` vive en la sección de permisos de `scripts/generar_ddl.py` (no en `modelo.py`) para no
   tocar el archivo de modelo que otras ramas editan; el patrón previo es `CATALOGO_ESCRITOR`/`COMPARTIDAS_LECTURA`.
