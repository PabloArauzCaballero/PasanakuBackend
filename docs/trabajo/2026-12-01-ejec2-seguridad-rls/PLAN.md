# Plan — EJEC2: step-up con contexto RLS, barrido con el rol real, retiro del PUT deprecado, aviso de acceso y AP-CU08-12

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (rama `claude/mvp-ejec2-seguridad-rls`, desde `dev` da44e755)
- Predecesores: `docs/trabajo/2026-11-30-gu-b-stepup-rls` (#556), `docs/trabajo/2026-11-30-gu-f4` (#555, H3.S1.M4), `docs/trabajo/2026-11-24-gu-b` (Pendiente)
- Sesión ejecutora orquestada por `session_01979NUjuGtxGjtpR6w8PLXu`. No se abre PR ni se mergea.
- Resultado observable: con el rol real `svc_identidad` (no superusuario), los actos con step-up de identidad
  (aprobar recuperación, revelar dato / decidir / resolver / liberar de CU-134) persisten en vez de responder 500/42501;
  existe un modo de prueba que corre identidad con ese rol y su resultado queda listado; notificaciones consume el aviso
  de acceso del operador una sola vez; CU-08 documenta AP-CU08-12.
- Kill-test: una prueba de integración que hace `SET LOCAL ROLE svc_identidad` y llama `RecuperacionesDeAcceso.aprobar`
  o `CU134ConsultarParticipante.revelar`; si sale 42501, no está hecho.

## Alcance
- IN: `servicios/identidad` (código y pruebas), `servicios/notificaciones`, sus OpenAPI y clientes generados,
  `docs/CasosDeUso/CU-08 …`, esta carpeta.
- OUT: `servicios/aportes|garantia|nucleo-financiero|tarifas|entregas`, `apps/`, `servicios/auditoria`, `plataforma/`,
  `sql/` salvo que B-06 lo exija (ver ambigüedad A3). Lo roto fuera de alcance se anota, no se arregla.
- Ambigüedades registradas:
  - A1 — B-03 pide "mismo patrón que #555/#556". Tras #556, `ReglasDeGobierno.exigirStepUp` ya fija el contexto por
    dentro, y `aprobar` lo llama: el defecto podría estar ya cerrado de forma transitiva. Supuesto: se demuestra con el
    rol real (antes = versión de `ReglasDeGobierno` previa a #556; después = `dev`) y se deja la prueba de regresión.
    Confirmar con: orquestadora.
  - A2 — B-05: ningún cliente llama el PUT, pero retirarlo del OpenAPI obliga a regenerar catálogos que viven en
    `apps/backoffice/.../operaciones.json`, `flujos.json` y `servicios/auditoria/.../catalogo-operaciones.json` (gate de
    CI "Catálogo de operaciones generado desde OpenAPI sin divergencia", `.github/workflows/ci.yml:286-296`). Esos
    archivos están fuera del alcance de esta sesión por orden de la orquestadora ("Si B-05 exige tocar apps/, no lo
    hagas: registralo"). Supuesto: se registra y se deja el parche listo en `evidencia/`, sin aplicarlo. Confirmar con:
    orquestadora.
  - A3 — B-06: el catálogo vive en `seeders/minimos/15-eventos-y-plantillas.json` y su SQL generado en `sql/60_semillas/`,
    fuera del alcance literal. Supuesto: es el catálogo propio de `notificaciones` y B-06 lo pide explícitamente (evento +
    plantilla); se toca solo ese par de archivos (JSON + SQL regenerado). Confirmar con: orquestadora.
  - A4 — El texto de la plantilla es redacción provisional escrita en esta sesión (no aprobada por producto). Se siembra
    `APROBADA` como las demás de CORREO para que CU-80 la use. Confirmar con: Pablo / producto.
  - A5 — Trazabilidad: el gate exige escenarios en el CU del servicio de la prueba; el aviso se documenta en CU-80
    (notificaciones), no solo en CU-08. Confirmar con: orquestadora.

## H1 — B-03 · aprobar una recuperación con el rol real persiste
**CA:** Dado un pedido de recuperación PENDIENTE y un aprobador distinto con evidencia step-up válida, cuando aprueba
con el rol `svc_identidad`, entonces la solicitud queda APROBADA y la evidencia consumida, sin 42501.
**DoD:** prueba de integración con `SET LOCAL ROLE svc_identidad` en verde (salida pegada) + rojo demostrado con la
versión anterior del control.
**Estado:** HECHO — A1 resuelta: el arreglo de #556 ya cubría `aprobar` de forma transitiva; faltaba la prueba con el
rol real (la base de CU-09 usaba un doble de step-up que nunca escribía la tabla). No hubo cambio de producción.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba `CU09RecuperacionConRolRealTest`: aprobar (y segundo uso rechazado) con `svc_identidad` | Verde en `dev` | `./gradlew :servicios:identidad:integrationTest --tests '*CU09RecuperacionConRolRealTest'` → tests=3 failures=0 | HECHO — `evidencia/h1-b03-rol-real.txt` |
| H1.S1.M2 | Rojo "antes": la misma prueba con `ReglasDeGobierno` de d76f06c0 (sin contexto) | Falla con 42501 | mismo comando con el archivo viejo restaurado temporalmente → 42501 en la salida | HECHO — 3/3 en rojo con RLS de `evidencia_step_up_consumida`, revertido (`evidencia/h1-b03-rol-real.txt`) |

## H2 — B-04 · barrido de caminos con RLS ejercitados con el rol de la aplicación
**CA:** Dado el modo de prueba `-Daportaya.pruebas.rol=svc_identidad`, cuando se corre la suite de integración de
identidad, entonces cada transacción del caso de uso corre con el rol real y la lista de caminos que fallan por RLS queda
documentada; los de identidad, corregidos.
**DoD:** suite en modo barrido corrida antes y después (salidas pegadas); pruebas de regresión con rol real de cada
camino corregido; inventario de los demás servicios en `evidencia/`.
**Estado:** HECHO — H2.S1.M10 cerrada por D3 (vigencia del permiso, #791), ver su fila.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Modo barrido opt-in: gestor de transacciones de prueba que hace `SET LOCAL ROLE <rol>` al abrir cada transacción si `aportaya.pruebas.rol` está definido; las bases de identidad lo usan | Sin la propiedad, la suite queda igual que la línea base | `./gradlew :servicios:identidad:integrationTest` → mismo conteo que la línea base | HECHO — 59 clases / 310 tests / 0 fallos antes y después (`evidencia/h2m1-modo-barrido-apagado.txt`) |
| H2.S1.M2 | Correr la suite en modo barrido y clasificar cada fallo (PRODUCT_BUG por RLS / TEST_BUG por lectura de aserción o semilla dentro de la transacción) | Lista completa en `evidencia/barrido-identidad.md` | `./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad` → salida y tabla | HECHO — 89 → 59 (semillas como dueño) → 48 (todos de prueba); `evidencia/barrido-identidad.md` |
| H2.S1.M3 | Corregir CU-134 `revelar` (consume la evidencia antes de `conContexto`) | Con rol real persiste la lectura revelada | prueba con rol real en verde | HECHO — `CU134StepUpConRolRealTest` 3/3 en rojo antes, verde después (`evidencia/h2m3-cu134-rol-real.txt`) |
| H2.S1.M4 | Corregir `EfectosDeMedida.exigirSegundoFactor` (CU-134 decidir/resolver/liberar) | Con rol real la decisión persiste | prueba con rol real en verde | HECHO — `decidirConElRolReal` rojo→verde (mismo archivo de evidencia); resolver y liberar comparten el método, no tienen prueba propia con rol real |
| H2.S1.M5 | `FactorTotpRepositorio.iniciar:60` hace `DELETE` sobre `identidad.factor_mfa` y `svc_identidad` solo tiene SELECT/INSERT/UPDATE: iniciar el TOTP (CU-04 y la invitación del operador) falla siempre con el rol real. Se reusa la fila pendiente con `UPDATE` (pisa el secreto viejo, que es lo que garantizaba el borrado) | Con el rol real, `CU04TotpTest` pasa | barrido de `CU04TotpTest` con `-Paportaya.pruebas.rol=svc_identidad` → 0 fallos | HECHO — 5 fallos en barrido 2, 0 en barrido 3; suite normal 316/0 |
| H2.S1.M7 | `ConsumirInvitacion.java:49-61`: con el rol real, el token de otra persona queda oculto por RLS y el intento `CANAL_NO_COINCIDE` no deja rastro (CU-69). La búsqueda del token se hace como sistema y la decisión sigue en el caso de uso | Con el rol real, `CU69AuditoriaDeIntentosTest` pasa | barrido de `CU69AuditoriaDeIntentosTest` → 0 fallos | HECHO — 1 fallo en barrido 2, 0 en barrido 3; suite normal 316/0 |
| H2.S1.M8 | Semillas de prueba que escribían con el `dsl` crudo dentro de la transacción (tapaban caminos de producción en modo barrido): `FixturaDeIdentidad`, `BaseDeGobiernoCU08`, `CU08CompletarFechaTest`, `CU08BajaYVencimientoTest`, `BaseDeCuentaDeOperador.correoDe` | El barrido solo deja fallos de restricciones de base (SQL crudo a propósito) | barrido completo → tabla en `evidencia/barrido-identidad.md` | HECHO — los 48 restantes son clase A (30) o B (18) |
| H2.S1.M9 | `CU134Test.criterio3` llamaba `revelar` sin transacción (en producción es `@Transactional`); con el consumo dentro de `conContexto` lanzaba `SinTransaccion`. TEST_BUG: se envuelve en `transaccion.execute`, la aserción AP-CU134-03 no cambia | Verde | suite normal → 316/0 | HECHO |
| H2.S1.M6 | Inventario de los demás servicios (tablas con RLS, sitios que consumen/escriben fuera de `conContexto`), sin tocarlos | `evidencia/barrido-otros-servicios.md` con consultas y salidas | consulta a `pg_class`/`pg_policy` + grep pegados | HECHO — RLS por esquema, step-up de nucleo-financiero con contexto (`ConsumoDeEvidenciaMfa.java:33-37`), 5 `DELETE` sin GRANT en notificaciones/cumplimiento/transparencia reproducidos (`evidencia/b04-delete-sin-grant.txt`) |
| H2.S1.M10 | `RolesPersonalizadosRepositorio.java:143` (`quitarPermisos`, CU-135 editar quitando permisos) hace `DELETE` en `identidad.rol_permiso` y `svc_identidad` no tiene DELETE. Tabla de enlace sin vigencia: no hay corrección sin cambiar `sql/` (generado) | — | `evidencia/b04-delete-sin-grant.txt` → `permission denied for table rol_permiso` | HECHO — cierre 2026-12-08 por D3 (Pablo: revocar un permiso = fecha de fin, nunca `DELETE`), implementada en #791: `identidad.rol_permiso.vigente_hasta`; `quitarPermisos` hace `UPDATE` de la vigencia; volver a darlo la reabre; `rol_permiso` pasa a `NO_BORRABLES` (REVOKE DELETE). Evidencia: `2026-12-08-impl3-decisiones-rls/evidencia/h1-s1-m4-d3-test.txt`, `h1-s1-m4-d3-esquema-existente.txt` (esquema aplicado sobre base existente, DELETE de `svc_identidad` pasa de true a false, segunda aplicación sin error). Hoy se re-aplicó el esquema de `dev` en una base descartable sin error (`2026-12-08-impl4-conciliacion/evidencia/aplicar-esquema.txt`); el test de integración no se re-corrió (Docker sin imágenes), lo cubre el CI de #791 |

## H3 — B-05 · `PUT /usuarios-internos/{id}/roles`
**CA:** Dado el endpoint deprecado, cuando se verifica quién lo llama en todo el repo, entonces queda registrado; si nadie
lo llama, se retira sin romper el gate de catálogos, o se registra por qué no.
**Estado:** HECHO — M1 hecho; M2 DESCARTADO en esta sesión con su razón.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Verificar llamadores en apps/backoffice, apps/web, apps/movil, clientes, postman, packages | Lista con evidencia | `grep -rn` pegado en `evidencia/b05-llamadores.txt` | HECHO — ningún cliente lo llama; solo artefactos generados del OpenAPI |
| H3.S1.M2 | Retiro del contrato y del código | Ver A2 | — | DESCARTADO en esta sesión — decidido por la orquestadora ("si B-05 exige tocar apps/, registralo"): el retiro exige regenerar catálogos en `apps/backoffice` y `servicios/auditoria` (gate CI). Lo destraba: una sesión con alcance sobre esos catálogos, o la orquestadora tras integrar las ramas que hoy tocan `apps/` |

## H4 — B-06 · aviso de acceso de operador en notificaciones
**CA:** Dado un evento `identidad.aviso_de_acceso_solicitado`, cuando notificaciones lo consume, entonces crea una
notificación `ACCESO_DE_OPERADOR_CAMBIADO` para el afectado; el mismo `message_id` dos veces crea una sola.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Descubrir el patrón de consumidor, catálogo de eventos notificables y plantillas | Hechos con ruta:línea en este plan | lectura | HECHO — ver "Hechos de H4" abajo |
| H4.S1.M2 | Semilla: evento `ACCESO_DE_OPERADOR_CAMBIADO` (SEGURIDAD, obligatorio) + plantilla CORREO + versión `es-BO`, en `seeders/minimos/15-eventos-y-plantillas.json`, SQL regenerado | `generar_semillas.py` regenera solo esas filas; aplicar la semilla dos veces no duplica | `python3 scripts/generar_semillas.py` + `git diff --stat sql/` + psql dos veces con conteo | HECHO — base nueva, dos corridas 38/123/123 (`evidencia/h4m2-semilla.txt`) |
| H4.S1.M3 | `CU80DespacharNotificacion:38` busca idioma `es` y todas las versiones sembradas son `es-BO` (122/122): con la semilla real CU-80 nunca encuentra plantilla. Idioma `es-BO` (y la fixtura de prueba) | Con la semilla real, CU-80 encuentra la plantilla | prueba de H4.S1.M5 con la semilla real | HECHO — antes 2/4 en rojo con AP-CU80-01, después 4/4 (`evidencia/h4-b06-aviso-de-acceso.txt`) |
| H4.S1.M4 | `AvisoDeAccesoDeOperador` (aplicacion): valida el sobre v1, deduplica por `event_id` con `Consumidos`, resuelve el evento por tipo y despacha por CU-80 a cada destinatario con clave `event_id:destinatario`; borde Kafka `ConsumidorDeAvisosDeAccesoKafka` (tema `aportaya.identidad.aviso_de_acceso_solicitado`) | Compila; arquitectura en verde | `./gradlew :servicios:notificaciones:test --tests '*ArquitecturaTest'` | HECHO — 5/5 |
| H4.S1.M5 | Pruebas con el rol real `svc_notificaciones` y la semilla real: correcto (notificación + bandeja), límite (mismo `event_id` dos veces → una sola; destinatario sin correo verificado → SUPRIMIDA), inválido (sobre de otra versión, canal distinto, sin destinatarios, sin `event_id` → rechazo sin consumir) | Verde | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80AvisoDeAccesoTest'` + unitaria del borde | HECHO — 4/4 + 3/3; regresión de notificaciones 80+30+47 sin fallos |
| H4.S1.M6 | CU-80: flujo alternativo y escenarios del aviso de acceso (trazabilidad que exige `verificar_criterios.py`) | Sin divergencias | `python3 scripts/verificar_criterios.py`, `verificar_boveda.py` | HECHO — sin divergencias; bóveda en verde |

**Hechos de H4** (descubrimiento, solo lectura): el productor publica `identidad.aviso_de_acceso_solicitado` con carga
`{version:"1", eventoNotificable:"ACCESO_DE_OPERADOR_CAMBIADO", eventoOrigen, accion, afectadoId, canal:"CORREO",
destinatarios:[uuid…]}` (`servicios/identidad/.../BitacoraDeAccesos.java:68-82`, `BitacoraDeCuenta.java:99-113`); el sobre
lleva `event_id`, `type`, `correlation_id`, clave = agregado (`plataforma/.../EnvelopeDeEvento.java`). `notificaciones` no
tenía ningún consumidor Kafka; patrón: `servicios/auditoria/.../consumo/ConsumidorDeCambiosDeAccesoKafka.java` +
`RegistroDeCambiosDeAcceso.java:44-55` (`Consumidos` en `<esquema>.evento_consumido`). El catálogo es dato
(`seeders/minimos/15-eventos-y-plantillas.json` → `sql/60_semillas/15-…sql`, generado). Notificaciones resuelve el correo
desde `canal_vinculado` (`NotificacionRepositorio.canalVerificado`); la carga no trae datos de contacto.

## H5 — B-07 · AP-CU08-12 en CU-08
**CA:** CU-08 tiene el flujo alternativo y el escenario gherkin de `FILTRO_DE_LISTADO_INVALIDO`; la bóveda sigue en TODO OK.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Fila de flujo alternativo + escenario gherkin de AP-CU08-12 | Presentes y coherentes con `ListarUsuariosInternos.java:49-53` | `grep -n "AP-CU08-12"` en el CU → 3+ apariciones | HECHO — 4 apariciones (`evidencia/b07-ap-cu08-12.txt`) |
| H5.S1.M2 | Bóveda verificada | `TODO OK` | `python3 scripts/verificar_boveda.py` | HECHO — bóveda en verde (`verificar_boveda.py`) |
| H5.S1.M3 | Gate `verificar_criterios.py` (ci.yml:162): cada escenario con su prueba del mismo nombre → `CU08ListadoDelPersonalTest` (rechazo sin base; paginación con `svc_identidad`) | Sin divergencias | `python3 scripts/verificar_criterios.py` + `--tests '*CU08ListadoDelPersonalTest'` | HECHO — 2/2 verde, "Sin divergencias" |

## H6 — Regresión y gates (fase 7)
**CA:** los dos servicios tocados pasan formato, reglas propias, sus tres corredores de prueba, el piso de cobertura y los
gates de bóveda/esquema.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Formato, `check` y `testBarrido` de identidad y notificaciones | BUILD SUCCESSFUL | ver `evidencia/gates.txt` | HECHO |
| H6.S1.M2 | Regresión de identidad (test, webTest, integrationTest) | 0 fallos | ídem | HECHO — 155/227/318, 0 fallos |
| H6.S1.M3 | Regresión de notificaciones + piso de cobertura (ramas 0,82) | 0 fallos, sin violación | ídem | HECHO — 0,81 primero; casos inválidos del borde agregados; luego sin violación |
| H6.S1.M4 | `generar_ddl.py` + `generar_semillas.py` sin diferencias en `sql/`; `verificar_boveda`, `verificar_criterios` | Sin diferencias / TODO OK | ídem | HECHO |

## H7 — Correcciones de REV-2 (`claude/mvp-rev2-seguridad` @ c161677a, `docs/trabajo/2026-12-01-rev2-seguridad/INFORME.md`)
**CA:** las observaciones R2-01, R2-04, R2-05, R2-06, R2-07, R2-08 y R2-09 quedan corregidas o registradas con evidencia;
R2-02 y R2-03 NO se tocan (brecha transversal B-08 del GRANT de DELETE, otra sesión).
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | R2-01: `PUT /usuarios-internos/{id}/roles` responde 410 `AP-CU08-16` OPERACION_RETIRADA sin efecto (patrón `OperacionRetirada` de plataforma). Se elige 410 y no step-up porque agregar `evidenciaMfa` al DTO cambia `operaciones.json` de `apps/backoffice` y el catálogo de auditoría (comprobado), y un 410 declarado en el contrato no cambia ningún catálogo (comprobado) | Con el permiso correcto → 410 y el caso de uso nunca se invoca; sin permiso → 403 | `./gradlew :servicios:identidad:webTest --tests '*UsuariosInternosControllerWebTest'` + catálogo sin diferencias | HECHO — rojo 200→ verde 410 (`evidencia/r2-01-put-roles-410.txt`); webTest 228/0; catálogos sin diferencias |
| H7.S1.M2 | R2-05: pruebas con `svc_identidad` SIEMPRE (modo por defecto) para iniciar el TOTP dos veces y para el canje con canal ajeno; rojo sin el arreglo, verde con el arreglo | Rojo/verde en modo por defecto | `./gradlew :servicios:identidad:integrationTest --tests '*CU04TotpConRolRealTest' --tests '*CU69CanjeConRolRealTest'` | HECHO — sin arreglo 2/3 en rojo, con arreglo 3/3 (`evidencia/r2-05-ci-protege.txt`) |
| H7.S1.M3 | R2-04: corregir el REPORTE (el `DefaultErrorHandler` de plataforma descarta tras ~10 s, sin cola muerta) y registrar la brecha de plataforma con archivo:línea, sin tocar `plataforma/` | Afirmación corregida y brecha registrada | lectura de `ConfiguracionMensajeria.java` citada | HECHO — `ConfiguracionMensajeria.java:62-64` citado en REPORTE (por lectura, sin broker) |
| H7.S1.M4 | R2-07: parche de retiro de B-05 en `evidencia/` (sin aplicar) | Archivo presente y `git apply --check` limpio | `git apply --check evidencia/b05-retiro-put-roles.patch` | HECHO — `git apply --check: OK`; probado en worktree (web 226/0, integración afectada 9/0, check OK) |
| H7.S1.M5 | R2-06, R2-08, R2-09: registrar como observaciones con su ID; primera línea del REPORTE corregida | Presentes en REPORTE | lectura | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker Hub limita descargas (429) | Sin Testcontainers | Imagen `postgres:16` desde `mirror.gcr.io` re-etiquetada; Ryuk desactivado |
| jOOQ necesita base viva en 5433 | Sin compilación | Contenedor `pg-jooq` con `sql/aplicar.sql` (igual que la CI) |
| Modo barrido da falsos positivos (aserciones que leen dentro de la transacción) | Ruido | Clasificación caso por caso con la excepción literal |
