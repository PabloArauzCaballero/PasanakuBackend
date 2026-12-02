# Informe REV-6 — revisión de EJEC-6 (RLS con el rol real: grupos, organizador, cumplimiento, transparencia)

> **SEXTA PASADA (21283921): APROBADO.** No queda nada Media o superior. R6-13 y R6-14 resueltos; 0 declaraciones perdidas en las carreras adversarias de la cuarta y la quinta pasada. Bajas abiertas, bloqueadas por decisión: R6-02 (parcial) y R6-04. Ver §Sexta pasada.
>
> Quinta pasada (bea1352d): CAMBIOS REQUERIDOS. R6-12 RESUELTO (0 declaraciones perdidas en 20 carreras). B-27 correcto en esquema y autorización, pero **R6-13 (MEDIA)**: dos re-declaraciones simultáneas fallan 4/20 con `ck_beneficiario_final_sustitucion`, porque `sustituido_en = now()` es la hora de inicio de la transacción. R6-14 (BAJA): la carrera x20 de EJEC-6 nunca ejercita «ambos escriben» (0/20). Ver §Quinta pasada.
>
> Cuarta pasada (e9ccdc69): CAMBIOS REQUERIDOS. R6-10 y R6-11 resueltos en lo que prueban, pero la serialización deja ver **R6-12 (MEDIA)**: CU-03 toma `ahora` antes del candado y, si pierde la carrera con CU-02, cierra la vigente con `vigente_hasta < vigente_desde` → 500 y declaración PEP perdida (11/20). Ver §Cuarta pasada.
>
> Tercera pasada (81660253): APROBADO CON OBSERVACIONES. R6-08 y R6-09 RESUELTOS. Abiertos solo Baja: R6-02 parcial, R6-04, R6-07 (bloqueados por decisión) y R6-10/R6-11 nuevas (Baja). Ver §Tercera pasada.
>
> Segunda vuelta (8476fa73): APROBADO CON OBSERVACIONES. Abiertos: Media 2 nuevas (R6-08, R6-09 preexistente) · Baja 3 (R6-02 parcial, R6-04, R6-07). Alta 0. Ver §Segunda vuelta al final.
>
> Primera vuelta (842a7b16): CAMBIOS REQUERIDOS — Bloqueante 0 · Alta 1 · Media 1 · Baja 5. Ítems: 6 PASS · 2 FAIL (1 y 8).

- Fecha: 2026-12-02 · Rama revisada: `claude/mvp-ejec6-rls-otros-servicios` @ `842a7b16` vs `origin/dev` · Rama del informe: `claude/mvp-rev6-rls`
- Método: **todo reproducido** en esta sesión, sin tomar nada del REPORTE de EJEC-6. PostgreSQL 16 local (`sql/aplicar.sql` de la
  rama, para `generateJooq`) + Testcontainers; rol real con `SET LOCAL ROLE svc_<servicio>`. Ataques y mutaciones escritos
  como pruebas **temporales** en el árbol local, ejecutados y **retirados** (no se commitean; su fuente queda en
  `evidencia/ataques-fuente/`). No se tocó código de producto.
- Peldaño de esta revisión: `TESTED` (integración con base real y rol real). No hay ejercicio por HTTP con servicio desplegado.

## Veredicto por ítem

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Arreglos «como sistema» (CU-75, CU-03): ataque cambiando id; autorización por recurso en código; ¿bypass o política? | **FAIL** (por R6-01; los ataques de cambio de id se rechazan) | `02-ataques-rol-real.txt`, `09-atq8-degradar-calificacion.txt` |
| 2 | Cada test nuevo falla sin el arreglo | **PASS** con observación (R6-03) | `03-sin-arreglo.txt`, `04-mutaciones-M1-M3.txt`, `05-mutacion-M2.txt` |
| 3 | Caminos «OK» con rol real (muestra ≥5) | **PASS** — 15 pruebas en 5 clases, 0 fallos | `01-…`, `06-…` |
| 4 | Control negativo «sin contexto ve 0 filas» | **PASS** — grupos (su prueba), cumplimiento y transparencia (ATQ-4, ATQ-7) | `06-…`, `02-…` |
| 5 | Diff vs alcance (no `plataforma/` ni `sql/`) | **PASS** | comando abajo |
| 6 | Regresión de los 4 módulos | **PASS** — 1134 pruebas, 0 fallos, spotless verde | `08-regresion-4-modulos.txt` |
| 7 | Propuesta de base con rol real | **PASS** con observaciones (R6-06) | `07-grant-delete-con-filas.txt` |
| 8 | Palabras del reporte vs evidencia | **FAIL** leve (R6-05) | ver R6-05 |

### Ítem 1 — ataques con el rol real

```text
$ ./gradlew -q :servicios:transparencia:integrationTest --tests "*CURev6AtaqueTest" :servicios:cumplimiento:integrationTest --tests "*CURev6AtaqueTest"
exit=0
CURev6AtaqueTest (cumplimiento) tests=4 failures=0 · CURev6AtaqueTest (transparencia) tests=3 failures=0
ATQ-1 · A (PARTICIPANTE) declara PEP con beneficiarios POR B: rechazado, B sin filas en las 4 tablas         PASS
ATQ-2 · tras la declaracion propia, el contexto vuelve a PARTICIPANTE                                          PASS  (stdout: app.rol tras CU-03 = PARTICIPANTE)
ATQ-3 · re-declarar con beneficiarios previos: permission denied for table beneficiario_final, sin estado parcial  PASS
ATQ-4 · sin contexto svc_cumplimiento ve 0 de declaracion_pep                                                  PASS  (stdout: sin contexto ve=0 ; titular PARTICIPANTE ve su propia declaracion=0)
ATQ-5 · A pone a B como titular en el cuerpo y apunta a la foto de B: AP-CU75-04, 0 certificados              PASS
ATQ-6 · A apunta a la foto de B: AP-CU75-01; luego emite la suya y el contenido es el de SU foto              PASS  (stdout: contenido certificado de A = {puntaje=410.00})
ATQ-7 · snapshot_reputacion con svc_transparencia: sin contexto=0, titular=0, sistema=1                       PASS  (causa raíz confirmada)
```

```text
$ ./gradlew -q :servicios:cumplimiento:integrationTest --tests "*CURev6DegradaTest"
exit=0   CURev6DegradaTest tests=1 failures=0
ATQ-8 · calificacion ALTO puesta por un analista: la persona declara 'no PEP' con svc_cumplimiento y la reemplaza
REV6 ATQ-8 vigente ANTES=ALTO/<analista>/auto=false DESPUES=BAJO/SIMPLIFICADA/-/auto=true/rev=12
```

Conclusiones:
- **Cambiar un id no abre la foto ni la declaración de otra persona** (ATQ-1, ATQ-5, ATQ-6). En CU-75 el titular sale de la
  sesión (`CU75EmitirCertificado.java:82-87`, R-SEG-03) y el repositorio filtra `WHERE id = ? AND usuario_id = ?`
  (`SnapshotRepositorio.java:69`). En CU-03 la elevación depende de `propia` (`CU03DeclararPep.java:113-118`) y la web exige
  titularidad (`AdhesionController.soloElPropio:97`, prueba HTTP `AmbitoDeLaPersonaWebTest`).
- **Pero escribir como sistema le dio a la persona un poder que la política le negaba**: reemplazar su calificación de
  riesgo vigente (ATQ-8 → R6-01).
- ¿Bypass o política? CU-03: escribir como sistema lo que la persona declara es el patrón nativo (`solicitud_ingreso`,
  `CU90HabilitacionBasica`), aceptable **si** se acota a la declaración y beneficiarios. CU-75: el esquema ya tiene el
  mecanismo correcto (`lectura_por_titular`, `sql/40_reglas/restricciones.sql:1627`) → R6-02.

### Ítem 2 — ¿las pruebas detectan la ausencia del arreglo?

```text
# 3 archivos de producto revertidos a origin/dev
CUTransparenciaRolRealTest tests=4 failures=1   certificadoConElRolReal: ErrorDeNegocio: No hay una foto de reputacion de la cual emitir.
CUCumplimientoRolRealTest  tests=4 failures=2   declararPep / declararNoPep: insert into declaracion_pep … row-level security
# M1: SnapshotRepositorio sin "AND usuario_id = ?"      → fotoAjenaConElRolReal FAIL ("Expecting code to raise a throwable": el atacante EMITIÓ certificado sobre la foto ajena) + ATQ-6 FAIL
# M3: DeclaracionPepRepositorio de dev (DELETE siempre) → declararPep y declararNoPep FAIL: permission denied for table beneficiario_final
# M2: CU03 con "boolean propia = true;"                 → declararPorOtraPersonaSeRechazaConElRolReal FAIL + ATQ-1 FAIL
```

Las 3 positivas fallan sin el arreglo. Las 2 negativas **pasan sin el arreglo** (antes todo se rechazaba), pero **sí detectan
las mutaciones peligrosas** M1 y M2: son guardas válidas de la elevación. Observación en R6-03.

### Ítem 3 y 4 — caminos OK y control negativo (head 842a7b16)

```text
CU68CicloRolRealTest 2/0 · CU69CicloRolRealTest 3/0 (incluye "SIN contexto … oculta los participantes") · CU90CicloRolRealTest 2/0
CUTransparenciaRolRealTest 4/0 · CUCumplimientoRolRealTest 4/0
pg_roles: svc_grupos|svc_organizador|svc_cumplimiento|svc_transparencia rolbypassrls=f rolsuper=f ; tablas con FORCE RLS: cumplimiento 21, grupos 3, organizador 2, transparencia 5 (=31, coincide con el REPORTE)
```

### Ítem 5 — alcance

```text
$ git diff --name-only origin/dev...842a7b16 | grep -cE '^(plataforma|sql)/'
0
$ git diff --name-only origin/dev...842a7b16 | sed 's#/.*##' | sort | uniq -c
     13 docs
      8 servicios
```

### Ítem 6 — regresión

```text
$ ./gradlew --continue :servicios:{grupos,organizador,cumplimiento,transparencia}:{spotlessCheck,test,integrationTest}
BUILD SUCCESSFUL in 2m 14s   exit=0
grupos 125/0 · 342/0 · organizador 15/0 · 120/0 · cumplimiento 16/0 · 338/0 · transparencia 27/0 · 151/0
```

### Ítem 7 — propuesta de base con rol real

Sirve: es el patrón que ya funciona en las clases nuevas, `SET LOCAL ROLE` muere con la transacción, y la migración por
módulo con clasificación de cada rojo es correcta. Verifiqué además el GRANT DELETE propuesto **con filas** (el de EJEC-6
corrió sobre tablas vacías, caso D2 «débil» que ellos mismos declaran):

```text
GRANT DELETE … TO svc_cumplimiento; sesión PARTICIPANTE de A → DELETE ajeno 0 · DELETE propio 0 · DELETE sin filtro 0
rol de sistema → DELETE … WHERE usuario_id = A → DELETE 1 ; queda la fila de B (1) ; tras ROLLBACK grants_delete = 0
```

Con el GRANT la política sigue acotando; bajo sistema, el único límite es el `WHERE usuario_id = ?` del repositorio.
Riesgos y faltantes en R6-06.

## Hallazgos

### R6-01 · ALTA · CU-03 como sistema deja que la persona baje su propia calificación de riesgo
- **Dónde:** `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/aplicacion/CU03DeclararPep.java:113-118`
  (elevación de **todo** `registrar`) y `:135-146` (`cerrarVigente` + `calificar` incondicional).
- **Qué:** la política de `calificacion_riesgo_cliente` reserva la escritura a sistema/privilegiado. Al envolver en
  `comoSistema` también la recalificación, una persona PARTICIPANTE cierra la calificación vigente que dejó un analista
  (CU-02: ALTO, `calificado_por` = analista) y abre una nueva BAJO / SIMPLIFICADA, automática, con revisión a 12 meses, con
  solo declararse «no PEP» (`POST /cumplimiento/usuarios/{propio}/pep`). La lógica existía en `dev`, pero con el rol real
  era inalcanzable (todo CU-03 fallaba); este cambio la **habilita en producción**. Regla 90.1.2 / 91.4 / LFT-UIF.
- **Reproducción:** `evidencia/09-atq8-degradar-calificacion.txt` (fuente en `ataques-fuente/CURev6DegradaTest.java.txt`):
  `ANTES=ALTO/<analista>/auto=false DESPUES=BAJO/SIMPLIFICADA/-/auto=true/rev=12`.
- **Corrección sugerida:** (a) elevar solo `declaraciones.declarar` + `reemplazarBeneficiarios`; (b) la recalificación por
  declaración nunca baja el nivel ni el `nivel_dd_requerido` vigentes (máximo entre el vigente y el que resulta de la
  declaración) — o se delega a un consumidor de sistema de `cumplimiento.pep_declarado`; (c) sumar ATQ-8 como prueba
  permanente con rol real. **Decisión de negocio de cumplimiento (Pablo)** si una auto-declaración puede alguna vez bajar
  el riesgo; mientras tanto, monotónica.

### R6-02 · MEDIA · CU-75 saltea la RLS en código cuando el esquema tiene el mecanismo nativo
- **Dónde:** `servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/SnapshotRepositorio.java:58-72`;
  mecanismo existente `sql/40_reglas/restricciones.sql:1591` (`visibles_por_titular`) y `:1627` (`lectura_por_titular`:
  el titular lee lo suyo, escribe solo el sistema), con precedentes documentados (`orden_retiro`, `solicitud_organizador`,
  `asignacion_rol`; `certificado_reputacion` ya es visible por titular).
- **Qué:** hoy el único control de que A no lea la foto de B es el `AND usuario_id = ?` de un método **público** que recibe
  `usuarioId` por parámetro. La mutación M1 prueba que, si ese filtro se pierde, A emite un certificado sobre la foto de B
  (`04-mutaciones-M1-M3.txt`). No es explotable hoy (único llamador pasa `ctx.usuarioId()`); EJEC-6 lo declara como riesgo.
- **Corrección sugerida:** en la fuente de verdad del esquema, agregar `snapshot_reputacion` a `lectura_por_titular`,
  aplicar, verificar deriva, y quitar el `comoSistema` de `disponiblesDelTitular` (o que el método tome el
  `ContextoSesion`, no un `UUID` suelto). Fuera del alcance de EJEC-6 (`sql/`): requiere trabajo de esquema.

### R6-03 · BAJA · Las pruebas negativas nuevas no distinguen «antes» de «después» y el reporte no lo dice
- `CUTransparenciaRolRealTest.fotoAjenaConElRolReal` y `CUCumplimientoRolRealTest.declararPorOtraPersonaSeRechazaConElRolReal`
  pasan con el código de `dev` (`03-sin-arreglo.txt`). Sí detectan M1 y M2 (`04`, `05`), lo que el REPORTE no demuestra.
  Sugerencia: anotar en el reporte que su validez se probó por mutación.
- `declararPorOtraPersona…` afirma `DataAccessException` con «row-level security policy»: el rechazo en el caso de uso es un
  42501 (500), no un error de negocio (ver R6-04).

### R6-04 · BAJA · CU-03 no valida titularidad en el caso de uso: la frena la web y, debajo, la RLS con un 500
- `CU03DeclararPep.java:113-118`: si `usuarioId != ctx.usuarioId()` corre con la sesión y la política devuelve 42501. Por
  HTTP está cubierto (`soloElPropio:97` + `AmbitoDeLaPersonaWebTest`). Otro punto de entrada (consumidor, otro controlador)
  recibiría 500. Sugerencia: rechazar en el caso de uso a un no privilegiado que declara por otro, con error de contrato.

### R6-05 · BAJA · Palabras y referencias del REPORTE/propuesta más fuertes o inexactas
- «**CORREGIDO**» en negrita para H3.M1/M3/M4 con peldaño `TESTED` (regla 30: decir «los tests dirigidos pasan»).
- H5.M2 («Reporte, push y aviso») en COMPLETADO con resultado «hecho», sin salida de comando (regla 40 §2).
- Plan de dos capas H→M (regla 20 §2 exige tres); el propio reporte lo admite como desvío.
- La propuesta cita `ReglasDeGobiernoConRolRealTest (#555)`: no existe; se renombró a `CU08StepUpConRolRealTest`
  (`docs/trabajo/2026-11-30-gu-b-stepup-rls/REPORTE.md:34`).
- «Regresión verde» es correcto (reproducido), pero la corrida 1 de EJEC-6 terminó en `BUILD FAILED` y solo transparencia
  se re-corrió; la afirmación global quedaba sin una corrida única en verde. Esta revisión la aporta (`08-…`).
- Se omite que el arreglo de CU-03 habilita R6-01.

### R6-06 · BAJA · Propuesta de base: faltantes
1. El control negativo debería afirmar también que el rol **no** es dueño ni `BYPASSRLS` (`pg_roles.rolbypassrls = f`,
   `current_user`), no solo «0 filas».
2. La guardia ArchUnit sobre `transaccion.execute` es frágil con lambdas; alternativa: que la base exponga solo
   `comoServicio` y `fixtura(...)` y deje `transaccion` privado.
3. No cubre los caminos con token `SERVICIO_*` ni consumidores de eventos, que son los que más fácil quedan sin contexto.
4. Ninguna prueba ataca el **exceso** de una elevación (tipo ATQ-8): pedir, por cada `comoSistema`, una prueba que muestre
   qué NO puede cambiar el actor.

### R6-07 · BAJA · Salto del DELETE por `fetchExists`: check-then-act y 500 al re-declarar
- `DeclaracionPepRepositorio.java:52-59`. Re-declarar con beneficiarios previos responde 500 (BLOQUEADO declarado, ATQ-3
  lo reproduce sin estado parcial). Además, dos primeras declaraciones concurrentes pueden dejar dos fotos de beneficiarios
  (no hay bloqueo ni unicidad). Mismo arreglo de fondo: GRANT DELETE (validado con filas en `07-…`) o vigencia de la foto.

## No cubierto
- Nada por HTTP con servicio desplegado y token real.
- Caminos de operador (BACKOFFICE/CUMPLIMIENTO) con el rol real, salvo los de las pruebas de EJEC-6.
- CU-71 y la re-declaración de CU-03 siguen BLOQUEADO (GRANT DELETE en el esquema): confirmé el fallo, no la corrección.
- Concurrencia de R6-07: razonada, no ejercitada.

---

## Segunda vuelta — `8476fa73` (código en `1b985bda`), 2026-12-02

Alcance: solo lo cambiado desde `842a7b16` y los hallazgos R6-01..07. Diff: 7 archivos de `servicios/` (CU03DeclararPep,
SnapshotRepositorio, CU75EmitirCertificado y 4 pruebas) + docs; 0 archivos en `plataforma/` y `sql/`. Todo reproducido con
PostgreSQL 16 real y `SET LOCAL ROLE svc_*`; pruebas temporales retiradas (fuente en `ataques-fuente/CURev6SegundaTest.java.txt`).

### Estado de cada hallazgo

| Hallazgo | Veredicto | Evidencia |
|---|---|---|
| R6-01 (Alta) | **RESUELTO.** Recalificación monotónica: nivel y `nivel_dd_requerido` = máximo(vigente, declarado); si no sube, la vigente del analista queda intacta; la diligencia no baja (CONTINUA > REFORZADA respetado). Enums `NivelRiesgo`/`NivelDeDiligencia` coinciden con los CHECK de la base y su orden es el correcto. ATQ-8 permanente: **rojo con el CU03 de 842a7b16** (`but was: "BAJO/SIMPLIFICADA/-"`), verde ahora. Caminos nuevos para bajar: ninguno encontrado (ATQ-9 secuencia PEP→noPep→noPep: sigue `ALTO/REFORZADA`; ATQ-10 beneficiario PEP y re-declarar sin él: 500 por el GRANT ya bloqueado, la calificación sigue ALTO). Queda la confirmación de negocio (Pablo). | `10`, `11` |
| R6-02 (Media) | **PARCIAL → baja a BAJA.** `disponiblesDelTitular` recibe la `ContextoSesion`; la prueba de repositorio con rol real mata M1 (`Expecting an empty Optional but was containing value`). La justificación del BLOQUEO es correcta en el fondo (la política actual no deja leer al titular y cambiarla toca `sql/`, fuera del alcance dado a EJEC-6), pero **apunta al lugar equivocado**: `sql/40_reglas/restricciones.sql` dice «GENERADO desde docs/Restricciones.md por scripts/extraer_sql.py — No edite este archivo a mano». El cambio va en `docs/Restricciones.md` + regenerar (regla 97.1). Simulé la política nativa en transacción revertida: titular ve propia 1 / ajena 0 / visibles 1 aun sin filtro, y UPDATE e INSERT propios se rechazan por RLS → el arreglo de fondo funciona. | `12`, `13` |
| R6-03 / ítem 3 | **RESUELTO.** Las negativas ahora fallan sin el arreglo: con CU03/repositorio de `dev`, `A declara lo suyo pero NO … POR otra persona` FAIL (42501 en su primera parte); sin el `comoSistema` de SnapshotRepositorio, `A emite sobre SU foto…` FAIL; y siguen matando M1. | `11`, `12` |
| R6-04 (Baja) | ABIERTO, BLOQUEADO (DECISION_REQUIRED: código de error de titularidad en el contrato). Aceptable. | REPORTE EJEC-6 |
| R6-05 (Baja) | **RESUELTO.** Sin «CORREGIDO»; push con salida; referencia a `CU08StepUpConRolRealTest` corregida. | REPORTE/propuesta de 8476fa73 |
| R6-06 (Baja) | **RESUELTO.** `CU69CicloRolRealTest` afirma `svc_grupos/super=false/bypassrls=false`; la propuesta suma `transaccion` privado, prueba de exceso por `comoSistema` y declara el faltante `SERVICIO_*`. | regresión `14` |
| R6-07 (Baja) | ABIERTO, BLOQUEADO (GRANT DELETE; validado con filas en `07`). | `10` (ATQ-10) |

### Hallazgos nuevos

#### R6-08 · MEDIA · Subir la calificación reprograma la próxima revisión del analista más lejos
- **Dónde:** `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/aplicacion/CU03DeclararPep.java:178-193`
  (`Math.min` sobre la **periodicidad**, pero `CalificacionRiesgoRepositorio.calificar` fija `proxima_revision =
  ahora + meses`). El comentario de `:178` afirma «subir el riesgo no puede alejar la proxima revision», y el código la aleja.
- **Reproducción (ATQ-11, `10`):** `antes=MEDIO/AMPLIADA/rev=6/proxima=2026-12-10/analista=true | despues=ALTO/REFORZADA/rev=6/proxima=2027-06-02/analista=false`.
  Una revisión que vencía en 8 días pasa a 6 meses por una autodeclaración.
- **Corrección sugerida:** `proxima_revision = min(vigente.proxima_revision, ahora + meses)` (que `calificar` acepte la
  fecha, o conservar la de la vigente), y una prueba con rol real como ATQ-11 que afirme la fecha.

#### R6-09 · MEDIA (preexistente, ahora alcanzable con el rol real) · Quien tiene una diligencia COMPLETA de un revisor no puede declararse PEP
- **Dónde:** `CU03DeclararPep.java:204` → `DiligenciaRepositorio.elevarTipo:65-69`, que hace `UPDATE … SET tipo = 'REFORZADA'
  WHERE usuario_id = ?` sobre **todas** las diligencias de la persona (sin filtrar la vigente ni el estado). El trigger
  `tg_ddd_pep` (R-UIF-10) rechaza una REFORZADA COMPLETA sin segunda revisión. La misma llamada existe en `dev`
  (`CU03DeclararPep.java:133`): no la introdujo EJEC-6, pero antes CU-03 no corría con el rol real.
- **Reproducción (ATQ-12, `10`):** `declarar PEP -> DataAccessException … update "cumplimiento"."debida_diligencia" set tipo = ? …
  ERROR: R-UIF-10: falta segunda revisión independiente | diligencias=AMPLIADA:COMPLETA:segunda=false`. Responde 500 y
  **la declaración PEP no queda registrada**, que es lo peor para cumplimiento. Con dos revisores, en cambio, la etiqueta pasaría a
  REFORZADA sin la revisión reforzada (no ejercitado).
- **Corrección sugerida:** si la diligencia vigente está COMPLETA y es menor que REFORZADA, abrir una REFORZADA `EN_PROCESO`
  nueva en vez de cambiar la etiqueta; y que `elevarTipo` filtre la fila vigente. Prueba con rol real como ATQ-12.

### Regresión (servicios/ = 8476fa73)

```text
$ ./gradlew --continue :servicios:{grupos,organizador,cumplimiento,transparencia}:{spotlessCheck,test,integrationTest}
BUILD SUCCESSFUL in 2m 30s   exit=0
grupos 125/0 · 342/0 · organizador 15/0 · 120/0 · cumplimiento 16/0 · 340/0 · transparencia 27/0 · 152/0
```

### No cubierto (segunda vuelta)
- R6-09 con diligencia de dos revisores (cambio de etiqueta sin revisión reforzada): razonado, no ejercitado.
- Concurrencia entre `vigenteDe` y `cerrarVigente` en la recalificación (lectura y luego escritura sin bloqueo; el EXCLUDE
  impide dos vigentes, pero no se ejercitó la carrera con CU-02).
- Nada por HTTP desplegado.

---

## Tercera pasada — `81660253`, 2026-12-02

Alcance: solo el cambio desde `8476fa73` (`CU03DeclararPep`, `CalificacionRiesgoRepositorio`, `DiligenciaRepositorio`,
`CUCumplimientoRolRealTest`) + docs. Reproducido con PostgreSQL 16 real y `SET LOCAL ROLE svc_cumplimiento`; pruebas
temporales retiradas (fuente en `ataques-fuente/CURev6TerceraTest.java.txt`).

| Hallazgo | Veredicto | Evidencia |
|---|---|---|
| R6-08 (Media) | **RESUELTO.** `proxima_revision = min(vigente.proxima_revision, ahora + meses)` (nueva sobrecarga de `calificar`, la vieja conserva su semántica). ATQ-11 permanente: **rojo con el CU03 de 8476fa73** (`expected: 2026-12-10 but was: 2027-06-02`), verde ahora. | `16`, `15` |
| R6-09 (Media) | **RESUELTO.** Diligencia menor que REFORZADA y terminada → REFORZADA nueva `EN_PROCESO`; en curso → `elevarTipoDe` solo sobre esa fila. ATQ-12 permanente: **rojo con el CU03 de 8476fa73** (`update … set tipo = ? where usuario_id = … R-UIF-10: falta segunda revisión`), verde ahora con la declaración registrada. | `16`, `15` |

### Búsqueda de caminos nuevos

```text
ATQ-13 · vieja ESTANDAR EN_PROCESO + nueva AMPLIADA COMPLETA → declarar PEP:
  diligencias = ESTANDAR:EN_PROCESO,AMPLIADA:COMPLETA,REFORZADA:EN_PROCESO   (elevarTipoDe no tocó la vieja)
  completar la vieja ESTANDAR (analista, un revisor) -> ERROR: R-UIF-10: un PEP exige debida diligencia REFORZADA
ATQ-14 · debido proceso de la REFORZADA nueva (analista, app.rol=CUMPLIMIENTO):
  un revisor -> ERROR: R-UIF-10: falta segunda revisión independiente
  mismo revisor dos veces -> ERROR: R-UIF-10: falta segunda revisión independiente
  dos revisores distintos -> REFORZADA:COMPLETA
ATQ-15 · carrera real (2 hilos, 2 conexiones) · 2 declaraciones PEP simultáneas de la misma persona sobre BAJO de analista, x10:
  10/10: una OK y la otra ERR(conflicting key value violates exclusion constraint "ex_calificacion_vigente")
  10/10: vigentes=1 ALTO/REFORZADA reforzadas=1
```

- `elevarTipoDe` no abre camino: actúa sobre una fila por id; con dos diligencias abiertas, la que queda atrás **no puede
  completarse** por debajo de REFORZADA (el trigger lo impide, ATQ-13). La REFORZADA nueva **no queda completa sola**: exige dos
  revisores distintos (ATQ-14, regla 91.4).
- Concurrencia `vigenteDe`/`cerrarVigente`: el EXCLUDE `ex_calificacion_vigente` sostiene «una vigente» y no hubo ni doble
  vigente ni doble REFORZADA en 10 carreras reales. Ver R6-10 por la forma del error.

### Hallazgos nuevos (Baja)

#### R6-10 · BAJA · La carrera de dos declaraciones simultáneas responde 500 en vez de un error de contrato
- `CU03DeclararPep.java` (`recalificarSinBajar`: `vigenteDe` y luego `cerrarVigente` + `calificar`, sin bloqueo). El perdedor
  recibe la violación de `ex_calificacion_vigente` (ATQ-15) → 500. No hay corrupción, porque la base decide. Además, por
  razonamiento y **sin ejercitar**: si un analista (CU-02) escribe ALTO/CONTINUA entre la lectura y la escritura de CU-03, el
  `cerrarVigente` de CU-03 cerraría la del analista y abriría ALTO/REFORZADA con datos leídos antes. Una bajada de
  `nivel_dd_requerido` en una ventana de milisegundos.
- Corrección sugerida: `SELECT … FOR UPDATE` de la vigente en `vigenteDe` dentro de la recalificación, y traducir la
  violación del EXCLUDE a un error de negocio reintentable (409).

#### R6-11 · BAJA (fuera del cambio) · CU-02 sigue con `elevarTipo` sobre todas las diligencias
- `DiligenciaRepositorio.elevarTipo` (sin filtro de fila) sigue en uso en CU-02. Una persona PEP con una diligencia vieja
  COMPLETA de un revisor haría fallar con 500 la elevación del analista (mismo mecanismo que R6-09). No ejercitado; CU-02 está
  fuera de este alcance. Además quedan diligencias abiertas «huérfanas» como la ESTANDAR de ATQ-13, que nadie puede cerrar.

### Regresión de cumplimiento (servicios/ = 81660253)

```text
$ ./gradlew --continue :servicios:cumplimiento:{spotlessCheck,test,integrationTest}
BUILD SUCCESSFUL in 58s   exit=0
cumplimiento:test: tests=16 failures=0 errors=0 skipped=0
cumplimiento:integrationTest: tests=342 failures=0 errors=0 skipped=0
```

No cubierto (tercera pasada): la carrera con CU-02 (R6-10, razonada); R6-11; los otros 3 módulos no se re-corrieron porque
el cambio solo toca cumplimiento (su última regresión en verde es la de la segunda vuelta, `14`).

---

## Cuarta pasada — `e9ccdc69`, 2026-12-02

Alcance: el cambio desde `81660253` (`CU02ElevarDiligencia`, `CU03DeclararPep`, `CalificacionRiesgoRepositorio`,
`DiligenciaRepositorio`, nueva `CU03ConcurrenciaRolRealTest`). Rol real `svc_cumplimiento`, PostgreSQL 16, hilos y
conexiones reales. Prueba temporal retirada (fuente en `ataques-fuente/CURev6CuartaTest.java.txt`).

| Ítem | Veredicto | Evidencia |
|---|---|---|
| Privilegios que necesita `vigenteParaCambiar` | **PASS.** `svc_cumplimiento` tiene `INSERT,SELECT,UPDATE` sobre `calificacion_riesgo_cliente` (FOR UPDATE exige UPDATE) y EXECUTE sobre `pg_advisory_xact_lock(bigint)` y `hashtextextended(text,bigint)`. | `21` |
| R6-10, carrera CU-03×CU-03 | **PASS.** `dosDeclaracionesSimultaneas` falla con los archivos de 81660253 (`IntegrityConstraintViolationException … insert into calificacion_riesgo_cliente`) y pasa con e9ccdc69. | `20`, `21` |
| R6-11, CU-02 sin reetiquetar | **PASS.** `elevarTipo` eliminado (0 usos); `elevarConDiligenciaViejaDeUnRevisor` falla con 81660253 (`update … where usuario_id … R-UIF-10`) y pasa ahora; la vieja queda `AMPLIADA:COMPLETA:dos=false`. | `20`, `21` |
| Carrera CU-02×CU-03 de EJEC-6 | **FAIL como prueba: no ejercita nada.** Usa una declaración «no PEP» sobre una vigente BAJO/SIMPLIFICADA: el máximo da lo mismo que la vigente y CU-03 **no escribe** la calificación. Por eso pasa con o sin el arreglo, **y oculta R6-12**. | código de la prueba |
| Regresión de cumplimiento | **PASS.** `spotlessCheck` + 16/0 + 345/0. | `21` |

### Carrera adversaria (ATQ-16): CU-02 sube a MEDIO/CONTINUA con dos revisores mientras la persona se declara PEP, x20

```text
SIN el arreglo (81660253): 20/20 una de las dos falla con 500 por el EXCLUDE
  15× CU-02=ERR(exclusion constraint "ex_calificacion_vigente") | CU-03=OK  -> ALTO/REFORZADA   (el analista pierde su elevación)
   5× CU-02=OK | CU-03=ERR(exclusion constraint …)                         -> MEDIO/CONTINUA   (la declaración PEP se pierde)
   violaciones (dd final < CONTINUA con CU-02 OK) = 0
CON el arreglo (e9ccdc69):
   9× CU-02=OK | CU-03=OK  -> ALTO/CONTINUA, diligencias=CONTINUA:COMPLETA   ← correcto: serializado, nada baja
  11× CU-02=OK | CU-03=ERR(PSQLException: ERROR: range lower bound must be less than or equal to range upper bound) -> MEDIO/CONTINUA
   violaciones = 0
```

La serialización funciona: nunca baja la diligencia requerida y el analista ya no pierde su elevación. Pero CU-03 sigue
fallando en 11 de 20 carreras, ahora por otra causa.

### R6-12 · MEDIA · CU-03 toma `ahora` antes del candado: al llegar segundo, cierra la vigente con un fin anterior a su inicio
- **Dónde:** `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/aplicacion/CU03DeclararPep.java:108`
  (`ahora = reloj.ahora()`, al entrar) → `:172` (`vigenteParaCambiar`, espera el candado) → `:194`
  (`cerrarVigente(dsl, usuarioId, ahora)`). CU-02 abrió la vigente con `vigente_desde` = **su** `ahora`, posterior. El
  `vigente_hasta` de CU-03 queda antes del `vigente_desde`, y `tstzrange(vigente_desde, vigente_hasta)` del EXCLUDE
  `ex_calificacion_vigente` (`sql/40_reglas/restricciones.sql:1358-1361`) lo rechaza. Resultado: 500 y **la declaración PEP
  no se registra**. El mismo patrón existe en `CU02ElevarDiligencia.java:83` → `:91` → `:139`, con una ventana menor
  porque CU-02 toma el candado enseguida.
- **Reproducción:** `evidencia/19-r4-carrera-adversaria-CON-arreglo.txt` (11/20).
- **Por qué no lo vio EJEC-6:** su carrera CU-02×CU-03 no hace escribir a CU-03, y en su carrera CU-03×CU-03 la segunda
  declaración no sube nada.
- **Corrección sugerida:** tomar el instante **después** del candado (o usar `max(ahora, vigente.vigenteDesde)` al cerrar y
  abrir), en CU-03 y CU-02. Volver permanente una carrera como ATQ-16, que haga escribir a los dos y afirme «ninguno falla»
  además de «nada baja».

No cubierto (cuarta pasada): la carrera CU-02×CU-02. No se re-corrieron los otros 3 módulos porque el cambio solo toca
cumplimiento.

---

## Quinta pasada — `bea1352d` (B-27 en `2c178c93`, R6-12 en `bea1352d`), 2026-12-02

Alcance: el cambio desde `e9ccdc69`. Por primera vez la rama toca el esquema (`docs/Restricciones.md`,
`scripts/generar_ddl.py`, `sql/`) por B-27. Rol real `svc_cumplimiento`, PostgreSQL 16, hilos y conexiones reales.
Pruebas temporales retiradas (fuente en `ataques-fuente/CURev6QuintaTest.java.txt` y `CURev6CuartaTest.java.txt`).

| Ítem | Veredicto | Evidencia |
|---|---|---|
| Esquema: fuente única y deriva | **PASS.** `generar_ddl.py` + `extraer_sql.py` sobre bea1352d → `git diff bea1352d -- sql` vacío. `aplicar.sql` ×2 sobre la base existente: exit 0 / 0. Columna, índice parcial y trigger presentes. `svc_cumplimiento` sin DELETE (`INSERT,SELECT,UPDATE`). | `25` |
| R6-12 · pruebas deterministas | **PASS.** Las 2 pruebas de intercalado fallan con CU02/CU03/CalificacionRiesgoRepositorio de `2c178c93` (`DataException … update calificacion_riesgo_cliente`) y pasan con bea1352d. | `23`, `25` |
| R6-12 · mi carrera adversaria ATQ-16 ×20 | **PASS.** 20/20 `CU-02=OK \| CU-03=OK -> ALTO/CONTINUA`: **0 declaraciones perdidas**, 0 bajadas, 0 fallas. | `22` |
| R6-12 · carrera ×20 de EJEC-6 como guarda | **FAIL como guarda (R6-14).** Pasa también **sin** el arreglo: `ambos escribieron=0 rechazo de negocio (R-UIF-10)=20`, tanto con 2c178c93 como con bea1352d. No cubre el orden «ambos escriben». | `23`, `25` |
| B-27 · pruebas de EJEC-6 | **PASS.** `CU03BeneficiariosRolRealTest`: 4/5 rojo con el repositorio de e9ccdc69 (`delete … permission denied`), 5/5 ahora. | `24`, `25` |
| B-27 · ¿leer un beneficiario ajeno? | **No.** A (PARTICIPANTE) ve 0 filas de B. El titular tampoco ve las suyas: la política es solo sistema/privilegiado, sin cambios. A no edita la vigente de B (UPDATE 0 filas). | `22` (ATQ-18) |
| B-27 · ¿mutar una fila sustituida? | **No.** Como **sistema**: `UPDATE documento` y `UPDATE sustituido_en = NULL` → `R-AUD-08: un beneficiario final sustituido no se modifica`; `DELETE` → `permission denied`. | `22` (ATQ-18) |
| B-27 · re-declaraciones concurrentes | **FAIL (R6-13).** | `22` (ATQ-17) |
| Regresión de cumplimiento | **PASS.** spotless + 16/0 + 352/0. | `25` |

### R6-13 · MEDIA · `sustituido_en = now()` usa la hora de INICIO de la transacción: la re-declaración que espera el candado viola el CHECK
- **Dónde:** `servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/infraestructura/DeclaracionPepRepositorio.java:50-56`
  (candado consultivo, y luego `sustituido_en = DSL.currentOffsetDateTime()`, que es `now()`, fijo al comienzo de la
  transacción) contra `registrado_en DEFAULT now()` (`sql/10_tablas/12_cumplimiento_asfi/beneficiario_final.sql:13`) y
  `ck_beneficiario_final_sustitucion` (`sql/40_reglas/restricciones.sql:303-305`, `sustituido_en >= registrado_en`).
  Si dos re-declaraciones de la misma persona compiten y la que **empezó antes** toma el candado **después**, marca las filas
  de la otra con un `sustituido_en` anterior a su `registrado_en`.
- **Reproducción (ATQ-17, `22`):** 4 de 20 carreras → `ERR(new row for relation "beneficiario_final" violates check constraint
  "ck_beneficiario_final_sustitucion")`. Resultado: 500 y **la declaración PEP de esa petición se pierde**. La foto vigente
  queda única (1) en las 20, así que no hay corrupción: solo la petición perdida. Es el mismo tipo de defecto que R6-12.
- **Corrección sugerida:** `sustituido_en = GREATEST(clock_timestamp(), registrado_en)` en el UPDATE, o `clock_timestamp()`
  tanto en `sustituido_en` como en el `registrado_en` que inserta el repositorio. Volver permanente una carrera como ATQ-17
  que afirme «ninguna falla».

### R6-14 · BAJA · La carrera ×20 «ambos escriben» de EJEC-6 nunca hace escribir a los dos
- **Dónde:** `servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/CU03ConcurrenciaRolRealTest.java:268-305`.
  El helper `elevacion(...)` (`:76`) crea dos usuarios de fixtura **dentro** del hilo de CU-02, después de la barrera. Eso lo
  retrasa siempre, y CU-03 gana las 20 veces (`ambos escribieron=0`). La aserción final
  (`ambosEscribieron + rechazosDeNegocio == 20`) no exige que el orden «ambos escriben» ocurra al menos una vez.
- **Impacto:** R6-12 queda cubierto por las 2 pruebas deterministas (rojas sin arreglo), pero el nombre y el comentario de
  esta carrera prometen una cobertura que no tiene.
- **Corrección sugerida:** armar las entradas **antes** de la barrera y exigir `ambosEscribieron > 0`, o forzar el orden con
  un candado tomado desde la prueba.

### Observaciones (sin severidad)
- `sql/15_infra/columnas_agregadas.sql` agrega `COMMENT … sustituido_en IS 'NULL'`. Es el mismo patrón del generador que
  ya existía (2 de 11 comentarios del archivo), y lo pisa `60_semillas/24-metadata-comentarios.sql`.
- La fila **vigente** de `beneficiario_final` sigue siendo editable por el sistema (el trigger protege solo las sustituidas).
  Ningún camino del código la edita hoy.
- Pregunta abierta de EJEC-6 sobre `tg_ddd_pep`, que exige exactamente REFORZADA: no la evalué. Es una decisión de negocio, y
  la carrera de EJEC-6 la usa como «rechazo de negocio».

No cubierto (quinta pasada): los otros 3 módulos, porque el cambio de código solo toca cumplimiento, aunque el esquema
regenerado se aplicó completo. La carrera CU-02×CU-02.

---

## Sexta pasada — `21283921`, 2026-12-02

Alcance: el cambio desde `bea1352d` (`DeclaracionPepRepositorio` y `CU03ConcurrenciaRolRealTest`). Rol real
`svc_cumplimiento`, PostgreSQL 16, esquema aplicado (exit 0), hilos y conexiones reales.

| Ítem | Veredicto | Evidencia |
|---|---|---|
| R6-13 | **RESUELTO.** `sustituido_en = GREATEST(clock_timestamp(), registrado_en)`, después del candado (`DeclaracionPepRepositorio.java:50-60`). Mi ATQ-17 ×20 (roja 4/20 en la quinta pasada): **0 fallas**, foto vigente única en las 20. Las 2 pruebas nuevas de EJEC-6 (intercalado determinista y carrera ×20) fallan con el repositorio de bea1352d (`IntegrityConstraintViolationException … update beneficiario_final`) y pasan ahora. | `26`, `27`, `22` |
| R6-14 | **RESUELTO.** La carrera de EJEC-6 ahora da `ambos escribieron=20 rechazo de negocio (R-UIF-10)=0`: ejercita el orden «ambos escriben». | `26` |
| Mi carrera adversaria de la cuarta pasada (ATQ-16 ×20) | **PASS.** 20/20 `CU-02=OK \| CU-03=OK -> ALTO/CONTINUA`, `violaciones=0`, **0 declaraciones perdidas**. | `26` |
| ATQ-18 (ajeno / sustituida) | **PASS** de nuevo: A ve 0 filas de B; como sistema, una fila sustituida no se edita ni se revive (R-AUD-08), y el borrado da `permission denied`. | `26` |
| Barrido «instantes de transacciones distintas» | **PASS, por lectura.** En los caminos de CU-02 y CU-03, las únicas restricciones que comparan instantes son `ex_calificacion_vigente` (`sql/40_reglas/restricciones.sql:1385`, cubierta por R6-12) y `ck_beneficiario_final_sustitucion` (cubierta por R6-13). Las otras EXCLUDE con rango (`limite_operativo_billetera`, `tarifario`, `umbral_reporte_uif`, `puntaje_reputacion`, `contrato_organizador`) son de otras tablas y caminos: no las ejercité. | `grep` en la sesión |
| Regresión de cumplimiento | **PASS.** spotless + 16/0 + 354/0. | `28` |

### Estado final de los hallazgos de REV-6
- **Resueltos:** R6-01 (Alta), R6-03, R6-05, R6-06, R6-07 (B-27: ya no hay DELETE), R6-08, R6-09, R6-10, R6-11, R6-12,
  R6-13, R6-14.
- **Abiertos, Baja, bloqueados por decisión:** R6-02 (parcial: el arreglo nativo es `snapshot_reputacion` en
  `lectura_por_titular`, vía `docs/Restricciones.md`) y R6-04 (código de error de titularidad en CU-03).
- **Fuera de REV-6, pendiente en EJEC-6:** CU-71 (DELETE sobre `componente_score` sin GRANT) y la pregunta de negocio sobre
  `tg_ddd_pep` (exige exactamente REFORZADA).

No cubierto (sexta pasada): la carrera CU-02×CU-02. Los otros 3 módulos no se re-corrieron, porque el cambio solo toca
cumplimiento; su última regresión en verde es la de la segunda vuelta (`14`). Nada por HTTP desplegado.
