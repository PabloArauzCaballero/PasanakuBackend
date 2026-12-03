# Plan — EJEC11 · El orden de cobro se decide por la calificación, no por sorteo

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec11-orden-por-calificacion`
  (desde `origin/claude/mvp-ejec8-apertura-periodo` `54cfb980`, que ya trae `dev` `da44e755`).
- Predecesor: EJEC8 (`CU69IniciarGrupo.java:136`, `CalendarioDelGrupoRepositorio`), decisión del usuario
  2026-12-01/02 registrada en `claude/nice-mayer-29szbv` · `docs/trabajo/2026-12-01-mvp-ciclo-central/INVENTARIO.md`
  §C3b (R-01, R-03).
- Resultado observable: cuando el organizador inicia un grupo (`POST /grupos/{id}/inicio`), en la misma transacción
  quedan creados los turnos ordenados por el puntaje interno de reputación (mejor primero; sin historial al final;
  empate por fecha de ingreso), con `criterio_asignacion = 'REPUTACION'` y una foto inmutable del puntaje usado por
  cada cupo. Cada integrante ve en `GET /grupos/{id}/detalle` el orden de todos, que el criterio fue la calificación,
  y SOLO su propio puntaje con sus factores. El sorteo, la permuta y la subasta responden 410 con código estable.
- Kill-test: iniciar un grupo de 3 con puntajes 80 / sin historial / 95 y leer `grupos.turno`: si el orden no es
  95 → 80 → sin historial, o si `GET …/detalle` de un integrante trae el puntaje de otro, no está hecho.

## Alcance
- IN: `servicios/grupos/**` (inicio + asignación + foto + detalle + retiros 410), lo mínimo en
  `servicios/transparencia/**` (ruta de SOLO SERVICIO con el puntaje vigente y sus factores por persona),
  contratos `grupos.yaml` / `transparencia.yaml`, Postman y catálogo de operaciones regenerados, clientes
  Angular/Dart regenerados (no versionados: se prueba que generan), `docs/**` (ADR-059, CU-60/61/62/64/69 y el CU
  nuevo, entidades, Restricciones, flujos), `sql/` generado, `scripts/modelo.py` (lista append-only), este directorio.
- OUT: `apps/**` (salvo el JSON GENERADO del catálogo de operaciones que el gate de CI exige regenerar; se declara),
  `servicios/entregas/**` (su subasta y venta de turnos ya están retiradas: `EntregasController.java:130-203`),
  `servicios/aportes/**`, borrar tablas o código del sorteo (contracción posterior, regla 97.3.5), CU-64 traspaso
  ordinario (decisión de negocio abierta, ver A3).
- Ambigüedades registradas (a confirmar con Pablo):
  - A1. **Sin historial, entre ellos**: por fecha de ingreso al grupo (supuesto del usuario, §C3b), y si la fecha
    empata, por el número de cupo previo (orden de llegada que ya tenía el grupo). Confirmar con Pablo.
  - A2. **Grupos ya sorteados y permuta/subasta**: la regla 6 dice «el orden es inamovible tras iniciar»; se aplica a
    TODOS los grupos (el producto ya no tiene permuta ni subasta), incluidos los que se sortearon antes. Los turnos
    ya asignados no se tocan (regla 8). Confirmar con Pablo.
  - A3. **Traspaso ordinario de cupo (CU-64)**: transfiere el cupo con su turno a otra persona; no es permuta ni
    subasta y la decisión no lo nombra. Se deja como está y se registra `DECISION_REQUIRED`: ¿un traspaso puede
    llevar a alguien de bajo puntaje a un turno temprano?
  - A4. **Verificación pública CU-61**: se conserva SOLO para los sorteos históricos (lectura), deprecada; no hay
    sorteos nuevos. La verificación del orden nuevo es el detalle del integrante (orden + criterio + su foto).
  - A6. **La última firma ya no conforma el grupo** (descubierto en ejecución): con todos los cupos ocupados el grupo
    queda ABIERTO y listo para iniciar; el único paso a CONFORMADO es `/inicio` («el orden se congela al iniciar
    el grupo (CU-69 inicio)»). Ese camino tampoco emitía `grupo_iniciado` ni abría la cuota 1. Confirmar con Pablo.
  - A7. **`DECISION_REQUIRED`**: grupos que al 2026-12-02 ya están CONFORMADO **sin** sorteo no tienen camino para
    obtener orden (el sorteo se retiró). Decidir con Pablo si se les asigna por calificación con una operación de
    backoffice o se cancelan.
  - A5. **Precondiciones que el sorteo exigía** (firma de la versión nueva del reglamento y cuota 1 pagada,
    R-GRP-20): el orden se congela al iniciar, ANTES de ambas. Se registra en el ADR como consecuencia; la cuota 1
    sigue naciendo al iniciar y el resto de R-GRP-20 (no se entrega sin plata) sigue en `entregas`.

## Descubrimiento (hechos con ruta)
- Inicio: `CU69IniciarGrupo.iniciar` (`servicios/grupos/.../aplicacion/CU69IniciarGrupo.java:73-137`), idempotente por
  renglón de historial derivado de la clave; achica, publica reglamento, genera calendario, abre el periodo 1 (EJEC8)
  y emite `grupos.grupo_iniciado` por outbox.
- Sorteo: `CU60Sortear` crea los turnos con `criterio_asignacion='SORTEO'` (`SorteoRepositorio.crearTurnos`,
  `:139-160`) y emite `grupos.turnos_asignados` (`PublicacionDeTurnos`), que consume `entregas`.
- `turno.criterio_asignacion VARCHAR(25)` sin CHECK (`sql/10_tablas/02_grupos_turnos/turno.sql:12`); la ficha ya
  contempla «reputación» (`docs/entidades/02_grupos_turnos.md:390`). `grupo.modalidad_turnos` ya admite
  `POR_REPUTACION` (`grupo.sql:39`), pero `CreacionRepositorio.java:113` escribe siempre `SORTEO_ALEATORIO`.
- Transparencia: el puntaje vive en `transparencia.puntaje_reputacion` + `componente_score`; se BORRA y reescribe al
  recalcular (`ReputacionRepositorio.borrarPuntaje`, `:191`), así que la foto tiene que copiarse a `grupos`.
  Patrón de ruta de solo servicio: `consultarEtapasDePersonas` (`RutasDeEtapas.java:126`, `@Permiso("SERVICIO_GRUPOS")`),
  cliente `EtapasPorHttp` con `ClienteConCircuito` (1 s conexión / 3 s lectura, circuit breaker) y token de servicio.
- Retiro con 410: `OperacionRetirada` (`plataforma/comun-dominio/.../OperacionRetirada.java`), respuesta `Retirada`
  en `entregas.yaml:1111`. `entregas` ya retiró subasta y venta de turnos (`EntregasController.java:130-203`).
- Esquema: fuente única `docs/entidades/*.puml` + `docs/Restricciones.md` → `python3 scripts/generar_ddl.py`
  (`sql/README.md`). jOOQ se genera introspeccionando la base viva en `127.0.0.1:5433`.

## H1 — Decisión registrada
**CA:** Dado el cambio de regla, cuando alguien lee la bóveda, entonces encuentra el ADR aceptado con contexto,
decisión, motivo, alternativas, consecuencias y cómo se verifica, y los CU afectados apuntan a él.
**DoD:** `python3 scripts/verificar_boveda.py` → `TODO OK`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Rama desde EJEC8 | la rama contiene `54cfb980` | `git merge-base --is-ancestor 54cfb980 HEAD` → rc 0 | HECHO (`evidencia/h1-rama.txt`) |
| H1.S1.M2 | ADR-059 aceptada | 6 secciones + estado aceptada + índice | `verificar_boveda.py` → TODO OK | HECHO (`evidencia/h6-verificar-boveda.txt`) |

## H2 — Esquema: la foto de la calificación
**CA:** Dado un grupo iniciado, cuando se consulta la base, entonces existe una fila de foto por cupo con el puntaje
usado (o sin historial), sus factores y el orden; la fila no admite UPDATE ni DELETE con el rol `svc_grupos`.
**DoD:** `generar_ddl.py` regenera `sql/`; `aplicar.sql` en Postgres 16 real rc 0; deriva modelo↔base↔jOOQ en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Tabla `calificacion_turno` en puml + Restricciones (R-GRP-21) + ficha + append-only | `sql/10_tablas/02_grupos_turnos/calificacion_turno.sql` generado | `python3 scripts/generar_ddl.py && git status sql/` | HECHO (`calificacion_turno.sql` generado; 2.ª corrida idempotente, `evidencia/h6-generados-idempotencia.txt`) |
| H2.S1.M2 | Aplicar y verificar deriva | `aplicar.sql` rc 0; `verificaciones.sql` sin FALLA; jOOQ genera la tabla | `psql -f aplicar.sql`; `./gradlew :servicios:grupos:generateJooq` | HECHO (`evidencia/h2-aplicar.txt`: rc 0, humo 0 FALLA, 56 selladas, `svc_grupos` INSERT sí / UPDATE-DELETE no; jOOQ `CalificacionTurno`, `evidencia/h5-privacidad-y-jooq.txt`) |

## H3 — `transparencia`: el puntaje vigente para ordenar (solo servicio)
**CA:** Dado `SERVICIO_GRUPOS`, cuando pide la calificación de N personas, entonces recibe por cada una
`tieneHistorial`, el puntaje, la versión del modelo, la fecha de cálculo y los factores; una sesión de persona
recibe 403.
**DoD:** prueba de integración contra Postgres real + prueba web de la ruta (403 a PARTICIPANTE) + pacto en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Contrato `consultarCalificacionesParaOrden` en `transparencia.yaml` (1.1.0) | ruta `[CONTRATO · SOLO SERVICIO]`, 1..60 personas | `./gradlew :servicios:transparencia:compileJava` rc 0 | HECHO (regresión `evidencia/h6-regresion.txt`) |
| H3.S1.M2 | Caso `ConsultarCalificacionesParaOrden` + `RutasDeCalificaciones` | con historial: puntaje y factores; sin historial: nulos y lista vacía | `integrationTest --tests '*CalificacionesParaOrden*'` 3/3 | HECHO (`evidencia/h6-regresion.txt`) |
| H3.S1.M3 | Matriz negativa de la ruta | PARTICIPANTE/ORGANIZADOR/SOPORTE/AUDITORIA_LEER/SERVICIO_ENTREGAS → 403; sin token → 401; vacío/no UUID → 400 | `webTest` `CalificacionesParaOrdenWebTest` 4/4 | HECHO |
| H3.S1.M4 | *(agregada en ejecución, regla 98.1.4)* Pacto `grupos-transparencia-calificaciones.json` con prueba consumidor y productor | cliente real y ruta real cumplen el pacto | `contractTest` grupos 3/3 + `webTest` productor | HECHO (`evidencia/h3-pacto.txt`) |

## H4 — `grupos`: el inicio asigna el orden por calificación
**CA:** Dado un grupo listo para iniciar, cuando el organizador lo inicia, entonces los turnos quedan
creados en el orden mejor → peor, sin historial al final, empate por fecha de ingreso, con su foto; reintentar con
la misma clave no reordena; si `transparencia` no responde, el inicio falla con `AP-CU137-01` y no cambia nada.
**DoD:** `./gradlew :servicios:grupos:integrationTest --tests '*CU137*'` verde con Postgres real y `svc_grupos`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Átomo `OrdenPorCalificacion` (puro) | orden, empate, sin historial al final, desempate estable | `OrdenPorCalificacionTest` 5/5 | HECHO |
| H4.S1.M2 | Puerto `CalificacionesParaOrden` + `CalificacionesPorHttp` | vacío ante 403/5xx/caída/demora/respuesta incompleta/sin credencial | `CalificacionesPorHttpTest` 6/6 (servidor HTTP real del JDK) | HECHO |
| H4.S1.M3 | `CU137AsignarOrdenPorCalificacion` dentro del inicio: turnos + foto + `turnos_asignados` | criterios del CU en verde | `CU137AsignarOrdenPorCalificacionTest` 6/6 + `CU137FallosYPrivacidadTest` 7/7 | HECHO |
| H4.S1.M4 | Fallo limpio: transparencia caída o plantel que cambió | `AP-CU137-01`/`-02`, grupo sigue ABIERTO, 0 turnos/periodos/eventos | mismo test | HECHO |
| H4.S1.M5 | Grupos ya sorteados intactos | turnos `SORTEO` no cambian, sin foto, sin consulta | mismo test | HECHO |
| H4.S1.M6 | Alta de grupo con `modalidad_turnos = 'POR_REPUTACION'` | CU-20 guarda POR_REPUTACION | `CU20ModalidadTest` 1/1 | HECHO (`evidencia/h6-regresion.txt`) |
| H4.S1.M7 | *(agregada en ejecución, A6)* La última firma ya no conforma el grupo | firma deja ABIERTO, sin periodos ni turnos; el inicio asigna turnos | `CU69FirmaYSorteoTest` 5/5, `CU69AceptacionDelReglamentoTest` | HECHO (regresión) |

## H5 — Contrato `grupos.yaml`: el integrante ve el orden y su propia calificación
**CA:** Dado un integrante, cuando pide el detalle de un grupo iniciado, entonces ve `ordenDeCobro.criterio` y el
turno de cada uno, y `ordenDeCobro.miCalificacion` con SOLO su puntaje y factores; ninguna respuesta trae el
puntaje de otro. `comprometerSorteo`, `revelarSorteo`, `solicitarPermuta` y las tres rutas de subasta → 410.
**DoD:** `webTest` del detalle y de los 410 en verde; matriz negativa (otro integrante, no integrante, sin token).
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `OrdenDeCobro` + `MiCalificacion` en el detalle; `puedeSortear`/`sorteo`/`modalidadTurnos`/`grupoConformado` deprecados (1.1.0) | contrato compila y el detalle los llena | `GruposOrdenDeCobroWebTest` 5/5 + `CU137FallosYPrivacidadTest` (detalle) | HECHO |
| H5.S1.M2 | 410 en sorteo (AP-CU60-13), permuta (AP-CU62-06) y subasta (AP-CU64-07) | 410 con código, sin efecto | `GruposOrdenDeCobroWebTest`, `TurnosControllerWebTest` 2/2, `GruposSubastaWebTest` 5/5 | HECHO |
| H5.S1.M3 | Matriz negativa de privacidad | el puntaje ajeno no aparece en detalle, evento ni log | `CU137FallosYPrivacidadTest` (detalle de 2 integrantes, eventos) + `evidencia/h5-privacidad-y-jooq.txt` | HECHO |

## H6 — Documentación, generados y gates
**CA:** Dado el cambio, cuando corren los gates de CI, entonces todos pasan y los generados no tienen deriva.
**DoD:** salidas literales en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | CU-137 nuevo + CU-60/61/62/64/69 + entidades + Restricciones (R-GRP-21) + flujos + ADR-059 | sin wikilinks rotos | `verificar_boveda.py` → TODO OK | HECHO (`evidencia/h6-verificar-boveda.txt`) |
| H6.S1.M2 | `verificar_criterios.py` | sin fallas | rc 0 | HECHO (`evidencia/h6-verificar-criterios.txt`) |
| H6.S1.M3 | Postman + catálogo de operaciones + catálogo de datos regenerados | 2.ª corrida sin diff | `evidencia/h6-generados-idempotencia.txt` | HECHO |
| H6.S1.M4 | Clientes Angular/Dart | generan sin error | `./gradlew generateOpenApiClients --no-parallel` rc 0 | HECHO (`evidencia/h6-clientes.txt`) |
| H6.S1.M5 | Resto de gates del CI (seguridad, carriles, maqueta, narrativas, catálogo, pruebas web, flujos, k8s) | rc 0 | `evidencia/h6-gates-python.txt` 8/8 rc 0 | HECHO |
| H6.S1.M6 | Regresión `grupos` y `transparencia` | 0 fallidos | `./gradlew --rerun-tasks … :servicios:grupos:check :servicios:transparencia:check` BUILD SUCCESSFUL | HECHO (`evidencia/h6-regresion.txt`) |

## H7 — Correcciones de la revisión REV-11 (FAIL sobre `ec2f89be`, rama `claude/mvp-rev11-orden-por-calificacion`)
**CA:** Dado el informe REV-11, cuando se corrigen R11-00, R11-02, R11-03, R11-04, R11-06, R11-07 y R11-08, entonces
cada uno tiene su prueba o su texto corregido y la regresión completa con `--rerun-tasks` y `ci_pasos.sh` quedan verdes.
R11-01 y R11-05 NO se tocan (decisiones que la orquestadora consulta con el usuario); R11-09 queda documentado.
**DoD:** regresión `--rerun-tasks` BUILD SUCCESSFUL + `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | R11-00 `CU20Test` < 300 líneas | barrido en verde | `CU20ModalidadTest` aparte; `testBarrido` 2/2 | HECHO (`evidencia/h6-regresion.txt`) |
| H7.S1.M2 | R11-02 autorización antes de consultar a transparencia | integrante y ajeno → AP-CU69-07 con 0 consultas | `CU137AutorizacionYFotoTest` | HECHO |
| H7.S1.M3 | R11-03 RLS FORCE en `calificacion_turno` desde `Restricciones.md`; el detalle lee la foto con la sesión | un integrante solo ve su fila con rol real | `CU137AutorizacionYFotoTest` + `pg_class`/`pg_policies` | HECHO |
| H7.S1.M4 | R11-04 `grupos.yaml` 2.0.0 incompatible, con convivencia declarada | versión y texto corregidos en contrato, ADR y REPORTE | `ci_pasos.sh` (Postman y catálogo regenerados) | HECHO |
| H7.S1.M5 | R11-06/07/08: factor > 2 decimales → sin dato; dos cupos → primer turno; semilla de `SERVICIO_GRUPOS` | sin 500; texto del rol veraz | `CalificacionesPorHttpTest` 7/7, `CU137AutorizacionYFotoTest`, `generar_semillas.py` | HECHO |
| H7.S1.M6 | R11-14 `asignadoEn` del historial del grupo, no de la foto | un integrante sin foto lo ve igual que un titular | `CU137AutorizacionYFotoTest` | HECHO (`evidencia/h6-regresion.txt`) |
| H7.S1.M7 | R11-15 la auditoría lee la foto (rol de base `rol_auditor` y sesión AUDITOR), solo lectura; backoffice y cumplimiento no | 4/4/0/0 filas y DELETE rechazado | `CU137AutorizacionYFotoTest` (`rls · …`) + `pg_policies` | HECHO |
| H7.S1.M8 | R11-11 nombre honesto del test de CU-20 (escenario gherkin nuevo en CU-20) y R11-12 javadoc de A6 | `verificar_criterios` rc 0 | `python3 scripts/verificar_criterios.py` | HECHO |

## H8 — Decisión P-19 (Pablo, 2026-12-02, vinculante) y B-56 (EJEC11, retomado el 2026-12-02)
**CA:** Dado un grupo que se inicia, cuando hay integrantes SIN historial, entonces el orden entre ellos sale de un
sorteo verificable (semilla, compromiso SHA-256 y Fisher-Yates de `SorteoVerificable`, el mismo de CU-60/CU-61), no de
la fecha de ingreso ni del número de cupo, y el organizador no tiene posición especial; cualquiera con la semilla, las
entropías y el plantel recomputa el mismo resultado. Y `grupos.turnos_asignados` lleva `titularUsuarioId` (pacto v2).
**DoD:** pruebas dirigidas + regresión `grupos` `--rerun-tasks` + `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO (5/5 microtareas; regresión y `ci_pasos.sh` en verde)

Diseño (reuso, sin mecanismo paralelo): al iniciar, dentro de la misma transacción, `grupos` hace UN sorteo de todos los
cupos OCUPADO con `SorteoVerificable` (semilla de `Ids` como CU-60, entropía = `SnapshotDeSorteo` del plantel,
calendario y reglas) y lo deja en `grupos.sorteo_turnos` (REVELADO) + `grupos.snapshot_sorteo`, con `SorteoRepositorio`
(`comprometer`/`guardarSnapshot`/`revelar`). Entre quienes no tienen historial manda la posición en esa permutación.
Se baraja el plantel completo (no solo el subconjunto sin historial) para que el paquete publicado
(`consultarPaqueteDelSorteo`, CU-61) no revele quién no tiene historial: la restricción de una permutación uniforme a un
subconjunto es una permutación uniforme del subconjunto. Sin esquema nuevo.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Átomo: desempate sin historial por la posición en el sorteo; empates CON historial sin cambios (P-17 abierta) | correcto / límite (uno sin historial, todos con, mezcla) / inválido (sorteo ausente o que no cubre a alguien) / reproducible | `./gradlew :servicios:grupos:test --tests '*OrdenPorCalificacionTest*'` | HECHO (`evidencia/h8-m1-atomo.txt`: 9/9 + 5/5) |
| H8.S1.M2 | El inicio sortea con `SorteoVerificable`, persiste compromiso + snapshot + semilla, y ordena con él | el compromiso verifica, la permutación se recomputa, una semilla manipulada no verifica, el organizador no queda primero | `./gradlew :servicios:grupos:integrationTest --tests '*CU137*'` | HECHO (`evidencia/h8-m2-integracion.txt`: CU137* 24/24 con `CU137DesempateSorteadoTest` 5/5, CU69* 92/92) |
| H8.S1.M3 | Contrato y documentación: `grupos.yaml` (`sorteo` del detalle en grupos por calificación), ADR-059, CU-137, REPORTE | `verificar_boveda.py` y generados sin deriva | `bash ci_pasos.sh` | HECHO (`evidencia/h8-m3-contrato-y-ci.txt`: FALLOS: ninguno; `CU137DesempateSorteadoTest` 6/6) |
| H8.S2.M1 | B-56: `turnos_asignados` con `titularUsuarioId` (pacto v2 de EJEC-10, copiado igual) | la carga trae el usuario del titular de cada turno | `./gradlew :servicios:grupos:test --tests '*TurnoAsignadoTest*'` + `integrationTest --tests '*TurnosAsignadosRepositorioTest*'` | HECHO (`evidencia/h8-b56.txt`: 5/5 + 3/3, CU137* 25/25, pacto de `entregas` 5/5) |
| H8.S3.M1 | Regresión `grupos` y `transparencia` + réplica `ci_pasos.sh` | 0 fallidos · FALLOS: ninguno | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:check` + `bash ci_pasos.sh` | HECHO (`evidencia/h8-regresion-y-ci.txt`: BUILD SUCCESSFUL, 0 fallidos; FALLOS: ninguno) |

P-17.1..P-17.4 (A2, A3, A6, A7) siguen ABIERTAS (`DECISION_REQUIRED`): no se tocan; el comportamiento actual queda igual.
El empate entre quienes SÍ tienen historial y el mismo puntaje sigue por fecha de ingreso y número de cupo: P-19 solo
decide sobre quienes no tienen historial (ambigüedad A8, a confirmar con Pablo).

## H9 — Un solo modelo: sin compatibilidad con grupos de sorteo; P-17.2 y P-17.3 (Pablo, 2026-12-02, vinculante; relevo b)
**CA:** Dado DEV sin grupos viejos que conservar (decisión de Pablo), cuando se lee el contrato y el código de `grupos`,
entonces no queda ningún camino de grupos con orden por sorteo (rutas 410 de sorteo/permuta/subasta, `CU60Sortear`,
`CU62Permutar`, `CU64TraspasoPorSubasta`, campos deprecados `puedeSortear`/`grupoConformado`/`modalidadTurnos`, criterio
`SORTEO` del detalle, tabla `solicitud_permuta`); el orden sale solo de `/inicio` (P-17.3). Y dado un grupo iniciado,
cuando un cupo se traspasa (CU-64), entonces el entrante hereda el turno del cupo (mismo número y periodo) y `grupos`
republica ese turno en `grupos.turnos_asignados` con el titular nuevo y una versión mayor, para que `entregas` le pague
a él (P-17.2).
**DoD:** pruebas dirigidas (correcto / límite / inválido) + regresión `grupos` `--rerun-tasks` + esquema aplicado ×2 sin
deriva + `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO (8/8; relevo c 2026-12-02: `operaciones.json` del backoffice regenerado con autorización de Pablo, `ci_pasos.sh` 15/15 «FALLOS: ninguno», regresión de `grupos` en verde)

Diseño P-17.2 (sin esquema nuevo): la versión del turno publicado = 1 + cantidad de `traspaso_cupo` del cupo (monótona,
determinista, la misma al reconstruir). CU-64 emite, en la MISMA transacción del traspaso y por outbox, un
`grupos.turnos_asignados` con solo el turno del cupo traspasado. Si el grupo no tiene turnos (traspaso antes de
`/inicio`) no se emite nada: el inicio publica todo con el titular de ese momento. El reintento con el mismo acuerdo
devuelve el traspaso original y no emite otra vez.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | P-17.2: CU-64 republica el turno del cupo traspasado con el titular entrante y versión 1+traspasos | correcto (entrante, v2, mismo número/periodo) · límite (antes de `/inicio` no emite; dos traspasos → v3) · inválido (reintento con el mismo acuerdo no emite; traspaso rechazado no emite) | `./gradlew :servicios:grupos:integrationTest --tests '*CU64Hereda*'` | HECHO (`evidencia/h9-m1-hereda-turno.txt`: 5/5; CU64Test 12/12, CU64TitularYAcuerdo 10/10, TurnosAsignados 3/3) |
| H9.S1.M2 | P-17.2 en pacto, `grupos.yaml`/CU-64 y javadoc (el turno es del cupo y el entrante lo hereda) | `verificar_boveda`/`verificar_criterios` rc 0 | `python3 scripts/verificar_boveda.py && python3 scripts/verificar_criterios.py` | HECHO (`evidencia/h9-s1-m2-docs.txt`: ambos verificadores OK · rc 0; pacto sin cambios, ver REPORTE) |
| H9.S2.M1 | Retirar las 6 rutas 410 (comprometer/revelar sorteo, permuta, subastabilidad/elegibilidad/traspaso por subasta) del contrato y del código, con `OperacionesRetiradas` y sus pruebas | las rutas ya no existen (404/405), compila | `./gradlew :servicios:grupos:webTest` | HECHO (`evidencia/h9-s2-m1-rutas-quitadas.txt`: 176/176, `OperacionesDelSorteoQuitadasWebTest` 3/3) |
| H9.S2.M2 | Borrar `CU60Sortear`, `RequisitosDelSorteo`, `CU62Permutar`, `PermutaRepositorio`, `PermutaPosible`, `CU64TraspasoPorSubasta`, `SubastaDeCupoRepositorio` y sus pruebas (listadas una por una en el REPORTE) | compila; `SorteoRepositorio` conserva solo lo que usa CU-137 | `./gradlew :servicios:grupos:compileTestJava :servicios:grupos:integrationTest --tests '*CU137*'` | HECHO (`evidencia/h9-s2-m2-casos-borrados.txt`: test 133/133, webTest 176/176, integración CU137/CU69/CU64/TurnosAsignados 146 con 1 TEST_BUG del test portado, corregido → 7/7) |
| H9.S2.M3 | Contrato sin campos de compatibilidad: `puedeSortear`, `grupoConformado`, `modalidadTurnos`; detalle sin criterio `SORTEO` | el detalle de un grupo iniciado dice `CALIFICACION`; un alta con `modalidadTurnos` se rechaza por campo no declarado | `./gradlew :servicios:grupos:webTest :servicios:grupos:integrationTest --tests '*CU137*' --tests '*CU20*'` | HECHO (`evidencia/h9-s2-m3-campos-quitados.txt`: 3 TEST_BUG por el cambio corregidos; 2.ª corrida verde; también se quitó `permitePermutaDeTurnos`) |
| H9.S2.M4 | Esquema desde la fuente única: sin `solicitud_permuta`, `turno.descuento_subasta`, `turno.permutado_con_turno_id`, estado `PERMUTADO` ni `configuracion_grupo.permite_permuta_turnos`; seeds de DEV con orden por calificación. **Desvío:** `ck_grupo_modalidad_turnos` NO se estrecha (fixturas de 7 servicios fuera del lote usan `SORTEO_ALEATORIO`) | aplicado ×2 en base limpia rc 0; seeds ×2 idénticos; deriva modelo↔base↔jOOQ nula | `python3 scripts/generar_ddl.py` + `psql -f sql/aplicar.sql` ×2 + `evidencia/h9-deriva.py` | HECHO (`evidencia/h9-s2-m4-esquema.txt`: rc 0 ×2, humo 165/0, DERIVA ninguna, 64/64) |
| H9.S3.M1 | P-17.3: la última firma no conforma; solo `/inicio` fija el orden y arranca (ya hecho en H4.S1.M7, se re-verifica con el modelo único) | con todas las firmas el grupo sigue `ABIERTO_A_INSCRIPCION` y sin turnos; `/inicio` lo pasa a `CONFORMADO` con turnos `REPUTACION` | `./gradlew :servicios:grupos:integrationTest --tests '*CU69FirmaYSorteo*' --tests '*CU69AceptacionDelReglamento*'` | HECHO (`evidencia/h9-s3-m1-p17-3.txt`: 5/5 · 3/3 · 3/3, dentro de la regresión completa) |
| H9.S4.M1 | Regresión de `grupos` y réplica de la CI | 0 fallidos · FALLOS: ninguno | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` + `bash ci_pasos.sh` | HECHO (relevo c, `evidencia/h9-s4-m1-cierre-relevo-c.txt`: `generar_catalogo_operaciones.py` reescribe solo `operaciones.json` del backoffice — 6 operaciones de grupos quitadas y 3 con campos quitados, ninguna nueva; `ci_pasos.sh` PASOS 15 · FALLOS: ninguno; regresión `--rerun-tasks` BUILD SUCCESSFUL 133+177+329+2, 0 fallidos) |

## H10 — Correcciones del informe REV-11 (FAIL: 2 Alta, 3 Media) y R7-31 (relevo d, sesión de nube 2026-12-02)
**CA:** Dado el informe `origin/claude/mvp-rev11-orden-por-calificacion:docs/trabajo/2026-12-02-rev11-grupos/INFORME.md`
y R7-31 de REV-7, cuando se corre el CI (backend y front) y las pruebas dirigidas, entonces: el simulado y la app ya no
usan las operaciones/campos quitados (R11H9-01); de dos traspasos simultáneos del mismo cupo gana uno y el otro recibe un
error del contrato (R11H9-02); la cesión de derecho republica el turno (R11H9-03); los seeds DEV no muestran grupos
sorteados como si fueran por calificación (R11H9-04); no se puede proponer ni votar `PERMUTA`/`REPETIR_SORTEO`
(R11H9-05); y `grupos` acepta `montoQueLaLevanta: null` de garantía 1.5.0 y falla cerrado con AP-CU68-01 sin NPE (R7-31).
**DoD:** pruebas dirigidas por hallazgo + regresión `grupos` `--rerun-tasks` + `ci_pasos.sh` 15/15 + `yarn test:front`
(o su equivalente si corepack no llega) + esquema ×2 sin deriva + `flutter analyze` y tests afectados de `apps/movil`.
**Estado:** HECHO (9/9; relevo d 2026-12-02: regresión de `grupos` 134+180+341+10+2 sin fallos, `ci_pasos.sh` 15/15, `yarn test:front` 14/14 en serie, esquema ×2 sin deriva; desvíos en el REPORTE)

Alcance (LOTE del encargo): `servicios/grupos`, su contrato, `sql/` y seeds de grupos, `packages/simulado`, y en
`apps/movil` SOLO los usos de las operaciones/campos quitados (`cu60_sortear_turnos.dart`, `cu62_solicitar_permuta.dart`,
`pantalla_crear_grupo.dart`, `seccion_del_grupo.dart`, `pantalla_sorteo_vista.dart` y sus tests/rutas/l10n directos;
autorizado por Pablo). OUT: el resto de `apps/movil` (EJEC-3 trabaja ahí), servicios ajenos, ramas dev/test/main.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H10.S1.M1 | R11H9-02: CU-64 bloquea el cupo (`FOR UPDATE`) y revalida el titular; el `UPDATE` del cupo lleva `participante_id = saliente` (0 filas → rechazo) | dos traspasos con dos acuerdos distintos en paralelo: 1 TRASPASADO, el otro AP-CU64-06; 1 fila en `traspaso_cupo`; 1 republicación v2 | `./gradlew :servicios:grupos:integrationTest --tests '*CU64TraspasoConcurrente*' --tests '*CU64*'` | HECHO (`evidencia/h10-s1-m1-traspaso-concurrente.txt`: CU64* 34/34, `CU64TraspasoConcurrenteTest` 7/7 con `@RepeatedTest(5)`; sin el arreglo 6/7 fallan) |
| H10.S1.M2 | R11H9-03: la cesión de derecho republica el turno del cupo (P-17.2) y el REPORTE la describe bien | tras `/inicio`, cesión → `turnos_asignados` v2 con el comprador; antes de `/inicio` no emite; duplicado no emite | `./gradlew :servicios:grupos:integrationTest --tests '*CesionDeDerecho*'` | HECHO (`evidencia/h10-s1-m2-cesion.txt`: CUCesionDeDerechoTest 10/10 con 4 nuevas, CU64* 34/34) |
| H10.S1.M3 | R11H9-05: fuera `PERMUTA` y `REPETIR_SORTEO` del contrato de acuerdos, de `TipoDeAcuerdo`, del `.puml`/DDL de `acuerdo` | proponer `PERMUTA` → 400 (no declarado en el enum); los tipos vigentes siguen | `./gradlew :servicios:grupos:test :servicios:grupos:webTest` + esquema ×2 | HECHO (`evidencia/h10-s1-m3-permuta.txt`: aplicar ×2 rc 0, humo 165/0, test 134/134, webTest 180/180) |
| H10.S1.M4 | R7-31: el consumidor de garantía en `grupos` acepta `montoQueLaLevanta: null` (contrato 1.5.0) y falla cerrado con AP-CU68-01, sin NPE | payload 1.5.0 con monto → restringido con monto; con `null` → restringido sin monto; sin restricción → libre | `./gradlew :servicios:grupos:test --tests '*HechosPorHttp*'` + prueba de contrato consumidor | HECHO (`evidencia/h10-s1-m4-r7-31.txt`: contractTest 10/10, CU68* 64/64; sin el arreglo la NPE de R7-31) |
| H10.S2.M1 | R11H9-04: seeds DEV coherentes con el orden por calificación (por el generador/seeder, sin DELETE manual) | 0 grupos con turnos `REPUTACION` y sorteo viejo sin foto; reglamentos sin «sorteo»; seeds ×2 idénticos | `sembrar_dev` ×2 + consultas de verificación | HECHO (`evidencia/h10-s2-m1-seeds.txt`: seeds ×2 idénticos, 78 fotos, 0 sorteos del modelo viejo; desvío: volumen parcheado solo en esos bloques por deriva preexistente del generador) |
| H10.S3.M1 | R11H9-01a: `packages/simulado` sin los 6 ejemplos quitados; detalle y firma regenerados; `generar-ejemplos.mjs` borra lo que sobra | 396→390 ejemplos y 0 fallos | `vitest run pruebas/ejemplos-contra-esquema.spec.ts` + `yarn test:front` | HECHO (`evidencia/h10-s3-m1-simulado.txt`: 391/391, test:front del paquete 421/421; el `yarn test:front` completo va en H10.S5.M1) |
| H10.S3.M2 | R11H9-01b: `apps/movil` sin pantallas/entradas de sorteo, permuta y modalidad (solo los archivos autorizados) | cliente regenerado compila con la app | `yarn workspace @aportaya/movil build` + `flutter analyze` + tests afectados | HECHO (`evidencia/h10-s3-m2-movil.txt`: analyze «No issues found!», test:front 959/959, a11y 6/6, lint sin fallas) |
| H10.S4.M1 | Bajas/nits: R11H9-07 (textos del contrato, `alcanzaParaPujar`, `COMPROMETIDO`), R11H9-06 (aviso de recrear bases DEV), R11H9-08 y R11H9-N1 (REPORTE) | textos y REPORTE veraces | `ci_pasos.sh` (catálogo/Postman sin deriva) | HECHO (`evidencia/h10-s4-m1-bajas.txt`: test/webTest/spotless rc 0; `verificar_criterios` sin divergencias) |
| H10.S5.M1 | Regresión de `grupos`, `ci_pasos.sh`, `yarn test:front`, esquema ×2 sin deriva | 0 fallidos · FALLOS: ninguno | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` + `bash ci_pasos.sh` | HECHO (`evidencia/h10-s5-m1-cierre.txt`: 134+180+341+10+2 sin fallos; ci_pasos 15/15 «FALLOS: ninguno»; `yarn test:front --concurrency=1` 14/14; aplicar ×2 rc 0; DERIVA ninguna) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `transparencia` caída al iniciar | el grupo no se puede iniciar | fallo limpio `AP-CU137-01`, nada persistido, reintento con la misma clave cuando vuelva (98.2.4) |
| Alguien entra entre la lectura del plantel y la transacción | foto incompleta | dentro de la transacción (fila del grupo `FOR UPDATE`) se exige que cada ocupante tenga calificación; si no, `AP-CU137-02` |
| Clientes (app/portal) siguen llamando al sorteo | 410 visible | inventario para la sesión de app/portal; contrato deprecado de forma compatible |
| Stack completo no disponible en esta máquina | sin recorrido E2E multi-servicio | pruebas con Postgres real y doble HTTP declarado; pendiente contra el stack |
