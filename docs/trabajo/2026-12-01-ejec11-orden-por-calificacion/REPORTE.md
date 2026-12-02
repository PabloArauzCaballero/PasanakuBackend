> **AVANCE: 37 / 37 — 100 %.** H8 (decisión P-19 de Pablo y B-56) cerrado en la sesión de nube del 2026-12-02: regresión `--rerun-tasks` de `grupos` y `transparencia` en verde y `ci_pasos.sh` «FALLOS: ninguno». Peldaño del trabajo: **TESTED** (sin recorrido del stack completo; ver «No cubierto»). Quedan abiertas solo decisiones de negocio (A3, A7, P-17.1..4, A8).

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

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| A3 traspaso ordinario (CU-64) lleva el turno al entrante | `DECISION_REQUIRED` | Pablo: ¿se limita a quien tenga calificación igual o mejor? |
| A7 grupos CONFORMADO sin sorteo al 2026-12-02 | `DECISION_REQUIRED` | Pablo: asignarles orden por calificación (operación de backoffice) o cancelarlos |
| App y portal | TODO (otra sesión) | Inventario abajo |
| Contracción (borrar `CU60Sortear`, `CU62Permutar`, `CU64TraspasoPorSubasta`, `solicitud_permuta`; **ya no** `sorteo_turnos` ni `snapshot_sorteo`, que desde P-19 guardan el sorteo de desempate) | TODO | Cuando app y portal suelten las rutas 410 (regla 98.1.3) |
| P-17.1..P-17.4 (A2 permuta/subasta en grupos ya sorteados, A3 traspaso, A6 la última firma no conforma, A7 grupos CONFORMADO sin sorteo) | `DECISION_REQUIRED` | Pablo. Comportamiento actual intacto en esta sesión |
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

## Evidencia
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
`h6-generados-1.txt`, `h6-generados-idempotencia.txt`, `h6-clientes.txt`.

**Prueba de idempotencia del inicio** (dinero: la cuota 1 y los turnos nacen acá): misma clave dos veces → mismo
resultado, 4 turnos, 4 fotos, **1** `grupos.turnos_asignados`, transparencia consultada **1** vez
(`reintentoNoReordena`); otra clave → `AP-CU69-17` sin cambios (`rechazaOtroInicio`). Este trabajo no genera asientos
ni mueve importes; el monto estimado del turno es aporte × cupos, como el sorteo.

## No cubierto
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

## Desvíos del plan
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

## Coordinación
- EJEC-9 va a historizar `puntaje_reputacion`/`componente_score` (`vigente_hasta`). La ruta nueva lee el puntaje con
  `ReputacionRepositorio.puntajeDe(usuario)` (el mismo que usa CU-71/`ConsultarPuntaje`) y los factores por
  `componentesDe(puntajeId)`; cuando EJEC-9 agregue `vigente_hasta IS NULL` a `puntajeDe`, la ruta queda correcta sin
  más cambios. No se tocó CU-71 ni esas tablas.

## Riesgos residuales y deuda
- El puntaje exacto ajeno ahora sale de `transparencia` hacia `grupos` (solo servicio) y se persiste en `grupos`: más
  superficie de datos sensibles; mitigado por rol de servicio, respuesta mínima al dueño y tabla sin UPDATE/DELETE.
- `CU60Sortear` sigue invocable a nivel de aplicación (sin ruta HTTP) hasta la contracción.
- Clientes con versiones viejas que manden `modalidadTurnos` siguen funcionando, pero el valor se ignora.

## Decisiones y ambigüedades (a confirmar con Pablo)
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
  se publicaron). `CU60Sortear` (sin ruta HTTP) ya no puede comprometer un sorteo en un grupo iniciado (`AP-CU60-02` por
  `uq_sorteo_grupo`).
- A8 `DECISION_REQUIRED`: empate con historial y mismo puntaje sigue por fecha de ingreso (ver Pendiente).
- A5 el orden se fija antes de la cuota 1 y de la aceptación de la versión nueva del reglamento.
- A6 la última firma ya no conforma el grupo.
- A7 `DECISION_REQUIRED` grupos CONFORMADO sin sorteo al 2026-12-02.
