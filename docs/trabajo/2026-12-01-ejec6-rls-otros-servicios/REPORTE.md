# Reporte — EJEC-6 (B-04b, S1): caminos con RLS de grupos, organizador, cumplimiento y transparencia con el rol real

> **AVANCE: 52 / 55 — 94,5 %.** 3 microtareas BLOQUEADO: dos ya resueltas en la rama de EJEC-9 sin integrar (GRANT DELETE de CU-71 y `snapshot_reputacion` legible por su titular) y una a la espera de Pablo (código de error de R6-04). Con el código de ESTA rama, CU-71 sigue fallando con el rol real.

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec6-rls-otros-servicios` (desde `dev` da44e755)
- Ronda 2: correcciones de REV-6 (`claude/mvp-rev6-rls` @ b17a6d61). Ronda 3: segunda vuelta de REV-6 (@ 75712d14,
  «aprobado con observaciones»), R6-08 y R6-09. Ronda 4: tercera pasada (@ f62b8dcb, aprobado), R6-10 y R6-11.
- Ronda 5: **B-27** (pedido de la orquestadora, hallazgo de EJEC-9): `beneficiario_final` se versiona. **Amplía el
  alcance** a la fuente del esquema de esa tabla (`.puml`, `docs/Restricciones.md`, `scripts/generar_ddl.py` y `sql/`
  regenerado).
- Ronda 6: cuarta pasada de REV-6 (@ b83125e7), R6-12. Ronda 7: quinta pasada (@ 39149a5e), R6-13 y R6-14.
- Ronda 8: tres pasos de la CI de integración en rojo (6b SQL concatenado en una fixture, 6d 19 pruebas sin
  criterio en la bóveda, 6i catálogo de datos sin `sustituido_en`). Corregidos; la réplica de la CI dice «FALLOS:
  ninguno» (`evidencia/ci-integracion.txt`). B-27 suma dos escenarios Gherkin a CU-03; las pruebas técnicas llevan el
  prefijo exento `rls:` / `concurrencia:` del verificador.
- Peldaño de evidencia: `TESTED`. Los tests dirigidos pasan con PostgreSQL 16 real (Testcontainers) y `SET LOCAL ROLE
  svc_<servicio>`, y la regresión de los 4 módulos pasa. Nada se ejercitó por HTTP con el servicio desplegado.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.M1/M2 | 31 tablas con RLS forzada listadas desde la base real; tabla → caminos → prueba → veredicto | `psql … pg_policy` | `evidencia/politicas-pg_policy.txt`, `inventario.md` |
| H2.M1/M2 | grupos: postular (CU-68) y admitir por el organizador con `svc_grupos`; segunda postulación rechazada | `integrationTest --tests CU68CicloRolRealTest` | PASS 2/2 — `evidencia/grupos-rol-real.txt` |
| H2.M3/M4 | grupos: firmas → conformación (CU-69), sorteo (CU-60), detalle por un integrante no creador; control negativo (sin contexto 0 filas; rol `svc_grupos` no superusuario ni BYPASSRLS) | `--tests CU69CicloRolRealTest` | PASS 3/3 |
| H2.M5 | organizador: postular, aprobar, consulta propia, vía básica + firma (CU-90/91) | `--tests CU90CicloRolRealTest` | PASS 2/2 — `evidencia/organizador-rol-real.txt` |
| H2.M6 | transparencia: verificación pública del sorteo (CU-61), eventos (CU-70), certificado (CU-75) | `--tests CUTransparenciaRolRealTest` | PASS 5/5 — `evidencia/rev6-r602-transparencia.txt` |
| H2.M7 | cumplimiento: contrato (CU-05), declaraciones (CU-03) | `--tests CUCumplimientoRolRealTest` | PASS 6/6 — `evidencia/rev6-r601-cumplimiento.txt` |
| H3.M1 | CU-75: los tests dirigidos pasan; el titular emite su certificado con el rol real (antes AP-CU75-01 siempre) | rojo sin `comoSistema` / verde con él | `evidencia/rev6-r602-transparencia.txt` |
| H3.M3/M4 | CU-03: los tests dirigidos pasan; la primera declaración propia se registra con el rol real (antes 42501 y luego `permission denied`) | rojo en dev / verde | `evidencia/rev6-r601-cumplimiento.txt` |
| H4.M1 | Propuesta de base con rol real (corregida tras REV-6) | — | `evidencia/propuesta-base-rol-real.md` |
| H6.S1.M1–M3 | **R6-01**: elevación acotada a declaración + beneficiarios; la recalificación derivada es monotónica; ATQ-8 es ahora prueba permanente | rojo con 842a7b16 (`but was: "BAJO/SIMPLIFICADA/-"`) / verde | `evidencia/rev6-r601-cumplimiento.txt` |
| H6.S2.M1/M2 | **R6-02** (parcial): `disponiblesDelTitular` recibe la sesión; prueba de repositorio que mata M1 | M1 → rojo (`Expecting an empty Optional but was containing value`) / verde | `evidencia/rev6-r602-transparencia.txt` |
| H6.S3.M1 | Ítem 3: las negativas fallan sin el arreglo y siguen matando M1/M2 | rojo en dev, con M1 y con M2 | ídem |
| H6.S4.M1–M3, M5 | R6-06.1 (afirmación de rol), propuesta (R6-06.2/3/4, R6-05), este reporte, R6-07 registrado | — | ver abajo |
| H6.S6.M1 | **R6-08**: subir la calificación no aleja la próxima revisión del analista (`proxima = min(vigente, ahora + meses)`); ATQ-11 permanente | rojo con 8476fa73 (`but was: 2027-06-02`) / verde | `evidencia/rev6-r608-r609-cumplimiento.txt` |
| H6.S6.M2 | **R6-09**: quien tiene una diligencia COMPLETA de un revisor puede declararse PEP; se abre una REFORZADA nueva EN_PROCESO y la terminada no se toca; ATQ-12 permanente | rojo (`R-UIF-10: falta segunda revisión independiente`) / verde | ídem |
| H6.S7.M1–M2 | **R6-10**: CU-02 y CU-03 leen la calificación vigente con candado por persona y `FOR UPDATE`; dos declaraciones PEP simultáneas (x10) ya no fallan | rojo con 81660253 (violación de `ex_calificacion_vigente`) / verde | `evidencia/rev6-r610-r611-cumplimiento.txt` |
| H6.S7.M3 | Carrera CU-02 × CU-03 (x10): la diligencia del analista no baja | verde; **también verde sin el arreglo** (guarda de regresión) | ídem |
| H6.S7.M4 | **R6-11**: CU-02 eleva solo la diligencia vigente en curso; si está terminada abre una nueva; `elevarTipo` eliminado | rojo (`R-UIF-10: falta segunda revisión independiente`) / verde | ídem |
| H6.S7.M5 | Regresión forzada de cumplimiento (16 + 345, 0 fallos) | `./gradlew --rerun-tasks …` | `evidencia/regresion.txt` |
| H6.S6.M3 | Regresión forzada (`--rerun-tasks`) de los 4 módulos | `./gradlew --rerun-tasks --continue …` | `evidencia/regresion.txt` |
| H6.S8.M1–M2 | **R6-12**: CU-03 y CU-02 toman el instante DESPUÉS del candado (`instanteDeCambio` = max(reloj, `vigente_desde`)); quien espera ya no cierra la vigente ajena con un rango invertido | intercalado determinista, rojo con 2c178c93 (`range lower bound must be…`, CU-03 y CU-02) / verde | `evidencia/rev6-r612-cumplimiento.txt` |
| H6.S8.M3 | Carrera real ×20 CU-02 (CONTINUA) × CU-03 (PEP), en lugar de la que no escribía: ninguna declaración perdida, ninguna falla de concurrencia | verde (también con 2c178c93: guarda) | ídem |
| H6.S9.M1–M2 | **R6-13**: `sustituido_en = GREATEST(clock_timestamp(), registrado_en)` tomado después del candado; dos re-declaraciones simultáneas ya no violan `ck_beneficiario_final_sustitucion` | intercalado determinista y carrera ×20, rojos con bea1352d / verdes (0 fallas, 3 declaraciones, foto vigente 1 de 3) | `evidencia/rev6-r613-r614-cumplimiento.txt` |
| H6.S9.M3 | **R6-14**: la carrera CONTINUA×PEP arma las entradas antes de la barrera y exige que los dos escriban | rojo con la versión anterior de la prueba / verde: ambos escribieron 20 de 20 | ídem |
| H6.S9.M4 | Barrido: en cumplimiento solo dos restricciones comparan instantes entre transacciones, y las dos quedan cubiertas | `pg_constraint` + `grep` | ídem |
| H7.S1.M1–M3 | **B-27 esquema**: `sustituido_en TIMESTAMPTZ NULL`; índice `ix_beneficiario_final_vigentes` (parcial, vigentes); `ck_beneficiario_final_sustitucion`; trigger `tg_beneficiario_sustituido_inmutable` (R-AUD-08); `svc_cumplimiento` con UPDATE y sin DELETE | `generar_ddl.py` + `extraer_sql.py` ×2 (misma huella `95e2babd445c946c`); `aplicar.sql` ×2 en base nueva y en existente (EXIT=0 ×4); jOOQ con `SUSTITUIDO_EN` | `evidencia/b27-beneficiario-final.txt` |
| H7.S2.M1–M2 | **B-27 código**: re-declarar marca las vigentes como sustituidas e inserta las nuevas (sin DELETE); candado por persona (cierra R6-07). Pruebas con rol real: primera, re-declaración, sin beneficiarios, lectura de vigentes y aislamiento, fila sustituida inmutable | rojo con el repositorio de e9ccdc69 (4/5, `permission denied for table beneficiario_final`) / verde 5/5 | ídem |
| H7.S2.M3 | Regresión forzada de cumplimiento (16 + 350, 0 fallos) | `./gradlew --rerun-tasks …` | `evidencia/regresion.txt` |
| H3.M5 | Volver a declarar con beneficiarios previos funciona con el rol real (resuelto por B-27) | ídem | ídem |
| H5.M1 / H6.S5.M1 | Regresión única de los 4 módulos | `./gradlew --continue …` | `evidencia/regresion.txt` |
| H5.M2 / H6.S5.M2 | Push y aviso a la orquestadora | `git push` | salida pegada en §Evidencia |

**R6-01 — criterio conservador aplicado; confirmación de cumplimiento pendiente (Pablo).** La autodeclaración PEP puede
subir o mantener la calificación vigente, nunca bajarla. Si alguna vez debe poder bajarla, es una decisión de negocio de
cumplimiento.

## A medias
Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.M2 | BLOQUEADO (resuelto en la rama de EJEC-9, sin integrar) | CU-71 falla con `svc_transparencia` (`permission denied for table componente_score`). EJEC-9 agregó el `GRANT DELETE` sobre `componente_score` y `puntaje_reputacion` en `claude/mvp-ejec9-grant-delete` (`BORRABLES` del generador) y lo probó con el rol real. Se destraba al integrar esa rama. |
| H6.S2.M3 | BLOQUEADO (resuelto en la rama de EJEC-9, sin integrar) | EJEC-9 puso `snapshot_reputacion` en `lectura_por_titular` (`docs/Restricciones.md`, R-SEG-03) en `claude/mvp-ejec9-grant-delete`. Al integrarla, se puede quitar el `comoSistema` de `SnapshotRepositorio` (trabajo posterior a la integración). |
| H6.S4.M4 | BLOQUEADO (DECISION_REQUIRED) | R6-04: el contrato de CU-03 no tiene código de error de titularidad. Hoy rechazan la web (`soloElPropio`) y la política (42501 → 500). Hace falta definir el código (p. ej. `AP-CU03-03`) con Pablo. |

## Evidencia (salidas literales en `evidencia/`)

```text
## R6-01 — CU03DeclararPep de 842a7b16
CUCumplimientoRolRealTest > REV-6 ATQ-8 · … declararse 'no PEP' NO baja la calificacion ALTO de un analista FAILED
     but was: "BAJO/SIMPLIFICADA/-"
6 tests completed, 1 failed
## dev da44e755 (sin ningún arreglo): 5 de 6 FAILED por
ERROR: new row violates row-level security policy for table "declaracion_pep"
## mutación M2 (propia = true)
CUCumplimientoRolRealTest > … A declara lo suyo pero NO puede declarar POR otra persona FAILED
    Expecting code to raise a throwable.
## con la corrección
BUILD SUCCESSFUL in 13s        (y CUCumplimientoRolRealTest + CU03Test + CU02Test: BUILD SUCCESSFUL in 27s)

## R6-02 — sin el comoSistema (firma nueva conservada)
5 tests completed, 3 failed    (ErrorDeNegocio: No hay una foto de reputacion… / Expecting Optional to contain a value)
## mutación M1 (sin AND usuario_id = ?)
… A emite sobre SU foto pero no sobre la de OTRA persona FAILED  — Expecting code to raise a throwable.
… el repositorio devuelve la foto de la SESION y nunca la de otra persona FAILED — Expecting an empty Optional but was containing value
## con el arreglo
BUILD SUCCESSFUL in 22s        (:servicios:transparencia:test + CUTransparenciaRolRealTest)
```

```text
## Ronda 3 — R6-08/R6-09, con el código de 8476fa73
CUCumplimientoRolRealTest > REV-6 ATQ-12 · … diligencia COMPLETA de un revisor SI puede declararse PEP FAILED
    … update "cumplimiento"."debida_diligencia" set tipo = ? where usuario_id = …; ERROR: R-UIF-10: falta segunda revisión independiente
CUCumplimientoRolRealTest > REV-6 ATQ-11 · … NO aleja la proxima revision que agendo el analista FAILED
     but was: 2027-06-02 (java.time.LocalDate)
8 tests completed, 2 failed
## con la corrección
BUILD SUCCESSFUL in 13s    (y + CU03Test + CU02Test: BUILD SUCCESSFUL in 21s)
## Regresión forzada, ronda 3
$ ./gradlew --rerun-tasks --continue :servicios:{grupos,organizador,cumplimiento,transparencia}:{spotlessCheck,test,integrationTest}
BUILD SUCCESSFUL in 3m 25s   rc=0
grupos 125/0 · 342/0 · organizador 15/0 · 120/0 · cumplimiento 16/0 · 342/0 · transparencia 27/0 · 152/0
```

```text
## Regresión única, ronda 2 (código de 1b985bda) — evidencia/regresion.txt
$ ./gradlew --continue :servicios:{grupos,organizador,cumplimiento,transparencia}:{spotlessCheck,test,integrationTest}
BUILD SUCCESSFUL in 2m 20s   rc=0
grupos 125/0 · 342/0 · organizador 15/0 · 120/0 · cumplimiento 16/0 · 340/0 · transparencia 27/0 · 152/0
## Push
$ git push   →   842a7b16..1b985bda  claude/mvp-ejec6-rls-otros-servicios -> claude/mvp-ejec6-rls-otros-servicios
```

Índice: `politicas-pg_policy.txt`, `inventario.md`, `grupos-rol-real.txt`, `organizador-rol-real.txt`,
`transparencia-rol-real-ANTES.txt`, `transparencia-rol-real.txt`, `cumplimiento-rol-real-ANTES.txt`,
`cumplimiento-rol-real.txt` (ronda 1), `rev6-r601-cumplimiento.txt`, `rev6-r602-transparencia.txt` (ronda 2),
`grant-delete-faltante.txt`, `regresion.txt`, `propuesta-base-rol-real.md`.

## Gate de seguridad (regla 90.6)

| Elevación | Amenaza | Control (archivo) | Test negativo con rol real | Riesgo residual |
|---|---|---|---|---|
| CU-75 lee `snapshot_reputacion` como sistema | A firma un certificado sobre la foto de B | `SnapshotRepositorio.disponiblesDelTitular`: recibe la sesión y filtra `usuario_id` = el de la sesión; `CU75EmitirCertificado`: titular = sesión (R-SEG-03) | `fotoAjenaConElRolReal`, `repositorioSoloDevuelveLaFotoDeLaSesion` (matan M1) | El control es código y no la política (H6.S2.M3, pendiente de esquema) |
| CU-03 escribe declaración y beneficiarios propios como sistema | A declara por B | La elevación solo aplica si `entrada.usuarioId == ctx.usuarioId`; si no, decide la política. Web: `AdhesionController.soloElPropio` | `declararPorOtraPersonaSeRechazaConElRolReal` (mata M2) | El rechazo en el caso de uso es un 500 (R6-04, pendiente) |
| CU-03 recalifica como sistema (fecha) | Subir el riesgo posterga la revisión que agendó el analista (ATQ-11) | `recalificarSinBajar`: `proxima = min(vigente, ahora + meses)` | `subirNoAlejaLaProximaRevision` | ninguno conocido |
| CU-03 eleva la diligencia como sistema | Dar por revisada en REFORZADA una diligencia terminada, o perder la declaración PEP por un 500 (ATQ-12) | Terminada → REFORZADA nueva EN_PROCESO; en curso → `elevarTipoDe` solo esa fila | `pepConDiligenciaCompletaDeUnRevisor` | Una REFORZADA en curso convive con la terminada anterior (es lo que se quiere: queda pendiente) |
| CU-03 recalifica como sistema | La persona baja su calificación de riesgo (ATQ-8) | `CU03DeclararPep.recalificarSinBajar`: máximo de nivel y diligencia contra lo vigente; sin cambio si no sube; `debida_diligencia` nunca baja | `autodeclaracionNoBajaLaCalificacionDelAnalista` (ATQ-8), `autodeclaracionPuedeSubirLaCalificacion` | Criterio conservador sin confirmar por cumplimiento |

## No cubierto

- **R6-12/R6-14, carrera real**: con las entradas armadas antes de la barrera, los dos escribieron 20 de 20. El orden
  inverso (la declaración primero), en el que R-UIF-10 rechaza CONTINUA para un PEP, sigue admitido en la prueba pero no
  ocurrió en esta corrida.

- Nada por HTTP con servicio desplegado y token real.
- Caminos de operador (BACKOFFICE, privilegiado) de los 4 servicios y grupos CU-62/63/64/65 no se ejercitaron con el
  rol real (detalle en `inventario.md`).
- Caminos con token `SERVICIO_*` y consumidores de eventos: no ejercitados.
- Concurrencia de dos primeras declaraciones CU-03 (R6-07): razonada, no ejercitada.
- `debida_diligencia` en `CONTINUA` y declaración PEP: no se baja, pero no se probó si el trigger `tg_ddd_pep` acepta
  `CONTINUA` como cumplimiento de REFORZADA.
- R6-09 con una diligencia menor EN CURSO (se eleva solo esa fila): no tiene prueba propia; ATQ-12 cubre la terminada.
- Carrera CU-02 × CU-03: la prueba (x10) pasa con y sin el arreglo; la ventana es demasiado chica para provocarla. El
  arreglo para ese caso se sostiene por diseño (`FOR UPDATE` + candado compartido), no por una prueba que lo distinga.
- Por HTTP, la violación del EXCLUDE ya se traducía a 409 `AP-BD-04` (`plataforma/.../FallaDeLaBase.java:84` +
  `ManejadorGlobalDeErrores:146`); el «500» de ATQ-15 era la excepción cruda en la prueba de caso de uso. Con la
  serialización, la carrera ya no llega a la base. No se ejercitó por HTTP.
- Ronda 4 solo re-corrió cumplimiento: los otros 3 módulos no cambiaron desde la regresión forzada de la ronda 3.

## Desvíos del plan

- H1–H5 usan dos capas (H → M), lo que la regla 20 §2 no admite. H6 ya usa las tres. `plan_status.py` no reconoce H1–H5
  y el avance se cuenta a mano: 31 microtareas.
- Ronda 1: el arreglo de CU-75 se puso primero en el caso de uso y rompió una unitaria (TEST_BUG del lugar del
  arreglo). Se movió al repositorio. Esa primera regresión terminó en `BUILD FAILED` y solo se re-corrió transparencia;
  la ronda 2 aporta una corrida única de los 4 módulos.
- R6-02: la orquestadora pidió leer bajo la política nativa. No se puede sin cambiar `sql/`, así que se aplicó la parte
  que cabe en el alcance (sesión en vez de `UUID` y prueba que mata M1) y lo demás quedó registrado (H6.S2.M3).
- Para demostrar «sin arreglo» en R6-02 se quitó solo el `comoSistema` y se conservó la firma nueva, porque la prueba
  nueva no compila contra el repositorio de `dev`.
- La salida de `SalidaDeclaracion.nivelRiesgo` y el evento `cumplimiento.pep_declarado` llevan ahora el nivel que queda
  **vigente** (máximo), no el que resulta solo de la declaración.

## Riesgos residuales

- **Conflicto al integrar con EJEC-9**: las dos ramas tocan `docs/Restricciones.md`, `sql/40_reglas/restricciones.sql` y
  `scripts/metadata_enriquecida.json` (EJEC-9 además `03_permisos.sql`). Las secciones son distintas, pero los archivos
  generados se tienen que REGENERAR después del merge (`generar_ddl.py` + `extraer_sql.py`), no resolver a mano.
- B-27: no hay ninguna lectura de beneficiarios en `src/main` además de `reemplazarBeneficiarios`. Una lectura futura
  tiene que filtrar `sustituido_en IS NULL` (el índice parcial la acompaña); nada lo fuerza.

- CU-71 no funciona con el rol real: no se recalcula ningún puntaje de reputación (H3.M2).
- **La corrección de CU-03 de la ronda 1 habilitó en producción la degradación de calificación (R6-01).** Antes era
  inalcanzable porque todo CU-03 fallaba. Ya está cerrada por la recalificación monotónica.
- El resto de las pruebas de estos 4 módulos sigue corriendo como dueño de la base (ver propuesta).

## Decisiones y ambigüedades

- **R-UIF-10 y CONTINUA**: `tg_ddd_pep` rechaza para un PEP cualquier tipo distinto de REFORZADA, también CONTINUA, que
  es más exigente. ¿Es intencional que un PEP no pueda pasar a diligencia CONTINUA? Confirmar con Pablo / cumplimiento.
  No se tocó.

- **B-27: criterio conservador por retención legal; confirmación de cumplimiento P-13 (Pablo).** La estructura de
  control anterior se conserva marcada `sustituido_en` (R-AUD-08, Ley 393, 10 años), no se borra. Una fila sustituida
  no se puede modificar (trigger). El titular no lee la tabla (sigue reservada a privilegiado y sistema).

- R6-01: criterio conservador (la autodeclaración nunca baja la calificación). Confirmación de cumplimiento pendiente
  (Pablo).
- R6-09: la diligencia terminada no se reetiqueta; se abre una REFORZADA nueva pendiente (91.4). Confirmar con
  cumplimiento que la REFORZADA abierta por autodeclaración siga el circuito normal de CU-02.
- Escribir la declaración propia como sistema: mismo criterio que `solicitud_ingreso` y la vía básica de CU-90. Confirmar
  con Pablo / cumplimiento.
- No se inventó un código de error de titularidad para CU-03 (R6-04).
- GRANT DELETE vs. rediseño sin DELETE, y `snapshot_reputacion` en `lectura_por_titular`: quedan para el dueño del esquema.
