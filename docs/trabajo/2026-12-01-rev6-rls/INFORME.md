# Informe REV-6 — revisión de EJEC-6 (RLS con el rol real: grupos, organizador, cumplimiento, transparencia)

> **VEREDICTO GLOBAL: CAMBIOS REQUERIDOS.** Bloqueante 0 · **Alta 1** · Media 1 · Baja 5. Ítems: 6 PASS · 2 FAIL (1 y 8).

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
