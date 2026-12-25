> **AVANCE: 54 / 54 — 100,0 %.** H10 cerrado 9/9 (relevo d, sesión de nube 2026-12-02): corregidos los 2 Alta y 3 Media de REV-11 (R11H9-01..05), R7-31 de REV-7 y las Bajas/Nits de REV-11 que eran del lote. Regresión de `grupos` sin fallos, `ci_pasos.sh` 15/15, `yarn test:front` 14/14 (en serie: en paralelo turbo tiene una carrera preexistente en el simulado, ver Riesgos), esquema ×2 sin deriva. Peldaño del trabajo: **TESTED** (sin stack entre servicios levantado, sin prueba visual de la app, garantía 1.5.0 contra un doble; ver «No cubierto»).

# Reporte — EJEC11 · El orden de cobro se decide por la calificación, no por sorteo

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec11-orden-por-calificacion` (desde
  `claude/mvp-ejec8-apertura-periodo` `54cfb980`, que ya incluye `dev` `da44e755`). Sin PR ni merge.
- Decisión: [[ADR-059 Orden de cobro por calificación|ADR-059]] (aceptada) · caso de uso nuevo
  [[CU-137 Asignar el orden de cobro por calificación|CU-137]].
- Peldaño por área (regla 30):
  - `grupos` (inicio + orden + foto + detalle + 410): **TESTED** — 13 pruebas dirigidas contra Postgres 16 real con
    `SET LOCAL ROLE svc_grupos` y regresión completa del módulo en verde. `transparencia` aparece como **doble
    declarado** (regla 65) en esas pruebas.
  - `transparencia` (ruta de solo servicio): **TESTED** — integración con rol real `svc_transparencia`, web y pacto.
  - Esquema: **VERIFIED** (aplicado en base limpia, humo y deriva modelo↔base↔jOOQ en verde).
  - Documentación y gates: **PASS** de todos los gates del CI que se pueden correr localmente.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rama nace de EJEC-8 (no pisa `CU69IniciarGrupo`/`CalendarioDelGrupoRepositorio`) | `git merge-base --is-ancestor 54cfb980 HEAD` | rc 0 · `evidencia/h1-rama.txt` |
| H1.S1.M2 | ADR-059 aceptado, 6 secciones, en el índice | `python3 scripts/verificar_boveda.py` | TODO OK · `evidencia/h6-verificar-boveda.txt` |
| H2.S1.M1 | Tabla `grupos.calificacion_turno` (append-only, R-GRP-21) desde la fuente única | `python3 scripts/generar_ddl.py` | `sql/10_tablas/02_grupos_turnos/calificacion_turno.sql`; 3.ª corrida idempotente |
| H2.S1.M2 | Aplicada y sin deriva | `psql -f sql/aplicar.sql` + verificación | rc 0 · humo 165 OK / 0 FALLA · 56 selladas · `svc_grupos` INSERT sí, UPDATE/DELETE no · 13/13/13 columnas modelo/base/jOOQ, nulabilidad igual · `evidencia/h2-aplicar.txt`, `evidencia/h2-deriva-final.txt` |
| H3.S1.M1-M3 | `GET /reputacion/calificaciones/de-personas` solo para `SERVICIO_GRUPOS` | `integrationTest`/`webTest` transparencia | 3/3 integración (rol real) · 4/4 web (403×5 roles, 401, 400×2, formato) |
| H3.S1.M4 | Pacto consumidor/productor `contratos/pactos/grupos-transparencia-calificaciones.json` | `./gradlew :servicios:grupos:contractTest :servicios:transparencia:contractTest` | 3/3 + 4/4 · `evidencia/h3-pacto.txt` |
| H4.S1.M1 | Átomo de orden (mejor primero, sin historial al final, empate por ingreso y por cupo) | `OrdenPorCalificacionTest` | 5/5 |
| H4.S1.M2 | Cliente HTTP con token de servicio, timeout, circuito, fallo cerrado | `CalificacionesPorHttpTest` | 6/6 (correcto, demora > timeout, 403, 503, ilegible, hueco, alguien de más, sin credencial) |
| H4.S1.M3-M5 | Inicio crea turnos `REPUTACION` + foto + `turnos_asignados`; reintento no reordena; caída/hueco sin cambios; sorteados intactos | `CU137AsignarOrdenPorCalificacionTest` + `CU137FallosYPrivacidadTest` | 6/6 + 8/8 · `evidencia/h6-regresion.txt` |
| H4.S1.M6 | Alta de grupo con `POR_REPUTACION` | `CU20ModalidadTest` | 1/1 en la regresión final |
| H4.S1.M7 | La última firma ya no conforma (A6) | `CU69FirmaYSorteoTest`, `CU69AceptacionDelReglamentoTest` | 5/5 y verde en la regresión |
| H5.S1.M1-M3 | Detalle con `ordenDeCobro` (solo mi calificación) y 410 de sorteo/permuta/subasta | `GruposOrdenDeCobroWebTest` 5/5, `TurnosControllerWebTest` 2/2, `GruposSubastaWebTest` 5/5 | PASS; privacidad: `evidencia/h5-privacidad-y-jooq.txt` |
| H6.S1.M1-M2 | Bóveda y criterios | `verificar_boveda.py`, `verificar_criterios.py` | TODO OK · rc 0 (111 CU verificados) |
| H6.S1.M3 | Postman, catálogo de operaciones, catálogo de datos | 2.ª/3.ª corrida | IDEMPOTENTE · `evidencia/h6-generados-idempotencia.txt` |
| H6.S1.M4 | Clientes Angular/Dart | `./gradlew generateOpenApiClients --no-parallel --no-build-cache` | BUILD SUCCESSFUL · `evidencia/h6-clientes.txt` |
| H6.S1.M5 | Gates del CI en Python (seguridad, carriles, maqueta, narrativas, catálogo, pruebas web, flujos, k8s) | ver archivo | 8/8 rc 0 · `evidencia/h6-gates-python.txt` |
| H6.S1.M6 | Regresión de los dos módulos | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check` | BUILD SUCCESSFUL (corrida final, con `contractTest`): grupos 129+181+360+2+3, transparencia 27+55+150+2+4, 0 fallidos; spotless, jacoco y barrido en verde · `ci_pasos.sh` (réplica de la CI) → **FALLOS: ninguno** (`evidencia/h6-ci-pasos.txt`) |

| H7 (REV-11) | R11-00 `CU20Test` partido; R11-02 sin consulta a transparencia para quien no organiza; R11-03 RLS FORCE en la foto (`pol_calificacion_turno_titular`) y detalle leído con la sesión; R11-04 `grupos.yaml` 2.0.0 incompatible con convivencia declarada; R11-06 factor > 2 decimales = sin dato; R11-07 dos cupos → primer turno; R11-08 semilla del rol | regresión `--rerun-tasks` + `ci_pasos.sh` | BUILD SUCCESSFUL (grupos 130+181+363+2+3, transparencia 27+55+150+2+4) · FALLOS: ninguno · `evidencia/h6-regresion.txt`, `evidencia/h6-ci-pasos.txt` |

| H7.S1.M6-M8 (REV-11, 3.ª pasada) | R11-14 `asignadoEn` sale del historial del grupo (igual para todos); R11-15 política `pol_calificacion_turno_auditor` (SELECT a `rol_auditor`) y sesión AUDITOR leen la foto, backoffice/cumplimiento no (lectura del auditor sujeta a R-SEG-02); R11-11 escenario gherkin en CU-20 para `CU20ModalidadTest`; R11-12 javadoc | regresión `--rerun-tasks` + `ci_pasos.sh` | BUILD SUCCESSFUL (grupos 130+181+365+2+3, transparencia 27+55+150+2+4) · FALLOS: ninguno |

## Completado en la sesión de nube (H8)

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H8.S1.M1 | Átomo: entre quienes no tienen historial manda la posición en el sorteo verificable | `./gradlew :servicios:grupos:test --tests '*OrdenPorCalificacionTest*'` | 9/9 + 5/5 · `evidencia/h8-m1-atomo.txt` |
| H8.S1.M2 | El inicio sortea con `SorteoVerificable`, deja `sorteo_turnos` REVELADO + `snapshot_sorteo`, y ordena con esa permutación; reproducible desde lo publicado; semilla cambiada/vacía o snapshot alterado no verifican; el organizador va donde lo pone el sorteo | `./gradlew --no-daemon :servicios:grupos:integrationTest --tests '*CU137*' --tests '*CU69*'` | BUILD SUCCESSFUL · CU137* 24/24 (`CU137DesempateSorteadoTest` 5/5) · CU69* 92/92 · `evidencia/h8-m2-integracion.txt` |
| H8.S1.M3 | Contrato y docs: `grupos.yaml` (`DetalleDelGrupo.sorteo` trae el sorteo de desempate; `consultarPaqueteDelSorteo` sin `deprecated`), `transparencia.yaml` (`verificarSorteo` sin `deprecated`), ADR-059 §1 y §9, CU-137 (paso 3 + 7 escenarios), CU-61, CU-69 (gherkin ajustado); Postman, catálogo de operaciones y de datos regenerados; el paquete de CU-61 del sorteo de P-19 se verifica con el átomo de `transparencia` y no trae puntajes | `bash ci_pasos.sh` + `integrationTest --tests '*CU137Desempate*'` | FALLOS: ninguno · 6/6 · `evidencia/h8-m3-contrato-y-ci.txt` |
| H8.S2.M1 | B-56: cada turno de `grupos.turnos_asignados` lleva `titularUsuarioId` (usuario del participante titular); sin usuario el turno no se puede armar ni publicar; pacto v2 copiado idéntico al de EJEC-10 | `./gradlew :servicios:grupos:test --tests '*TurnoAsignadoTest*' :servicios:grupos:integrationTest --tests '*TurnosAsignadosRepositorioTest*' --tests '*CU137*' :servicios:entregas:test --tests '*PactosDeLaEntregaAutomaticaTest*'` | BUILD SUCCESSFUL · 5/5 · 3/3 · 25/25 · 5/5 · `cmp` idéntico · `evidencia/h8-b56.txt` |
| H8.S3.M1 | Regresión de `grupos` y `transparencia`, `contractTest` de ambos, `entregas` (consumidor del pacto) y réplica de la CI | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check` · `contractTest` · `bash ci_pasos.sh` | BUILD SUCCESSFUL: grupos 141+181+371+2, transparencia 27+55+150+2, 0 fallidos; contrato 3/3 + 4/4; entregas 49/49; FALLOS: ninguno · `evidencia/h8-regresion-y-ci.txt` |

## Completado en la sesión de nube, relevo b (H9)

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H9.S1.M1 | P-17.2: el entrante hereda el turno del cupo (mismo número y periodo) y CU-64 republica ese turno en `grupos.turnos_asignados` con su usuario y versión `1 + traspasos`; antes del inicio no publica; reintento y rechazo no publican | `./gradlew :servicios:grupos:integrationTest --tests '*CU64HeredaElTurno*'` | 5/5 (+ CU64Test 12/12, CU64TitularYAcuerdo 10/10) · `evidencia/h9-m1-hereda-turno.txt` |
| H9.S1.M2 | P-17.2 y P-17.3 en ADR-059 y CU-64 (escenarios nuevos, subasta fuera) | `python3 scripts/verificar_boveda.py && python3 scripts/verificar_criterios.py` | TODO OK · rc 0 · `evidencia/h9-s1-m2-docs.txt` |
| H9.S2.M1 | Las seis rutas del modelo de sorteo **ya no existen** (contrato y servicio): 404 | `./gradlew :servicios:grupos:webTest` | 176/176 (`OperacionesDelSorteoQuitadasWebTest` 3/3) · `evidencia/h9-s2-m1-rutas-quitadas.txt` |
| H9.S2.M2 | Borrados `CU60Sortear`, `RequisitosDelSorteo`, `CU62Permutar`, `PermutaRepositorio`, `PermutaPosible`, `CU64TraspasoPorSubasta`, `SubastaDeCupoRepositorio` y lo que quedó muerto (`PrimerAporteDelCupo`, `PrimerAportePorHttp`, `AceptacionVigenteRepositorio`, 10 métodos de `SorteoRepositorio`) | `./gradlew :servicios:grupos:test :servicios:grupos:webTest :servicios:grupos:integrationTest --tests '*CU137*' …` | 133/133 · 176/176 · CU137DesempateSorteado 7/7 tras 1 TEST_BUG · `evidencia/h9-s2-m2-casos-borrados.txt` |
| H9.S2.M3 | Contrato sin `puedeSortear`, `grupoConformado`, `modalidadTurnos`, `permitePermutaDeTurnos` ni criterio `SORTEO`; un alta con esos campos → 400 | `./gradlew :servicios:grupos:webTest --tests '*GruposControllerWebTest*' :servicios:grupos:integrationTest --tests '*CU20Test*'` | Crear 16/16 (incl. 3 `elOrdenNoSeElige`) · CU20Test 20/20 tras 3 TEST_BUG · `evidencia/h9-s2-m3-campos-quitados.txt` |
| H9.S2.M4 | Esquema desde la fuente única sin `solicitud_permuta`, `turno.descuento_subasta`, `turno.permutado_con_turno_id`, estado `PERMUTADO`, `configuracion_grupo.permite_permuta_turnos`; seeds DEV con orden por calificación | `generar_ddl.py` ×3 + `psql -f sql/aplicar.sql` ×2 + seeds ×2 + `evidencia/h9-deriva.py` | rc 0 ×2 · seeds idénticos (15 grupos, 78 turnos, 0 de sorteo) · humo 165/0 · **DERIVA: ninguna** · `evidencia/h9-s2-m4-esquema.txt` |
| H9.S3.M1 | P-17.3: la última firma deja el grupo `ABIERTO_A_INSCRIPCION` sin turnos; solo `/inicio` conforma con criterio calificación | regresión completa | CU69FirmaYSorteoTest 5/5 · CU69AceptacionDelReglamentoTest 3/3 · CU69FirmaSinCupoTest 3/3 · `evidencia/h9-s3-m1-p17-3.txt` |
| H9.S4.M1 (relevo c) | `operaciones.json` del backoffice regenerado con `python3 scripts/generar_catalogo_operaciones.py` (el comando del paso «Catálogo de operaciones» de `ci.yml`); el diff solo quita las 6 operaciones de grupos del sorteo/permuta/subasta (H9.S2.M1) y los campos `puedeSortear`, `grupoConformado`, `modalidadTurnos`, `permitePermutaDeTurnos`, `SORTEO_ALEATORIO` de 3 operaciones de grupos (H9.S2.M3); ninguna operación nueva. Ninguna pantalla del backoffice usa lo eliminado | `bash ci_pasos.sh` + `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` | PASOS 15 · FALLOS: ninguno · BUILD SUCCESSFUL (test 133, webTest 177, integrationTest 329, barrido 2; 0 fallidos) · `evidencia/h9-s4-m1-cierre-relevo-c.txt` |

## Completado en la sesión de nube, relevo d (H10 · correcciones REV-11 y R7-31)

| ID | Hallazgo | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|---|
| H10.S1.M1 | R11H9-02 (Alta) | CU-64 bloquea el cupo (`TraspasoRepositorio.bloquearCupo`, `FOR UPDATE`) dentro de la escritura, revalida que siga siendo del saliente y el `UPDATE cupo` lleva `AND participante_id = saliente` (0 filas → rechazo). De dos traspasos simultáneos con dos acuerdos distintos gana uno y el otro recibe **AP-CU64-06** (o AP-CU64-01 sin titular que comprobar, CU-66); queda 1 fila en `traspaso_cupo`, 1 republicación y el acuerdo del perdedor sigue `APROBADO`. El mismo acuerdo en paralelo devuelve el traspaso original | `./gradlew :servicios:grupos:integrationTest --tests '*CU64*'` | 34/34 (`CU64TraspasoConcurrenteTest` 7/7, carrera ×5); sin el arreglo 6/7 fallan con `["TRASPASADO","TRASPASADO"]` · `evidencia/h10-s1-m1-traspaso-concurrente.txt` |
| H10.S1.M2 | R11H9-03 (Media) | La cesión de derecho (`AplicarCesionDeDerecho`) republica el turno del cupo en `grupos.turnos_asignados` con el comprador y versión mayor, en la misma transacción (outbox); sin turnos (antes de `/inicio`) no emite; duplicado y rechazo no emiten; cesión + traspaso → versiones 2 y 3 sin hueco. Corregida la descripción falsa del REPORTE («sin fila en `traspaso_cupo`») | `./gradlew :servicios:grupos:integrationTest --tests '*CesionDeDerecho*' --tests '*CU64*'` | 10/10 + 34/34 (1 TEST_BUG del escenario nuevo, corregido: el destino ya era titular → `YA_APLICADA`, comportamiento correcto) · `evidencia/h10-s1-m2-cesion.txt` |
| H10.S1.M3 | R11H9-05 (Media) | `PERMUTA` y `REPETIR_SORTEO` fuera del contrato de acuerdos (`EntradaAcuerdo.tipo` y el filtro `tipo` del listado), `PERMUTA_TURNOS` fuera de `TipoDeAcuerdo` y del `.puml` (`TipoAcuerdo`) → `ck_acuerdo_tipo` regenerado sin él; CU-63 al día. Proponer `PERMUTA`, `REPETIR_SORTEO` o `PERMUTA_TURNOS` → 400 sin llegar al caso de uso | `generar_ddl.py` + `aplicar.sql` ×2 + `./gradlew :servicios:grupos:test :servicios:grupos:webTest` | rc 0 ×2 · humo 165/0 · test 134/134 · webTest 180/180 · `evidencia/h10-s1-m3-permuta.txt` |
| H10.S1.M4 | R7-31 (Media, REV-7) | El consumidor de garantía en `grupos` (`HechosPorHttp.restriccion` → `aRestriccion`) lee `RestriccionVigente` 1.5.0: con `montoQueLaLevanta: null` (deudas en más de una moneda) la persona queda **restringida sin monto** (no se suman monedas) y CU-68 responde **AP-CU68-01** sin `montoQueLaLevanta` en el detalle; un monto ilegible o un null incoherente también fallan cerrado; 1.4 sin campos nuevos sigue igual. Prueba de contrato del lado consumidor con el payload 1.5.0 (con y sin monto) contra el cliente real | `./gradlew :servicios:grupos:contractTest` + `:servicios:grupos:integrationTest --tests '*CU68*'` | contractTest 10/10 (`HechosRestriccionGarantiaContratoTest` 7/7) · CU68* 64/64 · sin el arreglo 3/7 fallan con la NPE de R7-31 · `evidencia/h10-s1-m4-r7-31.txt` |
| H10.S3.M1 | R11H9-01a (Alta, parte simulado) | `generar-ejemplos.mjs` borra los ejemplos de operaciones que el contrato ya no tiene (las 6 de sorteo/permuta/subasta); `consultarDetalleDelGrupo` y `firmarReglamentoDelGrupo` regenerados sin `puedeSortear`/`grupoConformado`; agregado el ejemplo que faltaba de `consultarCalificacionesParaOrden` (H3) | `npx vitest run pruebas/ejemplos-contra-esquema.spec.ts` + `yarn workspace @aportaya/simulado test:front` | antes 8 fallos/396 → 391/391 · test:front 421/421 · lint rc 0 · `evidencia/h10-s3-m1-simulado.txt` |
| H10.S3.M2 | R11H9-01b (Alta, parte app) | `apps/movil` sin las pantallas, entradas y campos del modelo de sorteo/permuta/modalidad (lista completa de archivos en «Archivos de `apps/movil` tocados (H10.S3.M2)»). La firma del reglamento ya no lee `grupoConformado` (P-17.3); el botón del detalle abre la verificación pública del sorteo de desempate cuando hay uno, y no existe «Iniciar sorteo». Cliente regenerado como la CI | `yarn workspace @aportaya/movil build` + `typecheck` + `lint` + `test:front` + `test:a11y` | antes 33 errores de `dart analyze`; después «No issues found!» · test:front 959/959 (3 TEST_BUG por el cambio, corregidos) · a11y 6/6 · `evidencia/h10-s3-m2-movil.txt` |
| H10.S2.M1 | R11H9-04 (Media) | Seeds DEV por el mecanismo declarado (JSON → `generar_semillas.py`): el grupo demo y sus 12 clones de volumen ya no traen el sorteo del modelo viejo; traen la **foto de la calificación** (`calificacion_turno`, sintética, puntaje = 500 + factores, descendente con el orden) y reglamentos sin «el orden se define por sorteo». Sin DELETE ni UPDATE manual | `aplicar.sql` ×2 + `sembrar.sql` + `sembrar_dev`/`sembrar_volumen` ×2 + 8 consultas | rc 0 en todo · conteos idénticos ×2 (15 grupos, 78 turnos, 0 sorteos, 78 fotos) · 0 grupos con turnos sin foto, 0 HMAC, 0 órdenes incoherentes, 0 reglamentos con sorteo · `evidencia/h10-s2-m1-seeds.txt` |
| H10.S4.M1 | R11H9-07/06/08/N1 (Baja/Nit) | Contrato sin textos del modelo retirado; `SorteoDelDetalle.estado` solo `REVELADO` (el detalle lee solo ese); `EtapaDelIngreso.alcanzaParaPujar` borrado; escenario gherkin de R11H9-02 en CU-64; REPORTE corregido (riesgos falsos, A9, conteo de pruebas borradas, aviso de recrear bases DEV, `ci_pasos.sh`) | `./gradlew :servicios:grupos:test :servicios:grupos:webTest :servicios:grupos:spotlessCheck` + `verificar_criterios.py` | rc 0 · «Sin divergencias entre la boveda y el codigo» · `evidencia/h10-s4-m1-bajas.txt` |
| H10.S5.M1 | cierre | Regresión de `grupos` `--rerun-tasks`, réplica de CI, `yarn test:front` (job f2), esquema ×2 y deriva | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` + `bash ci_pasos.sh` + `yarn test:front --concurrency=1` + `h10-deriva.py` | BUILD SUCCESSFUL · test 134, webTest 180, integrationTest 341, contractTest 10, barrido 2, 0 fallidos · PASOS 15 · FALLOS: ninguno · 14/14 tareas (app 959, backoffice 1434, simulado 421…) · DERIVA: ninguna · `evidencia/h10-s5-m1-cierre.txt` |

### Archivos de `apps/movil` tocados (H10.S3.M2, autorizado por Pablo: solo usos de lo quitado)

EJEC-3 trabaja `apps/movil` en `claude/mvp-ejec3-movil-ciclo`: al integrar, revisar estos archivos. `D` = borrado,
`M` = modificado, `A` = nuevo (`git diff --name-status cda557c88 200563d41 -- apps/movil`).

```text
  M	apps/movil/lib/navegacion/acceso_a_rutas.dart
  D	apps/movil/lib/pantallas/pasanaku/anuncio_del_sorteo.dart
  M	apps/movil/lib/pantallas/pasanaku/dominio/cu20_crear_grupo.dart
  D	apps/movil/lib/pantallas/pasanaku/dominio/cu60_sortear_turnos.dart
  D	apps/movil/lib/pantallas/pasanaku/dominio/cu62_solicitar_permuta.dart
  M	apps/movil/lib/pantallas/pasanaku/dominio/detalle_del_grupo.dart
  A	apps/movil/lib/pantallas/pasanaku/dominio/paquete_del_sorteo.dart
  M	apps/movil/lib/pantallas/pasanaku/opciones_de_grupo.dart
  D	apps/movil/lib/pantallas/pasanaku/orden_de_cobro.dart
  M	apps/movil/lib/pantallas/pasanaku/organismos_crear_grupo.dart
  D	apps/movil/lib/pantallas/pasanaku/orquesta_del_sorteo.dart
  M	apps/movil/lib/pantallas/pasanaku/pantalla_crear_grupo.dart
  M	apps/movil/lib/pantallas/pasanaku/pantalla_firmar_reglamento.dart
  D	apps/movil/lib/pantallas/pasanaku/pantalla_permuta.dart
  D	apps/movil/lib/pantallas/pasanaku/pantalla_sorteo.dart
  D	apps/movil/lib/pantallas/pasanaku/pantalla_sorteo_orden.dart
  D	apps/movil/lib/pantallas/pasanaku/pantalla_sorteo_vista.dart
  M	apps/movil/lib/pantallas/pasanaku/pantalla_turno.dart
  D	apps/movil/lib/pantallas/pasanaku/ruleta_del_sorteo.dart
  M	apps/movil/lib/pantallas/pasanaku/rutas.dart
  M	apps/movil/lib/pantallas/pasanaku/rutas_operacion.dart
  M	apps/movil/lib/pantallas/pasanaku/seccion_del_grupo.dart
  M	apps/movil/lib/pantallas/pasanaku/textos.dart
  M	apps/movil/lib/pantallas/pasanaku/textos_de_tramites_del_grupo.dart
  M	apps/movil/lib/pantallas/pasanaku/textos_detalle_del_grupo.dart
  D	apps/movil/test/capturas/movimiento/ruleta_del_sorteo_test.dart
  M	apps/movil/test/capturas/rediseno/inventario.dart
  M	apps/movil/test/navegacion/exige_identidad_test.dart
  M	apps/movil/test/pasanaku/acceso_al_traspaso_test.dart
  M	apps/movil/test/pasanaku/detalle_del_grupo_test.dart
  M	apps/movil/test/unidad/acceso_a_rutas_test.dart
  M	apps/movil/test/widget/crear_grupo_etapa_test.dart
```

- Borrados por ser el flujo retirado: la pantalla de sorteo del organizador (`pantalla_sorteo.dart` y sus partes
  `pantalla_sorteo_vista.dart`, `pantalla_sorteo_orden.dart`, y lo que solo ella usaba: `orquesta_del_sorteo.dart`,
  `anuncio_del_sorteo.dart`, `ruleta_del_sorteo.dart`, `orden_de_cobro.dart`), la permuta (`pantalla_permuta.dart`,
  `dominio/cu62_solicitar_permuta.dart`), `dominio/cu60_sortear_turnos.dart` y la captura de la ruleta.
- `dominio/paquete_del_sorteo.dart` es un traslado: `paqueteDelSorteoProvider` (CU-61, sigue vigente para el sorteo
  de desempate de P-19) vivía en `cu60_sortear_turnos.dart`; lo usa `pantalla_turno.dart`.
- Tests: el grupo «sorteo con la ruleta» de `detalle_del_grupo_test.dart` (4 pruebas del flujo retirado) se borró; la
  prueba «con todos firmados el organizador ve Iniciar sorteo» se reemplazó por dos del modelo único (sin sorteo que
  abrir antes de `/inicio`; con sorteo de desempate, abre la verificación pública). `exige_identidad_test.dart` mueve
  `/pasanaku/turnos/permuta` a «inválido» (ya no exige ni existe). `acceso_a_rutas_test.dart` cuenta 41 rutas.
  `crear_grupo_etapa_test.dart` pasa a 360×600 para seguir exigiendo que el selector se desmonte.

## A medias

ninguna (H10 cerró 9/9 en el relevo d; ver «Completado en la sesión de nube, relevo d»).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| App y portal | **App HECHA en H10.S3.M2** (solo usos de lo quitado); portal sin usos (ver H9) | Al integrar con EJEC-3 (`claude/mvp-ejec3-movil-ciclo`), revisar la lista de archivos de H10.S3.M2 |
| Verificar R7-31 contra garantía 1.5.0 real | TODO (coordinación) | Integrar `claude/mvp-ejec7-importe-con-moneda` y correr `HechosRestriccionGarantiaContratoTest` + una postulación con deuda BOB+USD contra el servicio real |
| Recrear las bases DEV compartidas (R11H9-06) | TODO (operación, Pablo) | `aplicar.sql` no contrae: al desplegar esta rama, recrear desde cero (`sql/README.md`) |
| `aportes` `consultarPrimeraCuota` dice «La usa CU-60» y `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12` comenta `POST /turnos/permutas` (R11H9-07) | TODO (otra sesión) | Fuera del lote de EJEC-11: dueño de `aportes` y del backoffice |
| Regenerar el volumen DEV completo | TODO (dueño de seeders) | `generar_volumen_dev.py` sobre HEAD ya difiere 348 líneas de lo versionado (deriva preexistente) |
| Carrera de turbo en `yarn test:front` (simulado) | TODO (dueño del monorepo front) | `simulado#build` reescribe `generado/` mientras `simulado#test:front` lo lee; reproducido 1 vez en 3 corridas locales, nunca aislado |
| Contracción | **HECHA en H9** por decisión de Pablo (sin convivencia) | — |
| Estrechar `ck_grupo_modalidad_turnos` a `POR_REPUTACION` | TODO (coordinación) | Que los dueños de aportes, entregas, garantía, núcleo financiero, organizador, tarifas y transparencia cambien `SORTEO_ALEATORIO` por `POR_REPUTACION` en sus fixturas de prueba (y `despliegue/ensayos/integracion/mundo.py`); después, un cambio en `02_grupos_turnos.puml` |
| `scripts/ciclo_central_recorrido.py` usa el sorteo (CU-60, líneas 466-615) y manda `modalidadTurnos` | TODO (otra sesión) | Dueño del recorrido del ciclo central: crear el grupo sin `modalidadTurnos` e iniciar con `/inicio`; hoy recibiría 400/404 |
| Pacto `grupos-entregas-turnos-asignados.json` dice «se emite cuando el sorteo se revela (CU60Sortear)» | TODO (dueño del pacto, EJEC-10) | Cambiar la descripción a «al iniciar (CU-137) y en cada traspaso (CU-64)»; los campos no cambian |
| `GET /aportes/grupos/{grupoId}/primera-cuota` (aportes) quedó sin consumidor en `grupos` | aviso | Dueño de `aportes`: decidir si se retira (no se tocó: fuera del lote) |
| P-17.1..P-17.4 | **RESUELTAS** por Pablo (2026-12-02): P-17.2 y P-17.3 implementadas en H9; P-17.1 y P-17.4 sin objeto (no hay grupos viejos) | — |
| A8 empate entre quienes SÍ tienen historial y el mismo puntaje | `DECISION_REQUIRED` | Pablo: hoy sigue por fecha de ingreso y número de cupo; P-19 solo decidió sobre quienes no tienen historial |

## Diseño (resumen)
- **Saltos:** organizador → `grupos` `POST /grupos/{id}/inicio` → (fuera de la transacción) `grupos` → `transparencia`
  `GET /reputacion/calificaciones/de-personas` con token de servicio → transacción del inicio en `grupos` (achique,
  reglamento, calendario, periodo 1, `grupo_iniciado`, turnos `REPUTACION`, foto, `turnos_asignados` por outbox).
- **Resiliencia:** 1 s/3 s, circuit breaker propio, sin reintento automático; no se pregunta en reintentos con la misma
  clave ni en grupos que no pueden iniciarse. Si falla: `AP-CU137-01` (o `-02`), **nada** queda escrito.
- **Inconsistencia posible:** ninguna; la consulta remota es una lectura y todo lo que escribe `grupos` es una sola
  transacción.
- **Privacidad:** `transparencia` entrega el puntaje exacto solo a `SERVICIO_GRUPOS`; `grupos` lo congela y solo lo
  muestra a su dueño (búsqueda por su participante). Eventos y bitácoras sin puntajes.

## Cambios de contrato
- `grupos.yaml` 1.0.0 → **2.0.0, INCOMPATIBLE** (REV-11 R11-04: seis operaciones vivas pasan a 410 y la última firma deja de conformar; las rutas conviven deprecadas hasta que app y portal las suelten; el despliegue se coordina con ellos, regla 96.4.3). Agrega: `DetalleDelGrupo.ordenDeCobro` (`OrdenDeCobro`, `MiCalificacion`,
  `FactorDeMiCalificacion`); deprecados `puedeSortear` (siempre false),
  `EntradaGrupo.modalidadTurnos` (ya no obligatorio, ignorado), `SalidaFirmaDeReglamento.grupoConformado` (siempre
  false); P-19: `sorteo` trae también el sorteo de desempate de los grupos por calificación y
  `consultarPaqueteDelSorteo` deja de estar deprecada; **410** con respuesta `Retirada`: `comprometerSorteo`/`revelarSorteo`
  (`AP-CU60-13`), `solicitarPermuta` (`AP-CU62-06`), subastabilidad/elegibilidad/traspaso por subasta (`AP-CU64-07`);
  `iniciarGrupo` documenta `AP-CU137-01/02`.
- `transparencia.yaml` 1.0.0 → 1.1.0 (compatible, solo agrega y depreca): `consultarCalificacionesParaOrden` (+ `CalificacionParaOrden`,
  `FactorDeCalificacion`); `verificarSorteo` vigente (P-19: sorteos históricos y sorteo de desempate).
- Pacto `contratos/pactos/grupos-entregas-turnos-asignados.json` v1 → **v2** (B-56, copia idéntica del de EJEC-10):
  `turnos[].titularUsuarioId`, opcional para el consumidor; `grupos` ya lo emite.

- **H9 (relevo b, 2026-12-02) — endpoints RETIRADOS del contrato y del servicio** (aviso pedido por Pablo): `comprometerSorteo`
  (`POST /grupos/{grupoId}/sorteo`), `revelarSorteo` (`POST /grupos/{grupoId}/sorteo/revelacion`), `solicitarPermuta`
  (`POST /turnos/permutas`), `consultarSubastabilidadDelCupo`, `consultarElegibilidadParaSubasta`,
  `traspasarCupoPorSubasta`, con sus esquemas (`CompromisoDeSorteo`, `RevelacionDeSorteo`, `EntradaCompromiso`,
  `EntradaRevelacion`, `EntradaPermuta`, `SalidaPermuta`, `SubastabilidadDelCupo`, `ElegibilidadParaSubasta`,
  `EntradaTraspasoPorSubasta`, `SalidaTraspasoPorSubasta`) y la respuesta `Retirada`. Campos quitados:
  `DetalleDelGrupo.puedeSortear`, `SalidaFirmaDeReglamento.grupoConformado`, `EntradaGrupo.modalidadTurnos`,
  `EntradaGrupo.permitePermutaDeTurnos` (mandarlos ahora es 400 por lista blanca); `OrdenDeCobro.criterio` solo
  `CALIFICACION`. `grupos.yaml` sigue en 2.0.0 (no se había publicado; descripción reescrita). Sin convivencia por
  decisión de Pablo: **app y portal deben soltar esas rutas y campos antes de desplegar** (regla 96.4.3).

## Inventario para app y portal (otra sesión)
- **App (`apps/movil`)**: retirar `dominio/cu60_sortear_turnos.dart`, `pantalla_sorteo_vista.dart`, `pantalla_turno.dart`
  (revelar), `dominio/cu62_solicitar_permuta.dart` + `pantalla_permuta.dart` (P-19: **conservar** `dominio/cu61_verificar_sorteo.dart` +
  `pantalla_verificar_sorteo.dart` y la ruta `/pasanaku/sorteos/:id/verificar`, enlazada desde `detalle.sorteo.sorteoId`); rutas `/pasanaku/grupos/:id/sorteo`, `/pasanaku/sorteos/:id/verificar`,
  `/pasanaku/sorteos/:id/turno` (`rutas.dart`, `rutas_operacion.dart`, `seccion_del_grupo.dart`); dejar de usar
  `puedeSortear`, `grupoConformado`, `modalidadTurnos`/`SORTEO_ALEATORIO` (`cu20_crear_grupo.dart`,
  `organismos_crear_grupo.dart`, `pantalla_crear_grupo.dart`, `opciones_de_grupo.dart`, `textos.dart`). Nuevo: pantalla
  «Orden de cobro» con `integrantes[].turno`, leyenda por `ordenDeCobro.criterio` y tarjeta «Mi calificación»
  (`ordenDeCobro.miCalificacion`, sin historial = «vas al final»); tras la última firma, el organizador ve «Iniciar»
  (`puedoIniciar`), no «Sortear»; manejar 422 `AP-CU137-01` («no pudimos consultar las calificaciones, reintentá»).
- **Portal/web (`apps/web`, `apps/backoffice`)**: `paginas/publico-sorteos/sorteo-verificacion.ts`,
  `verificadores/verificador-de-sorteo.ts` y sus rutas quedan solo para sorteos históricos; textos de
  `paginas/inicio/secciones/{transparencia,producto}.ts` y `nucleo/explicaciones/explicaciones-operacion.ts` que
  prometen sorteo; e2e `web-verificacion.e2e.ts`. Mostrar el criterio del orden, nunca puntajes.

- **H9 · app y portal (adicional):** dejar de mandar `modalidadTurnos` y `permitePermutaDeTurnos` en el alta
  (`apps/movil/lib/pantallas/pasanaku/pantalla_crear_grupo.dart`, `opciones_de_grupo.dart` los usan); las rutas de
  sorteo/permuta/subasta ahora responden 404, no 410; `apps/backoffice/.../operaciones.json` necesita regenerarse
  (ver A medias).

## Evidencia
H10 (relevo d): `evidencia/h10-s1-m1-traspaso-concurrente.txt` · `h10-s1-m2-cesion.txt` · `h10-s1-m3-permuta.txt` ·
`h10-s1-m4-r7-31.txt` · `h10-s2-m1-seeds.txt` · `h10-s3-m1-simulado.txt` · `h10-s3-m2-movil.txt` · `h10-s4-m1-bajas.txt` ·
`h10-s5-m1-cierre.txt` · `h10-deriva.py`.

```text
$ ./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check
BUILD SUCCESSFUL in 2m 27s
servicios/grupos/build/test-results/test: tests=129 skipped=0 failures=0 errors=0
servicios/grupos/build/test-results/webTest: tests=180 skipped=0 failures=0 errors=0
servicios/grupos/build/test-results/integrationTest: tests=358 skipped=0 failures=0 errors=0
servicios/transparencia/build/test-results/webTest: tests=55 skipped=0 failures=0 errors=0
servicios/transparencia/build/test-results/integrationTest: tests=150 skipped=0 failures=0 errors=0
bo.aportaya.grupos.CU137AsignarOrdenPorCalificacionTest tests="6" failures="0"
bo.aportaya.grupos.CU137FallosYPrivacidadTest tests="7" failures="0"
```
Índice: `evidencia/h1-rama.txt`, `h2-aplicar.txt`, `h2-deriva-final.txt`, `h3-pacto.txt`, `h4-tests-dirigidos-1.txt`
(1.ª corrida, con los fallos esperados del comportamiento retirado), `h5-privacidad-y-jooq.txt`,
`h6-regresion.txt`, `h6-verificar-boveda.txt`, `h6-verificar-criterios.txt`, `h6-gates-python.txt`,
`h6-generados-1.txt`, `h6-generados-idempotencia.txt`, `h6-clientes.txt`, `h9-s4-m1-regresion-y-ci.txt` (relevo b, 14/15),
`h9-s4-m1-cierre-relevo-c.txt` (relevo c: diff semántico del catálogo, `ci_pasos.sh` 15/15 y regresión de `grupos`).

**Prueba de idempotencia del inicio** (dinero: la cuota 1 y los turnos nacen acá): misma clave dos veces → mismo
resultado, 4 turnos, 4 fotos, **1** `grupos.turnos_asignados`, transparencia consultada **1** vez
(`reintentoNoReordena`); otra clave → `AP-CU69-17` sin cambios (`rechazaOtroInicio`). Este trabajo no genera asientos
ni mueve importes; el monto estimado del turno es aporte × cupos, como el sorteo.

## No cubierto
- **H10 (relevo d):** el stack entre servicios no se levantó: la republicación de la cesión (R11H9-03) y la del traspaso
  concurrente (R11H9-02) se verificaron en el outbox de `grupos` con Postgres real, no en `entregas`. La concurrencia se
  probó con dos conexiones a la misma base (dos hilos), no con dos réplicas del servicio. R7-31 se probó contra un doble
  de contrato de garantía 1.5.0 (`src/test/resources/contratos/garantia-1.5.0-restriccion-vigente.json`, procedencia
  `581ca50ba`), no contra el servicio real (su rama no está integrada). En la app: **sin prueba visual** (capturas por
  viewport y tema) de la sección del grupo, del formulario de crear grupo y de la firma; solo pruebas de widget, a11y y
  las de desborde a 360 px que ya existían (regla 95.7: peldaño TESTED, no VERIFIED). El sorteo de desempate en grupos
  sembrados no existe (ver Riesgos).
- **P-19 de punta a punta entre servicios:** la verificación pública del sorteo de desempate se probó con el paquete real
  de `grupos` (`ConsultasRepositorio.paqueteDelSorteo`) y el MISMO átomo que usa `transparencia` (`SorteoVerificable`),
  no con `transparencia` llamando por HTTP a `grupos` en el stack levantado.
- **B-56 contra el consumidor real:** `entregas` de esta rama sigue en v1 (el consumidor v2 está en EJEC-10, sin
  fusionar); acá solo se verificó que la carga lleva el campo y que las pruebas del pacto de `entregas` siguen en verde.
- **Garantía del sorteo de desempate:** compromiso y revelado van en la misma transacción; protege contra cambiar el
  resultado después, no contra quien genera la semilla (la plataforma). El organizador no la elige ni la ve antes.
- **Integración real `grupos` ↔ `transparencia`**: en las pruebas del inicio `transparencia` es un doble declarado
  (`DobleDeCalificaciones`); el cliente real se probó contra un servidor HTTP del JDK y el pacto contra el OpenAPI y la
  ruta (con el caso mockeado). No se levantó el stack (Kafka, gateway, identidad emitiendo el token de servicio).
- **Caída del dependido** (regla 98.8.4): `rechaza iniciar con transparencia apagada` usa el cliente REAL contra un
  puerto donde no escucha nada (conexión rechazada): 422 `AP-CU137-01` en menos de 5 s, sin turnos, periodos ni
  eventos, y la misma clave inicia el grupo cuando vuelve. En el borde HTTP sale 422 con código, nunca 500
  (`GruposInicioYEtapaWebTest`). No se apagó un contenedor de `transparencia` dentro del stack completo.
- **Traza con `correlationId` cruzando servicios**: no capturada.
- Prueba visual: no aplica (sin UI en este alcance).
- Verificación pública de sorteos históricos (CU-61) con `grupos` caído: no cambió en este trabajo; el 500 de REV-5 y
  el `AP-DOM-01` del paquete (B2 de EJEC-8) siguen siendo ajenos y no se corrigieron acá.

- **H9 · P-17.2 contra el consumidor real:** la republicación de `grupos.turnos_asignados` se verificó en el outbox de
  `grupos` (Postgres real); que `entregas` aplique la versión 2 y pague al entrante no se ejercitó (su consumidor v2
  vive en EJEC-10). La versión sale de `traspaso_cupo`. **Corrección (H10.S1.M2, R11H9-03):** esta línea decía que la
  cesión de derecho cambiaba el titular «SIN fila en `traspaso_cupo`»; era falso: `AplicarCesionDeDerecho` SÍ registra
  la fila (`motivo=VENTA`) y por eso suma a la versión, pero no republicaba, así que el traspaso siguiente saltaba una
  versión. Desde H10 la cesión republica el turno del cupo (versión 2 con el comprador; cesión + traspaso → 2 y 3 sin
  hueco). El consumidor sigue escuchando `entregas.derecho_cedido` aunque `entregas` ya no lo emita (D-L2-1); no se
  quitó porque el encargo pidió corregir el comportamiento, no retirar el consumidor.
- **H9 · stack completo:** no se levantó (gateway, identidad, Kafka); app y portal no se probaron contra el contrato
  nuevo.

## Desvíos del plan
- **H10 (relevo d):** (1) `apps/movil`: además de los archivos nombrados en el encargo se tocaron los que solo existían
  para el flujo retirado o consumían un campo quitado (lista completa en «Archivos de `apps/movil` tocados»), y se creó
  `dominio/paquete_del_sorteo.dart` para conservar `paqueteDelSorteoProvider` (CU-61). (2) `packages/simulado`: se
  agregó el ejemplo faltante de `consultarCalificacionesParaOrden` (operación de H3 de este trabajo); el de
  `aportes/emitirAvisoDePagoSimulado` (ajeno) no se commiteó. (3) Seeds de volumen: parcheados solo en sus bloques
  (deriva preexistente del generador). (4) `SorteoDelDetalle.estado` pasó a solo `REVELADO` (R11H9-07); rompió un
  ejemplo del simulado que se regeneró. (5) Se regeneró `operaciones.json` del backoffice y el catálogo de auditoría con
  sus scripts oficiales (derivados del contrato; solo cambian operaciones de `grupos`). (6) Bases y procesos: Postgres
  descartable en `:5433` (contenedor `pg5433`), `dockerd` local, Flutter 3.44.8 en `$HOME/flutter`, yarn 4.18.0 bajado
  de npm porque corepack no llega a `repo.yarnpkg.com`.
- **Sesión de nube (H8):** Docker no estaba corriendo; se levantó `dockerd` en el contenedor, `postgres:16`,
  `apache/kafka:3.8.1` y `testcontainers/ryuk` se bajaron de `mirror.gcr.io` (Docker Hub respondió 429) y se
  re-etiquetaron; `generateJooq` se alimentó con un Postgres en `127.0.0.1:5433` con `sql/aplicar.sql` (rc 0), como la CI;
  `TESTCONTAINERS_RYUK_DISABLED=true`. Se trabajó en un worktree (`/home/user/ejec11`) porque el checkout principal
  tenía `gradlew.bat` marcado como modificado por renormalización de fin de línea (guardado en `git stash`, no tocado).
- **H8.S1.M2:** dos pruebas de CU-69 asumían el comportamiento anterior (sin sorteo tras iniciar; CU-60 pudiendo
  comprometer después). Clasificación `TEST_BUG` por cambio intencional: `CU69FirmaYSorteoTest` ahora exige que el
  detalle traiga el sorteo REVELADO; `CU69AceptacionDelReglamentoTest` sigue exigiendo `AP-CU60-05` con 7 firmas y ahora
  exige `AP-CU60-02` con 8 sin alterar el sorteo del inicio (gherkin de CU-69 ajustado igual). `sinHistorialAlFinal`
  pasaba por azar (50 %) afirmando el orden por fecha: ahora exige el orden de la permutación publicada.
- **H8.S3.M1:** `CU69IngresoCerradoTest` llegó a 301 líneas (gate de 300) por el constructor ampliado en M1; se acortó con
  imports.
- **H8.S1.M3:** se tocaron CU-61 y `transparencia.yaml` (descripción y `deprecated`) además de lo previsto: la
  verificación pública es el mecanismo existente que P-19 pide reusar.
- **A6 (no previsto):** se quitó la conformación automática en la última firma (`CU69FirmarReglamento`): sin sorteo,
  ese camino dejaba grupos sin orden y sin cuota 1. Microtarea H4.S1.M7.
- **Pacto (no previsto):** H3.S1.M4, exigido por la regla 98.1.4.
- Se partieron archivos por el gate de 300 líneas: `EventoDeInicio` (sale de `CU69IniciarGrupo`), `OrdenDeCobro` (sale
  de `ConsultarDetalleDelGrupo`), `OperacionesRetiradas`, y el test de CU-137 en `BaseDeCU137` + dos clases.
- Se borró `web/SorteoDelGrupo.java` y su prueba `SorteoDelGrupoTest` (justificado: solo traducía las dos rutas
  retiradas; los 410 tienen su prueba nueva). Se reescribieron `TurnosControllerWebTest` y 5 casos de
  `GruposSubastaWebTest`, y 3 criterios de CU-69 (con su gherkin): describían el comportamiento retirado.
- **Fuera de `servicios/`/`docs/`:** cifras citadas en `README.md` y `planes/*.md` (gate de bóveda), el JSON
  **generado** `apps/backoffice/.../operaciones.json` (gate de catálogo de operaciones; ningún archivo de código de
  `apps/**`), `scripts/modelo.py` (lista append-only), `sql/50_verificacion/prueba_humo.sql` (55 → 56 selladas),
  barriles Dart versionados de `grupos` y `transparencia`.
- Deriva ajena **no** incorporada: `generar_boveda.py` y los barriles Dart de otros servicios traían cambios de otras
  sesiones (módulos 01, 04, 06, 09, 10); se revirtieron, solo quedaron las notas de `calificacion_turno`.
- Por error, un `git stash` momentáneo durante una regresión en segundo plano; esa corrida se descartó y se repitió.

- **H9 (relevo b):** se trabajó en el worktree `.wt-ejec11` (el checkout principal tenía otra vez `gradlew.bat`
  marcado por fin de línea; se guardó con `git stash push -m "gradlew.bat EOL artefacto del checkout"` y no se tocó;
  `git checkout --` fue rechazado por el clasificador). `dockerd` levantado en el contenedor, imágenes de
  `mirror.gcr.io`, Postgres descartable en `127.0.0.1:5433` para jOOQ, `TESTCONTAINERS_RYUK_DISABLED=true`.
- **H9 · alcance ampliado (registrado):** además de lo listado en el plan se quitaron `permitePermutaDeTurnos`
  (contrato, CU-20, `configuracion_grupo`), `turno.descuento_subasta`, `turno.permutado_con_turno_id`, el estado
  `PERMUTADO`, `Consultas.permitePermuta`/`grupoDelTurno` y el cliente de la cuota 1 (`PrimerAportePorHttp`): eran
  caminos de permuta/subasta/sorteo que quedaban muertos.
- **H9 · NO se estrechó `ck_grupo_modalidad_turnos`** (estaba en el plan): 7 servicios fuera del lote insertan
  `SORTEO_ALEATORIO` en sus fixturas; estrecharlo rompía sus pruebas. Queda en Pendiente como coordinación.
- **H9 · seeds de volumen:** se aplicó al texto de `seeders/volumen/*.json` la misma transformación que a
  `seeders/dev` en vez de regenerarlos con `generar_volumen_dev.py` (Faker 40.43.0): la regeneración traía deriva
  ajena (por ejemplo `fecha_nacimiento` y campos de garantía que otras sesiones agregaron a `seeders/dev`).
- **H9 · bóveda:** `generar_boveda.py` volvió a traer deriva de los módulos 01, 04, 06, 09 y 10 (incluidos enlaces a
  `subasta_cupo` de `entregas`); se revirtió y se ajustaron a mano solo las notas del módulo 02 y los índices
  globales (`_Entidades.md` 328→327, `_Relaciones.md` 668→663). Cifras citadas 364→363 tablas y 342→341 entidades en
  `README.md` y `planes/*.md` (gate de cifras).
- **H9 · fuera de `servicios/grupos`:** `scripts/generar_postman.py` (quitado el paso `comprometerSorteo` del
  recorrido), Postman y catálogos de datos y de operaciones de `servicios/auditoria` regenerados, `docs/**`,
  `sql/**`, `seeders/**`. `scripts/ciclo_central_recorrido.py` NO se tocó (es de otra sesión; queda en Pendiente).
- **H9 · pruebas BORRADAS por ser solo de la compatibilidad eliminada**, una por una (métodos en
  `evidencia/h9-s2-m2-casos-borrados.txt` y `h9-s2-m3-campos-quitados.txt`): `CU60Test` (12), `CU60SnapshotTest` (10;
  `snapshotInmutable` se **portó** a `CU137DesempateSorteadoTest`), `CU60RequisitosTest` (4), `CU62Test` (11),
  `CU64SubastaTest` (9), `PrimerAportePorHttpTest` (8), `web/TurnosControllerWebTest` (**2**: el 410 y `sinSesion`;
  corregido en H10 por R11H9-N1), `web/GruposSubastaWebTest` (5),
  `GruposOrdenDeCobroWebTest.sorteoRetirado` y `.grupoSorteado`, `GruposControllerWebTest.modalidadFueraDelContrato`
  (reemplazada por `elOrdenNoSeElige`), `CU137FallosYPrivacidadTest.sorteadoAntesConservaSuOrden`,
  `CU69AceptacionDelReglamentoTest.elServidorExigeLaVersionVigenteParaSortear`. `TurnosAsignadosRepositorioTest` se
  **reescribió** (probaba la publicación al revelar CU-60; ahora prueba el repositorio en correcto/límite/inválido).
  Aserciones sobre campos quitados se reemplazaron por su observable (`estadoDelGrupo == ABIERTO_A_INSCRIPCION`).
  Faltaba (R11H9-N1): en H8 se borró `OrdenPorCalificacionTest.sinHistorialYEmpates` (desempate de quienes no tienen
  historial por fecha de ingreso y cupo); lo reemplazan las pruebas de P-19 (`OrdenPorCalificacionTest` 9/9 y
  `CU137DesempateSorteadoTest`), porque P-19 cambió esa regla por el sorteo.
- **H9 · fallos encontrados y clasificados:** 5 `TEST_BUG` por este cambio (test portado con 3 cupos; 3 en CU-20 web
  e integración; `CU69IngresoCerradoTest` con la columna quitada, que la corrida dirigida de M4 no cubría). Ningún
  `PRODUCT_BUG`.

- **H9 · relevo c (2026-12-02):** Pablo autorizó tocar solo el JSON generado del catálogo de operaciones de
  `apps/backoffice`. Se regeneró con `scripts/generar_catalogo_operaciones.py` (sin edición a mano); el generador
  también reescribe `flujos.json` y `catalogo-operaciones.json`, que quedaron sin cambios. Commit `eed0468ff`.
- `ci_pasos.sh` **no está versionado** (vivía en el worktree `.wt-ejec11` del relevo b): se reconstruyó en el
  scratchpad de la sesión con los 15 comandos literales registrados en `evidencia/h9-s4-m1-regresion-y-ci.txt`.
- Entorno: el checkout principal volvió a marcar `gradlew.bat` por fin de línea; se guardó en `git stash` y se trabajó
  en el worktree `/home/user/ejec11`. La 1.ª regresión falló en `generateJooq` (ENVIRONMENT: sin Postgres en 5433); se
  levantó `dockerd` y un Postgres 16 descartable con `sql/aplicar.sql` (rc 0), como en el relevo b, y se repitió.
- `plan_status.py` contaba H9.S1.M2 como `TODO` porque su celda de estado (HECHO) citaba la salida literal «TODO OK»;
  se reescribió como «ambos verificadores OK». El estado no cambió.

## Coordinación
- EJEC-9 va a historizar `puntaje_reputacion`/`componente_score` (`vigente_hasta`). La ruta nueva lee el puntaje con
  `ReputacionRepositorio.puntajeDe(usuario)` (el mismo que usa CU-71/`ConsultarPuntaje`) y los factores por
  `componentesDe(puntajeId)`; cuando EJEC-9 agregue `vigente_hasta IS NULL` a `puntajeDe`, la ruta queda correcta sin
  más cambios. No se tocó CU-71 ni esas tablas.

- **Backoffice (trabajo del backoffice, no se tocó):** ninguna pantalla de `apps/backoffice/src` referencia las
  operaciones eliminadas. Solo el comentario JSDoc de `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12`
  menciona `POST /turnos/permutas` entre los endpoints de la persona participante; conviene actualizar ese texto.
- **App móvil (fuera del lote, ya listado en «Inventario para app y portal»):** `apps/movil` sigue usando sorteo,
  permuta y los campos quitados (`cu60_sortear_turnos.dart`, `cu62_solicitar_permuta.dart`, `cu20_crear_grupo.dart`,
  `pantalla_permuta.dart`, `pantalla_sorteo_vista.dart`, entre otros).

## Riesgos residuales y deuda
- El puntaje exacto ajeno ahora sale de `transparencia` hacia `grupos` (solo servicio) y se persiste en `grupos`: más
  superficie de datos sensibles; mitigado por rol de servicio, respuesta mínima al dueño y tabla sin UPDATE/DELETE.
- ~~`CU60Sortear` sigue invocable a nivel de aplicación~~ — falso desde H9 (R11H9-08): la clase se borró (H9.S2.M2).
- ~~Clientes con versiones viejas que manden `modalidadTurnos` siguen funcionando, pero el valor se ignora~~ — falso
  desde H9 (R11H9-08): un alta con `modalidadTurnos` responde **400** (campo no declarado, H9.S2.M3). La app se
  corrigió en H10.S3.M2; clientes viejos fuera del monorepo reciben 400.
- **R11H9-06 (H10):** una base DEV creada con el esquema anterior conserva lo retirado (`solicitud_permuta`,
  `turno.descuento_subasta`, `turno.permutado_con_turno_id`, `configuracion_grupo.permite_permuta_turnos`, `PERMUTADO` en
  `ck_turno_estado`, y desde H10 `PERMUTA_TURNOS` en `ck_acuerdo_tipo`) porque `aplicar.sql` crea, no contrae. El
  mecanismo declarado es crear la base desde cero (`sql/README.md`): **hay que recrear las bases DEV compartidas
  (Coolify/TEST)** al integrar esta rama; si no, la base y la fuente quedan divergentes (regla 97.2). Esta sesión no
  tocó ninguna base compartida.
- **H10 · deriva preexistente del volumen:** `scripts/generar_volumen_dev.py` sobre HEAD sin cambios ya produce
  12 archivos distintos de los versionados (348 líneas: cambios de otras sesiones en `seeders/dev/02..14`, p. ej.
  `solo_si_vacia` en el fondo de garantía). H10.S2.M1 aplicó al volumen solo sus bloques; regenerar el volumen completo
  queda para el dueño de los seeders.
- **H10 · el grupo demo sembrado no tiene sorteo de desempate:** `/inicio` siempre deja un sorteo REVELADO; el seed no,
  porque uno armado a mano no verificaría con `DesempateSorteado`. Con seis integrantes con historial y puntajes
  distintos el orden sale entero de la foto, pero el detalle de esos grupos no muestra «Ver el orden de cobro».
- **H10 · `ci_pasos.sh` (R11H9-08):** no está versionado (se reconstruye con los 15 comandos de `ci.yml`) y no cubre el
  job de front; desde H10 el cierre corre además `yarn test:front` y las cuatro verificaciones de la app.

- **H9:** sin `ck_grupo_modalidad_turnos` estrecho, una fila con `SORTEO_ALEATORIO` todavía la acepta la base (solo
  las crean fixturas de otros servicios; ningún camino de `grupos` la escribe). El orden de un grupo así igual lo fija
  `/inicio` por calificación.
- ~~**H9:** la cesión de derecho cambia el titular de un cupo sin republicar `turnos_asignados`~~ — corregido en
  H10.S1.M2 (R11H9-03): ahora republica.

## Decisiones y ambigüedades (a confirmar con Pablo)
- **H10 · R11H9-02:** el perdedor de dos traspasos simultáneos recibe AP-CU64-06 (ya no es titular) o AP-CU64-01 si no
  hay titular que comprobar (CU-66). Supuesto: no hace falta un código nuevo («el cupo cambió de titular»).
- **H10 · R7-31:** con `montoQueLaLevanta: null` la persona queda restringida y el detalle de AP-CU68-01 va sin monto
  (no se suman monedas ni se elige una); `porMoneda` se lee pero no se le pasa a la app. Supuesto a confirmar: si la app
  debe mostrar la deuda por moneda, hace falta ampliar el detalle del error en `grupos.yaml`.
- **H10 · detalle del grupo en la app:** el botón «Ver el orden de cobro» abre la verificación pública del sorteo de
  desempate (`/pasanaku/sorteos/{id}/verificar`) en vez de la pantalla de sorteo retirada. Supuesto de UX.
- **H10 · seeds:** el grupo demo se siembra sin sorteo de desempate (todos con historial y puntajes distintos).
- REV-11 R11-01 (sin nadie con historial, el organizador cobra primero porque entró primero y tiene el cupo 1) y R11-05
  (A3/A7): **no se tocaron**; la orquestadora las consulta con el usuario. R11-09 (0.00 con historial antes que sin
  historial) es el literal de la regla: documentado como intencional en ADR-059 y CU-137.
- A1 **resuelta por P-19** (Pablo, 2026-12-02, vinculante): entre quienes no tienen historial manda un sorteo verificable
  (el de CU-60/CU-61, `DesempateSorteado`), no la fecha de ingreso; el organizador sin posición especial. Esto también
  resuelve P-19b. R11-01 de REV-11 (organizador primero sin historial) queda cerrado por esta decisión.
- A2 permuta y subasta retiradas para todos los grupos, también los sorteados antes.
- A3 `DECISION_REQUIRED` traspaso ordinario y turno temprano.
- A4 (reemplazada por P-19) CU-61 y el paquete del sorteo **dejan de estar deprecados**: verifican también el sorteo de
  desempate de cada inicio, que baraja el plantel completo y no expone puntajes ni quién tiene historial (A9).
- A9 (supuesto de esta sesión, confirmar con Pablo): se quitó `deprecated` de `consultarPaqueteDelSorteo` y
  `verificarSorteo` sin subir versión mayor (cambio compatible; `grupos.yaml` 2.0.0 y `transparencia.yaml` 1.1.0 aún no
  se publicaron). (La frase que seguía, sobre `CU60Sortear`, quedó sin objeto: la clase se borró en H9, R11H9-08.)
- A8 `DECISION_REQUIRED`: empate con historial y mismo puntaje sigue por fecha de ingreso (ver Pendiente).
- A5 el orden se fija antes de la cuota 1 y de la aceptación de la versión nueva del reglamento.
- A6 la última firma ya no conforma el grupo.
- A7 `DECISION_REQUIRED` grupos CONFORMADO sin sorteo al 2026-12-02.
- **H9 (decisiones de Pablo del 2026-12-02, aplicadas):** un solo modelo; P-17.2 el entrante hereda el turno; P-17.3
  solo `/inicio` conforma. Supuestos de esta sesión: (a) la versión del turno es `1 + traspasos del cupo` (sin
  columna nueva); (b) heredar no exige calificación igual o mejor (P-17.2 no pone condición); (c) `grupos.yaml` se
  mantiene en 2.0.0 porque no se publicó; (d) las notas CU-60 y CU-62 quedan como históricas («Quitado») y el
  verificador las lista como «pendientes de implementar». Confirmar (c) y (d) con Pablo.
