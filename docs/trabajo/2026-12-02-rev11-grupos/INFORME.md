# Informe REV-11 · H9 de EJEC-11 (modelo único por calificación, P-17.2, P-17.3, P-19)

> **VEREDICTO: FAIL — 2 Alta · 3 Media · 3 Baja · 2 Nit.** La regresión de `grupos` está en verde, `ci_pasos.sh` da
> 15/15 y el esquema no tiene deriva, pero el CI de front queda en rojo (los ejemplos de `packages/simulado` siguen
> con las 6 operaciones quitadas: 8 fallos, antes 396/396) y dos traspasos concurrentes del mismo cupo pasan los dos.

- Fecha: 2026-12-02 · Revisora: REV-11 (independiente, sesión de nube, sin interlocutor).
- Revisado: `origin/claude/mvp-ejec11-orden-por-calificacion` @ `5084658ff` contra `origin/claude/nice-mayer-29szbv`.
  Foco: lo nuevo desde mi tercera pasada (sobre `182ac0df`): H8 (P-19, B-56) y H9 (`ec252289d..5084658ff`).
- Decisiones de Pablo tomadas como vinculantes: no hay grupos viejos que conservar (DEV); fuera toda compatibilidad con
  el orden por sorteo; P-17.2 el que recibe un cupo por traspaso hereda el turno; P-17.3 solo `/inicio` conforma;
  P-19 sorteo verificable donde aplique.
- No se modificó la rama de EJEC-11 ni código de producción. Las pruebas propias corrieron en un worktree descartable
  y su fuente queda en `evidencia/CU999RevisionR11H9Test.java.txt`.
- Peldaño de esta revisión (regla 30): **TESTED** en `grupos` (regresión y pruebas propias contra Postgres 16 real);
  front **TESTED** solo en `packages/simulado`; `apps/movil` **BLOCKED** (no hay Flutter en el contenedor).

## Lo que corrí yo

| Qué | Comando | Resultado | Evidencia |
|---|---|---|---|
| Réplica de CI (15 pasos) | `bash ci_pasos.sh` (no está versionado: lo reconstruí con los 15 comandos literales de `evidencia/h9-s4-m1-cierre-relevo-c.txt`) | **PASS** · `PASOS 15 · FALLOS: ninguno`, `git status` vacío | `evidencia/ci_pasos.txt`, `ci_pasos.sh.txt` |
| Regresión de grupos | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` | **PASS**: test 133 · webTest 177 · integrationTest 329 · testBarrido 2, 0 fallos. El `BUILD FAILED` de esa corrida es `ENVIRONMENT` provocado por mí (spotless indexó mi archivo temporal y lo moví); `check` repetido: `BUILD SUCCESSFUL`, rc=0 | `evidencia/regresion.txt` |
| Esquema ×2 + seeds ×2 + humo | `psql -f sql/aplicar.sql` ×2 en base vacía; `sembrar_dev` + `sembrar_volumen` ×2; `prueba_humo.sql` | **PASS**: rc 0/0; seeds idénticos (15 grupos, 78 turnos); humo 0 FALLA | `evidencia/esquema-y-seeds.txt` |
| Deriva modelo ↔ base ↔ jOOQ | `python3 …/evidencia/h9-deriva.py` | **PASS**: `DERIVA: ninguna` | `evidencia/deriva.txt` |
| Base existente actualizada | esquema de `ec252289d` y después el de `5084658ff` sobre la misma base | quedan `solicitud_permuta`, 3 columnas y `PERMUTADO` (R11H9-06) | `evidencia/esquema-y-seeds.txt` |
| Prueba de contrato del simulado | `vitest run pruebas/ejemplos-contra-esquema.spec.ts` (job f2 `yarn test:front`) | **FAIL**: 8 fallos / 396. En `ec252289d`: 396/396 | `evidencia/simulado-despues-h9.txt`, `simulado-antes-h9.txt` |
| Pruebas propias (traspaso concurrente, traspaso cruzado con `/inicio`, cesión tras `/inicio`) | `./gradlew :servicios:grupos:integrationTest --tests '*CU999RevisionR11H9Test*' -i` | ver R11H9-02 y R11H9-03; el cruce con `/inicio` queda serializado (PASS) | `evidencia/propias.txt` |

## Veredicto por ítem del encargo

| Ítem | Veredicto | Detalle |
|---|---|---|
| Restos del modelo de sorteo | **FAIL** | R11H9-01 (simulado y app), R11H9-05 (acuerdo `PERMUTA` todavía se puede votar), R11H9-07 (OpenAPI, código muerto) |
| Datos viejos borrados con DELETE manual (97.1.5) | **PASS** | En `ec252289d..5084658ff` no hay ningún `DELETE`, `TRUNCATE` ni `DROP` agregado en `sql/`, `seeders/`, `scripts/` o `despliegue/`; los datos se cambiaron en los seeders. Pero esos seeders siguen siendo incoherentes: R11H9-04 |
| Traspaso concurrente del mismo cupo | **FAIL** | R11H9-02 |
| Traspaso después de `/inicio` | **PASS** con observación | Hereda el turno y republica v2 en la misma transacción (`CU64HeredaElTurnoTest` 5/5 en la regresión). Con `/inicio` todavía sin commit, el traspaso espera el bloqueo (`traspaso_cupo`) y después publica `2:X`: `R11H9\|cruzado\|traspaso=esperando-al-inicio -> TRASPASADO … publicados=[1:SALIENTE, 2:X]`. La cesión, que es el otro camino que cambia el titular, no republica: R11H9-03 |
| `/inicio` doble o concurrente | **PASS** | `FOR UPDATE` sobre el grupo y renglón idempotente por clave (`CU69IniciarGrupo.java`, `iniciarEnTransaccion`); `CU137AsignarOrdenPorCalificacion.asignar` rechaza un grupo que ya tiene turnos; `CU69IniciarGrupoConcurrenciaTest` en verde en la regresión |
| Empates de calificación | **PASS** (A8 sigue abierta) | Comparador total en `OrdenPorCalificacion.java` (historial → puntaje desc → posición en el sorteo → fecha de ingreso → número de cupo): no queda ningún empate abierto. Se puede auditar con la foto `calificacion_turno` (puntaje, `fecha_ingreso`, `cupo_id`) y con el sorteo revelado y su snapshot. Que el organizador gane un empate entre personas con historial por haber entrado primero es la ambigüedad A8, `DECISION_REQUIRED` declarada |
| Autorización negativa de `/inicio` y del traspaso | **PASS** | `/inicio`: `CU137AutorizacionYFotoTest` (integrante y ajeno → AP-CU69-07 sin consultar), `GruposInicioYEtapaWebTest` (401/403/400/422). Traspaso: `CU64TitularYAcuerdoTest` (no titular → AP-CU64-06, cupo de otro grupo, acuerdo de otro cupo u otro entrante). Todo en verde en la regresión |
| Evento publicado al cambiar el turno | **PASS** en CU-64 · **FAIL** en la cesión | CU-64 publica `grupos.turnos_asignados` por el outbox en la misma transacción. La cesión no lo publica: R11H9-03 |
| JSON del catálogo regenerado y pantallas del backoffice | **PASS** | El paso de catálogo de `ci_pasos` no deja diff. Ninguna pantalla de `apps/backoffice/src` ni de `apps/web` nombra las 6 operaciones ni los campos quitados (`grep`); solo queda el comentario `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12` |
| Tests borrados y su justificación en el REPORTE | **PASS** con 2 nits | 9 archivos borrados (`CU60Test` 12, `CU60SnapshotTest` 10, `CU60RequisitosTest` 4, `CU62Test` 11, `CU64SubastaTest` 9, `PrimerAportePorHttpTest` 8, `GruposSubastaWebTest` 5, `TurnosControllerWebTest` 2, `BaseDeCU62`) y 9 métodos, todos del modelo retirado y listados en el REPORTE, salvo lo de R11H9-N1 |

## Hallazgos

### R11H9-01 · ALTA · El CI de front queda en rojo: el simulado y la app siguen usando las operaciones quitadas
- **Qué.** H9 quitó 6 operaciones y 4 campos de `grupos.yaml`, pero no tocó sus consumidores generados dentro del
  monorepo:
  - `packages/simulado/ejemplos/grupos/{comprometerSorteo,revelarSorteo,solicitarPermuta,consultarSubastabilidadDelCupo,consultarElegibilidadParaSubasta,traspasarCupoPorSubasta}.json`
    siguen versionados (`generar-ejemplos.mjs` escribe ejemplos pero no borra los que sobran). Además
    `consultarDetalleDelGrupo.json` y `firmarReglamentoDelGrupo.json` todavía traen `puedeSortear` y `grupoConformado`
    (el esquema tiene `additionalProperties: false`).
  - `apps/movil` llama a `DefaultApi(dio).comprometerSorteo` y `revelarSorteo`
    (`apps/movil/lib/pantallas/pasanaku/dominio/cu60_sortear_turnos.dart:31,72`), a `solicitarPermuta`
    (`cu62_solicitar_permuta.dart`), a `EntradaGrupoModalidadTurnosEnum` (`pantalla_crear_grupo.dart:159`) y a
    `d.puedeSortear` (`seccion_del_grupo.dart:111`, `pantalla_sorteo_vista.dart:24`). El cliente
    `aportaya_cliente_grupos` se genera en CI desde `grupos.yaml` (paso f0d, `yarn workspace @aportaya/movil build`):
    después de H9 esos métodos y tipos no existen.
- **Reproducción (ejecutada).**
  `cd packages/simulado && node scripts/contratos-a-json.mjs && vitest run pruebas/ejemplos-contra-esquema.spec.ts`
  → `Tests 8 failed | 388 passed (396)` ·
  `AssertionError: el contrato ya no tiene post /grupos/{grupoId}/sorteo` · `consultarDetalleDelGrupo: data must NOT have
  additional properties`. En `ec252289d`: `Tests 396 passed (396)`. Es el job f2 `yarn test:front` de `ci.yml:354`.
- **App: BLOCKED.** No pude compilarla: no hay `flutter` ni `dart` en el contenedor. El razonamiento sale del código
  (métodos y campos que el cliente regenerado ya no tiene); se confirma con `flutter analyze` en una máquina con
  Flutter.
- **Por qué es Alta.** Fusionar H9 deja en rojo un gate del CI del mismo repositorio (regla 80.5, regla 96.4.3: cuando
  se rompe un contrato con consumidores, se coordina el orden). El «`ci_pasos` 15/15» del REPORTE no cubre el workflow
  de front, así que no sirve como prueba de que el CI quede en verde.
- **Qué lo arregla.** Borrar los 6 ejemplos y regenerar los otros 2 (o hacer que `generar-ejemplos.mjs` borre lo que
  sobra). Para la app, decidir el orden: o se sacan antes los usos de `apps/movil` (está en el «Inventario» del
  REPORTE), o H9 no se fusiona hasta que exista ese cambio.

### R11H9-02 · ALTA · Dos traspasos simultáneos del mismo cupo pasan los dos (preexistente, agravado por P-17.2)
- **Qué.** `CU64TraspasarCupo.ejecutar` lee el cupo con `TraspasoRepositorio.estadoDelCupo`
  (`TraspasoRepositorio.java:19`, sin `FOR UPDATE`; se llama desde `CU64TraspasarCupo.java:74`), y
  `TraspasoRepositorio.traspasar` (`:83`) hace `UPDATE cupo SET participante_id = entrante WHERE id = ?` sin la
  precondición `participante_id = saliente` (regla 96.3.2). Lo único que se bloquea es el acuerdo, y los acuerdos son
  distintos: `uq_acuerdo_abierto` solo impide dos `EN_VOTACION` a la vez, así que un mismo cupo puede tener dos acuerdos
  `APROBADO` votados uno después del otro. El repositorio ya tiene `bloquearCupo` (`:107`, con `FOR UPDATE`), que usa la
  cesión y no usa CU-64.
- **Reproducción (ejecutada, `CU999RevisionR11H9Test.traspasoConcurrenteDelMismoCupoConDosAcuerdos`).** Un grupo
  iniciado y dos acuerdos aprobados sobre el cupo 2 (entrantes X e Y). El titular dispara los dos traspasos a la vez:
  ```text
  R11H9|concurrente|x=TRASPASADO y=TRASPASADO
  R11H9|concurrente|traspasos=2 titularFinal=X estadoX=ACTIVO estadoY=ACTIVO publicados=[1:SALIENTE, 3:X, 2:Y]
  ```
  Las dos respuestas son 201. Quedan dos filas en `traspaso_cupo`, Y queda `ACTIVO` sin cupo y se publican dos
  `turnos_asignados`. La versión se calcula como `1 + count(traspaso_cupo)`
  (`TurnosAsignadosRepositorio.turnos`): en esta corrida salió 3/2, pero si cada transacción cuenta solo su propia fila
  sin ver la otra, las dos salen con versión 2 y titulares distintos, y `entregas` no tiene con qué elegir. Ese
  entrelazado no lo reproduje.
- **Por qué es Alta.** Desde B-56 y P-17.2, el titular que publica este evento es quien cobra el pozo (regla 91). La
  falta de bloqueo ya existía antes de H9. H9 la vuelve un problema de dinero.
- **Qué lo arregla.** Usar `bloquearCupo` en CU-64 y condicionar el `UPDATE` al saliente (0 filas → rechazo). Agregar
  una prueba con dos acuerdos distintos (la de `CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` cubre solo el mismo
  acuerdo).

### R11H9-03 · MEDIA · La cesión de derecho cambia el titular después de `/inicio` y no republica el turno; el REPORTE la describe mal
- **Qué.** `AplicarCesionDeDerecho.procesar` registra la fila en `traspaso_cupo` y reasigna el cupo, pero no llama a
  `PublicacionDeTurnos.emitirDelCupo`.
- **Reproducción (ejecutada).**
  `R11H9|cesion|resultado=APLICADA filasTraspaso=1 titularFinal=X publicados=[1:SALIENTE]`. `entregas` se queda con la
  versión 1 y el saliente. Como esa fila sí suma a la versión, el traspaso siguiente publica versión 3 y la 2 no existe.
- **El REPORTE dice otra cosa.** En «No cubierto» afirma que la cesión «cambia el titular SIN fila en `traspaso_cupo`».
  La crea.
- **Atenuante.** `entregas` ya no emite `aportaya.entregas.derecho_cedido` (la cesión se retiró en D-L2-1): el
  consumidor `ConsumidorDeCesionesKafka` está dormido, así que esto también cuenta como resto. Queda Media porque P-17.2
  no se cumple en un camino que sigue escuchando y porque el riesgo está documentado con hechos falsos.
- **Qué lo arregla.** Republicar en la cesión o quitar el consumidor, y corregir el REPORTE.

### R11H9-04 · MEDIA · Los seeds DEV muestran grupos «por calificación» que en realidad se ordenaron por sorteo
- **Qué.** Después de sembrar: 13 grupos `EN_CURSO` con `sorteo_turnos` del modelo viejo (`FISHER_YATES_HMAC`, sin
  snapshot, `resultado = {"orden": [1..6]}`, es decir, por número de cupo). Sus turnos dicen
  `criterio_asignacion = 'REPUTACION'` y hay **0** fotos en `calificacion_turno`. Además:
  - el reglamento sembrado sigue diciendo «El orden de turnos se define por sorteo con semilla verificable»
    (`seeders/dev/03-grupo-demo.json:241`, `16-campania-cu-principales.json:122`);
  - la campaña todavía declara «CU-60 sortear» (`16-campania…json:7`, `:337`).
- **Por qué importa.** H9 solo cambió la etiqueta de los datos de sorteo. Un grupo así no puede existir en el modelo
  único: los turnos no salen de ninguna calificación y su `DetalleDelGrupo.sorteo` apunta a un sorteo que no se
  verifica con `DesempateSorteado` (otro algoritmo, sin snapshot). Regla 97.4.1: no se presentan valores como lo que
  no son. Que no se haya hecho ningún DELETE está bien (ver el ítem 97.1.5).
- **Reproducción.** Está en `evidencia/esquema-y-seeds.txt`.
- **Qué lo arregla.** Sembrar esos grupos con su foto y su sorteo de desempate (o dejarlos abiertos, sin turnos) y
  sacar los textos de sorteo de los reglamentos.

### R11H9-05 · MEDIA · Un grupo todavía puede votar una permuta de turnos
- **Qué.** El contrato de acuerdos sigue ofreciendo `PERMUTA` y `REPETIR_SORTEO` (`grupos.yaml:404` y `:1238`).
  `TipoDeAcuerdo.deContrato("PERMUTA")` lo mapea a `PERMUTA_TURNOS` (`TipoDeAcuerdo.java:21`, `:35`) y la base lo
  acepta (`ck_acuerdo_tipo` incluye `PERMUTA_TURNOS`). Resultado: se puede proponer y aprobar una permuta que ya nada
  ejecuta. `REPETIR_SORTEO` figura en el contrato y la aplicación lo rechaza.
- **Por qué es Media.** Choca con «se elimina toda compatibilidad con … permutas» y es un camino funcional vivo, no
  solo texto.
- **Qué lo arregla.** Sacar `PERMUTA` y `REPETIR_SORTEO` del enum del contrato (cambio incompatible: `grupos.yaml`
  2.0.0 todavía no se publicó), de `TipoDeAcuerdo` y del `.puml` de `acuerdo`.

### R11H9-06 · BAJA · Una base DEV que ya existía conserva lo que se retiró, y el REPORTE no lo avisa
- **Qué.** Si a una base creada con el esquema anterior se le aplica el nuevo `aplicar.sql`, quedan
  `solicitud_permuta`, `turno.descuento_subasta`, `turno.permutado_con_turno_id`,
  `configuracion_grupo.permite_permuta_turnos` y `PERMUTADO` dentro de `ck_turno_estado`
  (`evidencia/esquema-y-seeds.txt`).
- **Contexto.** El mecanismo declarado es crear la base desde cero (`sql/README.md`), así que no es un defecto del
  generador.
- **Qué lo arregla.** Que el REPORTE pida recrear las bases DEV compartidas (Coolify). Si no se recrean, la base y la
  fuente quedan divergentes (regla 97.2).

### R11H9-07 · BAJA · Restos de texto y código muerto del modelo retirado
- `grupos.yaml:857-859`: el detalle «su turno cuando hubo sorteo», «si puede iniciar el sorteo».
- `grupos.yaml:1558`: «grupos sorteados antes del 2026-12-02».
- `SorteoDelDetalle.estado` sigue admitiendo `COMPROMETIDO` (`:1645`), y en el modelo único eso no ocurre.
- `EtapaDelIngreso.alcanzaParaPujar` (`web/EtapaDelIngreso.java:68`) no tiene llamadores.
- `aportes` `consultarPrimeraCuota` se quedó sin consumidor y su descripción todavía dice «La usa CU-60 antes de
  comprometer el sorteo» (`servicios/auditoria/.../catalogo-operaciones.json:1473`).
- El comentario de `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12`.

### R11H9-08 · BAJA · El REPORTE de EJEC-11 se contradice a sí mismo (regla 40.5)
- En «Riesgos residuales» siguen dos frases que H9 dejó falsas:
  - «`CU60Sortear` sigue invocable a nivel de aplicación»: la clase se borró.
  - «Clientes … que manden `modalidadTurnos` siguen funcionando, pero el valor se ignora»: ahora la respuesta es 400.
- A9 sigue describiendo el comportamiento de `CU60Sortear`.
- La cesión está descrita mal (ver R11H9-03).
- `ci_pasos.sh` no está versionado y no cubre el workflow de front; aun así se presenta como el cierre del CI.

### R11H9-N1 · NIT · El conteo de pruebas borradas del REPORTE no es exacto
- `TurnosControllerWebTest` tenía 2 pruebas y el REPORTE dice 1: `sinSesion` no está listada.
- `OrdenPorCalificacionTest.sinHistorialYEmpates` (H8) se borró sin una línea en el REPORTE. La reemplazan las
  pruebas de P-19, pero hay que decirlo.

### R11H9-N2 · NIT (informativo, declarado) · El sorteo de desempate se compromete y se revela en la misma transacción
- Permite reproducir el resultado y lo protege de cambios posteriores, pero no del sesgo de quien genera la semilla
  (la plataforma). No entra entropía de los participantes, como sí entraba en el CU-60 viejo.
- ADR-059 y `CU137AsignarOrdenPorCalificacion.publicarSorteo` lo declaran. Queda para que Pablo confirme si eso
  alcanza para «verificable» (P-19).

## Lo que no cubrí
- `apps/movil`: no lo compilé (no hay Flutter). Ese punto de R11H9-01 sale del código, no de una corrida.
- `yarn test:front` completo: no lo corrí (corepack no llega a `repo.yarnpkg.com`). Corrí solo la prueba de contrato
  del simulado, con las dependencias instaladas por npm.
- No levanté el stack entre servicios (gateway, Kafka, `entregas` v2 consumiendo las versiones). Que `entregas` elija
  la versión mayor lo deduzco del pacto; no lo ejercité.
- La colisión de versiones de R11H9-02 la deduje; no logré reproducirla.
- Los contract tests de `transparencia`/`entregas` no los corrí en esta pasada (H9 no tocó `transparencia.yaml` más
  allá de la descripción).

## Entorno
`dockerd` levantado en el contenedor; imágenes de `mirror.gcr.io` re-etiquetadas; Postgres 16 descartable en
`127.0.0.1:5433` (borrado al cerrar); `TESTCONTAINERS_RYUK_DISABLED=true`. Worktree de EJEC-11 en `/home/user/ejec11`
(desacoplado, borrado al cerrar). El checkout principal tenía `gradlew.bat` marcado por fin de línea: se descartó con
`checkout -f` al cambiar a esta rama, sin commit.
