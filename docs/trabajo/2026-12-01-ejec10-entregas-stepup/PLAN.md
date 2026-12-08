# Plan — EJEC10 · brechas S1 de entregas (B-12) y contratos de dinero con step-up (B-20)

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Rama: `claude/mvp-ejec10-entregas-stepup` desde `dev` (`da44e755`… ver `git log`)
- Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu · Predecesores: `claude/mvp-ejec4-portal-ciclo` (R1–R3, B1–B4 del ejecutor),
  `claude/mvp-rev4-portal` (`INFORME.md`, R4-01/R4-03/R4-12/R4-02), `claude/mvp-ejec5-punta-a-punta` (`REPORTE.md`, B3/B4).
- Resultado observable: un operador del backoffice **no puede** emitir la orden de desembolso de una entrega que él mismo
  autorizó; el servidor decide si el saldo está retenido; los errores de fondeo y de orden viva salen con su código estable del
  contrato y en castellano legible; cada transición de una entrega deja su fila de historial; autorizar una entrega, emitir su
  orden y aprobar un retiro exigen evidencia step-up validada **en el servidor**; el portal puede leer una entrega, la bandeja
  de entregas y un retiro por id con los datos para decidir.
- Kill-test: con el rol real `svc_entregas`, la misma persona autoriza y emite → si responde 201, nada de esto está hecho.

## Hechos (descubrimiento, con ruta)
- `CU28EmitirDesembolso.emitir` (`servicios/entregas/.../aplicacion/CU28EmitirDesembolso.java:72-155`) solo exige estado
  `AUTORIZADA`; no compara `ctx.usuarioId()` con `entrega.autorizadaPor()` (el repositorio ya lo lee, `EntregaRepositorio.java:136-150`).
- `saldoRetenido` viene del cuerpo (`DesembolsosController.java:104`) y CU-28 solo lo mira (`:117`). El fondeo del pozo
  (`entregas.fondeo_entrega`, `FondeoRepositorio`) es la única fuente propia que afirma que el pozo está cobrado y reservado
  para esa entrega (pozo afirmado por `aportes`, `CU22EntregarPozoCompleto.java`). No hay retención `ENTREGA_EN_CURSO` creada
  por nadie (`grep ENTREGA_EN_CURSO servicios` → solo tests de CU-13) ni consulta del mayor por periodo expuesta por
  `nucleo-financiero` (`nucleo-financiero.yaml` rutas 56–1018).
- B1: `RecaudoPorHttp.consultar` (`infraestructura/RecaudoPorHttp.java:66-79`) convierte **cualquier** falla en vacío y CU-22
  lo traduce a `AP-CU22-06` «aportes no responde»; `aportes` responde 422 `AP-CU21-05` cuando el periodo no tiene obligaciones
  (`servicios/aportes/.../ConsultarRecaudoDelPeriodo.java:48`).
- B2/B4: la segunda orden viva choca con `uq_orden_desembolso_entrega_viva` (`sql/40_reglas/restricciones.sql:2896`) y el
  manejador común la traduce a `409 R-DES-01` (`plataforma/comun-web/.../TraduccionDeRestricciones.java`), que lee el catálogo con
  `Properties.load(InputStream)` = ISO-8859-1 → mojibake «Ãºnica». El contrato (`entregas.yaml`) no declara 409 en
  `emitirOrdenDesembolso` y el esquema `Error.codigo` exige `^AP-CU\d+-\d{2}$`.
- B3: `entregas.historial_estado_entrega` existe (`sql/10_tablas/04_entregas_fondo/historial_estado_entrega.sql`) y **ningún**
  código de `servicios/entregas/src/main` lo escribe; no está en `APPEND_ONLY` (`scripts/modelo.py`).
- Step-up: `identidad` emite la evidencia (`CU04StepUp`, propósitos `RETIRO|CAMBIO_CUENTA|ADMIN`, audiencia
  `aportaya.mfa.audiencia-evidencia`, por omisión `aportaya-nucleo-financiero`); `nucleo-financiero` la valida para pedir el retiro
  (`SegundoFactorStepUp`, propósito `RETIRO`, consumo en `evidencia_mfa_consumida`, que ya admite `ADMIN`); identidad la valida
  para gobierno (`EvidenciaDeStepUpJwt`, propósito `ADMIN`, consumo dentro de `Datos.conContexto`, defecto #555/#556).
  `EntradaAprobacionRetiro` es cerrado `{desenlace, motivo}` (`nucleo-financiero.yaml:1242-1253`); `autorizarEntrega` no tiene
  cuerpo; `EntradaOrdenDesembolso` es cerrado.
- Lecturas: no existen `GET /entregas`, `GET /entregas/{id}` ni `GET /billetera/retiros/{id}`. El destino de un retiro es
  `nucleo_financiero.instrumento_fondeo` (`enmascarado`, `titular_nombre`, `verificado_en`, `bloqueado_hasta`).
- Pruebas: los `CU*Test` corren en `integrationTest` contra Testcontainers (`buildSrc/.../aportaya.base.gradle.kts:209`); el rol
  real se toma con `SET LOCAL ROLE svc_<servicio>` (`servicios/identidad/.../CU08StepUpConRolRealTest.java`).

## Alcance
- IN: `servicios/entregas/**`; en `servicios/nucleo-financiero/**` solo lo de retiros (aprobación con step-up y lectura por id);
  `entregas.yaml` y `nucleo-financiero.yaml`; clientes generados (Dart commiteado; Angular se genera e ignora), Postman,
  catálogo de operaciones generado; fuente única del esquema (`docs/entidades/04_entregas_fondo.*`, `scripts/modelo.py`,
  `scripts/generar_ddl.py` y su salida en `sql/`); este directorio de trabajo.
- OUT: `apps/**` (el portal lo adapta otra sesión; solo se regeneran artefactos generados que el generador escribe ahí),
  `plataforma/**` (el mojibake de `TraduccionDeRestricciones` para las DEMÁS reglas queda anotado, no se toca), otros servicios
  (`identidad` sigue emitiendo con una sola audiencia), la acreditación del desembolso (P-14).
- Ambigüedades registradas (supuesto tomado · a quién confirmar):
  - A1 · «saldo retenido» = el fondeo del pozo de esa entrega está `FONDEADO` y cubre su neto en su moneda (fuente propia de
    `entregas`, afirmada por `aportes`). La retención en el mayor de `nucleo-financiero` no tiene consulta expuesta: queda como
    pendiente de contrato · Tesorería / dueño de `nucleo-financiero`.
  - A2 · Propósito de la evidencia para los tres actos de operador = `ADMIN` (el que identidad usa para actos de backoffice) y
    audiencia = la que identidad ya emite (`aportaya.mfa.audiencia-evidencia`). · Seguridad.
  - A3 · Convivencia del step-up: campo opcional + regla con fecha `aportaya.step-up.operadores.exigido-desde`
    (por omisión 2026-12-15T00:00:00Z). Antes de la fecha: sin evidencia se acepta con aviso en bitácora; evidencia presente e
    inválida se rechaza siempre. Después: obligatoria. · Pablo (fecha) y seguridad.
  - A4 · «fecha del último cambio de cuenta» = `instrumento_fondeo.verificado_en` del destino (cuando quedó usable) · negocio.
  - A5 · Separación de funciones en CU-28 con el código ya declarado `AP-CU22-04 SEGREGACION_INCUMPLIDA` (422), no uno nuevo.

## H0 — Línea de base
**CA:** Dado `dev` sin cambios, cuando corren las pruebas de `entregas`, entonces se conoce su estado antes de tocar nada.
**DoD:** `./gradlew :servicios:entregas:test :servicios:entregas:webTest :servicios:entregas:integrationTest` con salida.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Línea de base de entregas | salida registrada | `evidencia/h0-base-entregas.txt` | HECHO (49/65/76 verdes) |

## H1 — Entregas (B-12)
**CA:** Dado el rol real `svc_entregas`, cuando se fondea, autoriza y emite, entonces las seis brechas R1, R2, B1–B4 se
comportan como dice el contrato y cada una tiene su prueba que falla antes y pasa después.
**DoD:** `integrationTest` + `webTest` de entregas en verde, salidas en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba R1 (rol real): quien autorizó emite → 422 AP-CU22-04, sin orden | roja antes del arreglo | `integrationTest --tests '*CU28SeparacionYRetencionTest*'` | HECHO (rojo: `evidencia/h1-rojo-antes.txt`) |
| H1.S1.M2 | CU-28 compara emisor con autorizador | la prueba pasa; otro operador sí emite | ídem | HECHO (`evidencia/h1-h3-verde-despues.txt`) |
| H1.S2.M1 | Prueba R2: entrega sin fondeo `FONDEADO` con `saldoRetenido:true` → 422 AP-CU28-04 | roja antes | ídem | HECHO (rojo: `evidencia/h1-rojo-antes.txt`) |
| H1.S2.M2 | CU-28 calcula la retención desde el fondeo; `saldoRetenido` opcional y sin efecto en el contrato | pasa | ídem + `webTest` | HECHO (`evidencia/h1-h3-verde-despues.txt`) |
| H1.S3.M1 | Prueba B1: aportes 422 AP-CU21-05 → AP-CU22-12 `PERIODO_SIN_OBLIGACIONES`, no AP-CU22-06 | roja antes | `test --tests '*RecaudoCaidaTest*'` + `integrationTest` CU133 | HECHO (rojo: `evidencia/h1-b1.txt`) |
| H1.S3.M2 | Puerto `RecaudoDelPozo` distingue «sin obligaciones» de «no respondió» | pasa; caída sigue AP-CU22-06 | ídem | HECHO (`evidencia/h1-b1.txt`) |
| H1.S4.M1 | Prueba B2/B4 (rol real + web): segunda orden viva → 409 AP-CU28-09, mensaje UTF-8 limpio | roja antes | `integrationTest` + `webTest` | HECHO (rojo: `evidencia/h1-rojo-antes.txt`) |
| H1.S4.M2 | CU-28 traduce la violación de `uq_orden_desembolso_entrega_viva`; 409 en el contrato | pasa | ídem | HECHO (`evidencia/h1-h3-verde-despues.txt`) |
| H1.S5.M1 | Prueba B3: fondear → autorizar → emitir deja filas en `historial_estado_entrega` | roja antes (0 filas) | `integrationTest` | HECHO (rojo: `evidencia/h1-rojo-antes.txt`) |
| H1.S5.M2 | Cada transición de entrega escribe su fila en la misma transacción | pasa | ídem | HECHO (`evidencia/h1-h3-verde-despues.txt`) |
| H1.S5.M3 | `historial_estado_entrega` append-only por la fuente única (modelo + DDL regenerado) | UPDATE/DELETE rechazados por la base | `python3 scripts/generar_ddl.py` dos veces + prueba de base | HECHO (`evidencia/h1-h2-esquema.txt`) |

## H2 — Step-up en el servidor (B-20)
**CA:** Dado un operador con permiso, cuando autoriza una entrega, emite su orden o aprueba un retiro, entonces el servidor
exige y consume una evidencia step-up válida suya (una sola vez); sin ella (pasada la convivencia) o con una inválida, error
estable y nada cambia.
**DoD:** pruebas de los tres niveles con firma real (JWKS de prueba) y rol real; contrato y convivencia declarados.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Tabla `entregas.evidencia_step_up_entrega` (append-only, `jti` único) por la fuente única | DDL generado, deriva 0 | `generar_ddl.py` ×2 + `git diff --stat sql/` | HECHO (`evidencia/h1-h2-esquema.txt`; + `fondeo_entrega.fondeada_por` expandir) |
| H2.S2.M1 | Verificador de evidencia en entregas (firma, `exp`, `iss`, `aud`, `sub`, `proposito=ADMIN`, `acr`, `jti` consumido en la tx con contexto) | 3 niveles | `integrationTest --tests '*CU22StepUpTest*'` | HECHO (`evidencia/h1-h3-verde-despues.txt` (CU22StepUpTest)) |
| H2.S2.M2 | `autorizarEntrega` exige la evidencia (AP-CU22-13) | sin/ inválida → 422, nada cambia | ídem + `webTest` | HECHO (ídem) |
| H2.S2.M3 | `emitirOrdenDesembolso` exige la evidencia (AP-CU28-10) | ídem | ídem | HECHO (ídem) |
| H2.S3.M1 | `aprobarRetiro` acepta `evidenciaMfa` y la exige (propósito `ADMIN`) | sin/ inválida → 422 AP-CU11-NN | `:servicios:nucleo-financiero:integrationTest --tests ...` | HECHO (`evidencia/h2-h3-nucleo.txt`) |

## H3 — Lecturas para decidir
**CA:** Dado un operador con permiso, cuando abre una entrega o un retiro por enlace directo, entonces ve los importes, las
líneas, quién fondeó/autorizó y el destino enmascarado; otro rol, otro usuario o sin token no ve nada.
**DoD:** pruebas web + integración con matriz negativa; respuesta mínima revisada.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `GET /entregas/{id}` | 200 con líneas; 404/403/401 | `webTest` + `integrationTest` | HECHO (`evidencia/h1-h3-verde-despues.txt` (CU22LecturaDeEntregasTest, LecturaDeEntregasWebTest)) |
| H3.S1.M2 | `GET /entregas` paginado por cursor, filtro `POR_AUTORIZAR`/`POR_EMITIR`/estado, orden determinista | páginas sin solape | ídem | HECHO (ídem) |
| H3.S2.M1 | `GET /billetera/retiros/{id}` con destino enmascarado, titular, último cambio y enfriamiento | 200; 403/401; lectura auditada | `:servicios:nucleo-financiero:webTest` + `integrationTest` | HECHO (`evidencia/h2-h3-nucleo.txt`) |

## H4 — Contratos y artefactos generados
**CA:** Dado el cambio, cuando se regeneran clientes, Postman y catálogo, entonces no hay diferencias pendientes y el contrato
declara versión, compatibilidad y errores.
**DoD:** generadores corridos, `git status` limpio tras una segunda corrida.
**Estado:** A MEDIAS (H4.S1.M2: Dart sin analizar)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Versiones y notas en `entregas.yaml` (2.3.0) y `nucleo-financiero.yaml` | descripción con convivencia | lectura + `generarServidorOpenApi` OK | HECHO (entregas 2.3.0, nucleo-financiero 1.6.0) |
| H4.S1.M2 | Clientes Angular/Dart regenerados | compilan | `./gradlew generarClienteAngular generarClienteDart` | HECHO (2026-12-07, conciliación): Angular: typecheck del backoffice EXIT 0 (evidencia previa de este trabajo). Dart: `generateOpenApiClients` EXIT 0 + `dart pub get` + `build_runner` + `dart analyze` del cliente de entregas con Flutter 3.44.8 (Dart 3.12.2): **0 errores, 1 warning** `unused_import` en `lib/src/api/default_api.dart` (código generado, gitignored) → compila ([generación](../2026-12-07-conciliacion-planes/evidencia/h4s1m2-generar-clientes.txt), [analyze](../2026-12-07-conciliacion-planes/evidencia/h4s1m2-dart-analyze-entregas.txt)) |
| H4.S1.M3 | Postman y catálogo de operaciones regenerados | segunda corrida sin diff | `yarn postman` · `python3 scripts/generar_catalogo_operaciones.py` | HECHO (`evidencia/h4-artefactos.txt`) |

## H5 — Regresión, reporte y entrega
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Regresión de entregas y nucleo-financiero | verde | `test webTest integrationTest` de ambos | HECHO (`evidencia/h1-h3-verde-despues.txt`, `evidencia/h2-h3-nucleo.txt`) |
| H5.S1.M2 | REPORTE.md (avance primero) | gate PASS | `python3 .claude/hooks/report_gate.py --self-test` | HECHO |
| H5.S1.M3 | Push y aviso a la orquestadora | rama remota | `git ls-remote origin claude/mvp-ejec10-entregas-stepup` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El portal (otra sesión) todavía no manda `evidenciaMfa` | operadores bloqueados tras la fecha | convivencia con fecha declarada (A3) |
| Docker en este contenedor se cae | sin `integrationTest` | `dockerd` levantado a mano; se baja al cerrar |
| Mayor de `nucleo-financiero` no consultable desde `entregas` | R2 queda sobre el fondeo (A1) | registrado como pendiente de contrato, no como hecho |

## Desvíos registrados durante la ejecución
- `fondeo_entrega.fondeada_por` (expandir, anulable) agregado: sin él no hay «quién fondeó» (H3). Por la fuente única.
- La base ya tenía `ck_entrega_segregacion` (R-SEG-04): CU-28 ahora anota `ejecutada_por`, así la base respalda R1.
- Cifra «363 tablas» → 364 en README y planes: la exige `verificar_boveda.py` (gate de CI) por la tabla nueva.
- `prueba_humo.sql`: 55 → 57 tablas selladas (las dos nuevas append-only).
- `entregas` suma `libs.spring.boot.oauth2` al compilar (ya estaba en ejecución vía comun-web) + lockfile.
- Prueba web `faltaElSaldoRetenido` (400 sin saldoRetenido) reemplazada: el contrato 2.3.0 cambia ese requisito (R2).
- Rastro de lectura en `comun.registro_acceso_datos` para `GET /entregas*`: no aplicado (entregas no conoce el
  `usuario_id` del beneficiario, solo `participante_id` de grupos); riesgo residual en el REPORTE.
- Gates de CI que obligaron cambios (todos verificados en verde): barrido de 300 líneas (se extrajo
  `CondicionesDeEmision`, se partió la prueba de step-up, se movieron pruebas web a `RetiroPorIdWebTest`);
  `verificar_seguridad.py` (SQL fijo y parametrizado en las lecturas); `verificar_criterios.py` (prefijo `rls ·` en las
  pruebas con rol real; los escenarios Gherkin en la bóveda quedan pendientes); `verificar_pruebas_web.py` (trinquete:
  `emitirOrdenDesembolso` ya no diverge de su contrato).

## H6 — Segundo lote de la orquestadora (2026-12-02, 01:12–01:57)
Pedido: B-33 (dato financiero/personal en MDC y logs), B-34 (`GET /entregas/mi-cobro`), R4-17 (el «reintento» del
fondeo es una escritura), Gherkin en la bóveda, rastro de lectura, y `ci_pasos.sh` con «FALLOS: ninguno».
**CA:** Dado el backend de entregas, cuando se registra una cuenta o se autoriza/emite, entonces ningún log ni MDC lleva
datos de la persona ni importes; el beneficiario lee SOLO su propia entrega; repetir el fondeo no reescribe cifras y el
refondeo es un POST explícito que se rechaza después de autorizar.
**DoD:** pruebas con rol real rojo→verde, matriz negativa, contrato 2.4.0, clientes regenerados, `ci_pasos.sh` sin fallos.
**Estado:** HECHO (H6.S4.M3 cerrado por H7.S4.M1)

Hechos: `CuentasBancariasController.java:51` hace `Traza.marcarCasoDeUso("CU-18", cuerpo.getEntidadFinanciera())`
(`usr=` del MDC); `CU22LiquidarEntrega` loguea `neto=` y `CU28EmitirDesembolso` `monto=`. `RegistroDelFondeo.registrar`
completa un fondeo `CON_PENDIENTE` cuando se vuelve a pedir el mismo `POST /entregas/pozo-completo`; la saga automática
(`EntregaAutomatica`) depende de eso para completar con un aviso posterior. Propuesta de EJEC-3:
`GET /entregas/mi-cobro?grupoId=` con turno, cuenta destino enmascarada y entrega. `entregas` no conoce la relación
usuario→participante: la pide a `grupos` por contrato (`GET /grupos/participaciones`, token de quien consulta).
Decisiones: R4-17 → `POST /entregas/pozo-completo` sobre un fondeo existente devuelve el guardado SIN escribir; el refondeo
es `POST /entregas/{entregaId}/refondeo` (ENTREGA_EJECUTAR, Idempotency-Key, idempotente por estado, evento
`entregas.pozo_refondeado` + historial) y se rechaza con AP-CU22-17 si la entrega no está bloqueada por fondo o programada;
la saga usa el refondeo explícito. B-34 → `turnoNumero` no existe en la réplica `turno_del_grupo`: se devuelve `turnoId`.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Prueba B-33: el MDC `usr` durante CU-18 no es la entidad; ningún log de entregas lleva importes | roja antes | `webTest`/`integrationTest` dirigidos | HECHO (`evidencia/h6-b33.txt`) |
| H6.S1.M2 | Quitar entidad del MDC e importes de las bitácoras | pasa | ídem | HECHO (`evidencia/h6-b33.txt`) |
| H6.S2.M1 | Prueba R4-17: repetir `fondear` no reescribe; refondeo explícito completa; tras autorizar → AP-CU22-17 | roja antes | `integrationTest --tests '*CU22RefondeoTest*'` | HECHO (`evidencia/h6-r417.txt`) |
| H6.S2.M2 | Separar fondear (sin reescritura) de refondear (POST) y la saga usa refondear | pasa; CU-133 en verde | ídem + suite | HECHO (`evidencia/h6-r417.txt`) |
| H6.S3.M1 | Prueba B-34 (rol real + doble de grupos por HTTP): solo la propia; ajeno/no integrante → 403; grupos caído → 503 | roja antes (ruta ausente en 2.3.0; RLS del rastro) | `integrationTest` + `webTest` | HECHO (`evidencia/h6-b34.txt`) |
| H6.S3.M2 | `GET /entregas/mi-cobro` con lectura auditada (afectado = quien consulta) | pasa | ídem | HECHO (`evidencia/h6-b34.txt`) |
| H6.S4.M1 | Contrato 2.4.0 + clientes Angular/Dart + Postman + catálogo | segunda corrida igual | generadores ×2 | HECHO (`evidencia/h6-b34-artefactos.txt`) |
| H6.S4.M2 | Gherkin de las pruebas de negocio nuevas en `docs/CasosDeUso` (CU-22, CU-28, CU-11) | `verificar_criterios` y `verificar_boveda` OK | scripts | HECHO (`evidencia/h6-ci-pasos.txt`, pasos 6 y 6d) |
| H6.S5.M1 | `ci_pasos.sh` con el árbol commiteado | «FALLOS: ninguno» | `bash .../ci_pasos.sh` | HECHO (`evidencia/h6-ci-pasos.txt`) |
| H6.S3.M3 | Política `pol_registro_acceso_datos_propio` (solo INSERT con consultor = afectado = sesión) por la fuente única: sin ella el rastro de la lectura propia viola RLS (hallado por la prueba con rol real) | rastro propio pasa; rastro de otro y SELECT rechazados | `generar_ddl.py` ×2 + `integrationTest --tests '*CU22MiCobroTest*'` | HECHO (`evidencia/h6-b34.txt`) |
| H6.S4.M3 | Rastro de lectura de `GET /entregas` y `/entregas/{id}` del OPERADOR con el usuario afectado (90.2.7) | fila en `registro_acceso_datos` por lectura | prueba con rol real | HECHO por H7.S4.M1 (R10-06): el afectado sale de la réplica de turnos (pacto v2, `titularUsuarioId`) o del título cedido; sin él, la fila no se muestra |
| H6.S5.M2 | Lo que `ci_pasos.sh` encontró: catálogo de datos desactualizado (tablas del lote 1) y `*_STEP_UP_EXIGIDO_DESDE` sin valor en Compose | pasos 6i y 6h en verde | `ci_pasos.sh` | HECHO (`evidencia/h6-ci-pasos.txt`) |
| H6.S5.M3 | Regresión `--rerun-tasks` de entregas y nucleo-financiero (check, test, webTest, integrationTest, testBarrido) | 0 fallos | `./gradlew ... --rerun-tasks` | HECHO (`evidencia/h6-regresion.txt`) |

## H7 — Correcciones de REV-10 (FAIL @ 66a6bcc7, `claude/mvp-rev10-entregas` 234937ac) · 2026-12-02
Pedido de la orquestadora: R10-01 (bloqueante), R10-02, R10-03, R10-06 (altas), R10-04/05/07/09 (medias), bajas
aplicadas o registradas; `ci_pasos.sh` sin fallos, regresión `--rerun-tasks`, evidencia 91.6 del desembolso.
**CA:** Dado un emisor con ENTREGA_EJECUTAR, cuando ordena el pago de una entrega AUTORIZADA a una cuenta que no es del
beneficiario de esa entrega (o cuyo titular no se puede confirmar), entonces se rechaza en el servidor y la base lo impide
aunque el servidor falle; una cuenta autodeclarada nunca queda VERIFICADA; una evidencia step-up sirve para UN acto, de
UN servicio, sobre UN recurso y UN monto; toda lectura de entregas del operador deja rastro con el afectado.
**DoD:** pruebas con rol real rojo→verde por hallazgo, `ci_pasos.sh` «FALLOS: ninguno», regresión `--rerun-tasks`.
**Estado:** HECHO (con dependencias declaradas de grupos, identidad y una decisión de negocio; ver REPORTE)

Hechos (descubrimiento): `CondicionesDeEmision.java:64` solo mira estado y enfriamiento de la cuenta; el trigger
`fn_des_validar_cuenta_destino` (Restricciones.md, R-DES-02) igual. `entregas` conoce al beneficiario solo como
`participante_id`; la réplica `turno_del_grupo` (pacto `grupos-entregas-turnos-asignados`, PROPUESTA del consumidor:
grupos todavía no lo emite) trae `titular_participante_id` y no el usuario. La saga automática NO emite órdenes (solo el
camino manual). CU-18 define tres métodos (micro-depósito, consulta al proveedor, comprobante revisado por soporte); no
hay en el código verificador ni flujo de revisión por operador (`VERIFICACION_RESOLVER` es KYC de identidad). La
evidencia step-up de identidad lleva `aud` fijo y solo `proposito` (`docs/auditoria-produccion/contratos/step-up-jwt.md`).

Decisiones:
- R10-01: el titular del turno se recibe de su dueño por el pacto que ya existe, ampliado (consumidor) con
  `turnos[].titularUsuarioId` → columna `turno_del_grupo.titular_usuario_id` (expandir). Emitir exige que la cuenta sea
  de ese usuario, verificada y fuera de enfriamiento, y que la réplica confirme que el titular vigente ES el beneficiario
  de la entrega; si no se puede confirmar → rechazo (falla cerrado). La base lo repite en el trigger R-DES-02.
  Mientras grupos no emita el campo, la emisión manual queda cerrada (lo que pide REV-10: «sin eso, no habilitar»).
- R10-02: no hay método implementado ni flujo de revisión: la declaración del titular deja la cuenta PENDIENTE (no
  elegible). Quién la verifica = DECISION_REQUIRED (Pablo / Seguridad, F3.L2.M03, P-08). Las pruebas que necesitan una
  cuenta verificada usan un doble DECLARADO del verificador (fixtura).
- R10-03: entregas exige `aud=aportaya-entregas` y los claims `acto`, `recurso` (entregaId) y `monto`+`moneda` (neto) ;
  núcleo exige para la aprobación `acto`, `recurso` (ordenId) y `monto`+`moneda`. Contrato v2 propuesto a identidad
  (emisor, otro carril): hasta que lo emita, la evidencia de identidad se rechaza (falla cerrado).
- R10-06: la lectura del operador registra al afectado resuelto por la réplica; fila sin titular confirmado → no se
  muestra (lista: se cuenta en `omitidasSinTitular`; detalle: 503 AP-CU22-20).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Prueba R10-01 (rol real): emisor manda a SU cuenta → rechazo; a la del beneficiario → orden; titular sin confirmar → rechazo; la base rechaza el INSERT directo | roja antes | `integrationTest --tests '*CU28TitularDelDestinoTest*'` | HECHO (`evidencia/h7-r1001-rojo.txt`, `h7-r1001-verde.txt`) |
| H7.S1.M2 | `titular_usuario_id` en la réplica por la fuente única + trigger R-DES-02 con titular | DDL ×2 idéntico | `generar_ddl.py` ×2 | HECHO (segunda corrida idéntica; `ci_pasos` paso 5) |
| H7.S1.M3 | Pacto `turnos-asignados` v2 + consumidor guarda el usuario + `CondicionesDeEmision` compara | verde | ídem + suites del consumidor | HECHO (integrationTest entregas completo en verde) |
| H7.S2.M1 | R10-02: la declaración del titular deja PENDIENTE; `metodo` cerrado a los tres de CU-18 | roja antes | `integrationTest --tests '*CU18*'` + `webTest` | HECHO (`evidencia/h7-r1002-rojo.txt`, `h7-r1002-verde.txt`) |
| H7.S3.M1 | R10-03 entregas: aud propio + acto + recurso + monto; reuso cruzado (otra entrega, otro monto, aud de núcleo) rechazado | roja antes | `integrationTest --tests '*StepUp*'` | HECHO (`evidencia/h7-r1003-rojo.txt`, `h7-r1003-r1004-entregas-verde.txt`) |
| H7.S3.M2 | R10-03 núcleo: aprobación atada a orden y monto; evidencia de entregas no sirve | roja antes | `:servicios:nucleo-financiero:integrationTest --tests '*CU11AprobacionStepUpTest*'` | HECHO (`evidencia/h7-r1003-nucleo-rojo.txt`, `h7-nucleo-verde.txt`) |
| H7.S4.M1 | R10-06: rastro de lectura del operador en `GET /entregas` y `/{id}` con el afectado; sin titular → no se muestra | roja antes | `integrationTest --tests '*CU22LecturaDeEntregasTest*'` | HECHO (`evidencia/h7-r1006.txt`) |
| H7.S5.M1 | R10-04: tope duro de la convivencia en código (no posterior a 2026-12-15) + métrica de ausencia | arranque falla con fecha posterior | `test` dirigido | HECHO (`TopeDeConvivenciaTest` ×2 servicios; métrica de ausencia NO hecha: queda el WARN) |
| H7.S5.M2 | R10-05: refondeo idempotente por `Idempotency-Key` (2 disparos = 1 evento) | roja antes | `integrationTest --tests '*CU22RefondeoIdempotenteTest*'` | HECHO (`evidencia/h7-r1005.txt`; tabla `pedido_refondeo` append-only por la fuente única) |
| H7.S5.M3 | R10-07: núcleo `local` valida la evidencia de operador con el JWKS real | prueba del bean | `test` dirigido | HECHO (`ArranqueTest` perfil test: `EvidenciaDeOperadorJwt`; `h7-nucleo-verde.txt`) |
| H7.S5.M4 | R10-09: cambio de semántica declarado (changelog + corte) en los dos contratos | `ci_pasos` | revisión + gates | HECHO (entregas 2.5.0 y núcleo 1.7.0 con «CAMBIOS DE SEMANTICA DECLARADOS COMO INCOMPATIBLES»; contrato step-up v2 propuesto a identidad; `h7-artefactos.txt`) |
| H7.S5.M5 | Bajas: R10-08 retirar los caminos sin step-up; R10-11 `puedeDecidir`; R10-10/12/13 registradas | pruebas | suites | HECHO (R10-08: el camino sin clave pasa por el step-up; R10-11 `h7-r1011.txt`; R10-10/12/13 registradas en el reporte) |
| H7.S6.M1 | `ci_pasos.sh` + regresión `--rerun-tasks` + evidencia 91.6 + reporte + push + aviso | «FALLOS: ninguno», 0 fallos | comandos | HECHO (`evidencia/h7-ci-pasos.txt`, `h7-regresion.txt`, `h7-dinero-91-6.txt`, `h7-esquema.txt`) |

## H8 — REV-10 2.ª pasada (FAIL condicionado @ ced6d9ea, `claude/mvp-rev10-entregas` @ db9fa0cb) · 2026-12-02
Pedido: R10-14 (alta), R10-16 (media), R10-17 (info, revisar), R10-10 si es barato. R10-15 va a EJEC-13 (no se toca).
**CA:** Dada una base con cuentas VERIFICADA autodeclaradas antes del fix, cuando se aplica el esquema, entonces quedan
PENDIENTE con rastro (motivo, fecha), ya no reciben desembolso y la base no acepta VERIFICADA sin referencia del
verificador; el corte del step-up es configuración validada y documentada; entregas no ejecuta nada de otro esquema.
**DoD:** prueba sobre base con historia (conteo antes/después), rol real, `ci_pasos.sh` «FALLOS: ninguno», regresión
`--rerun-tasks`.
**Estado:** HECHO (P-25 y P-18 siguen como decisiones de Pablo; ver REPORTE)

Hechos: no hay migraciones versionadas; el patrón para corregir datos es el de GU-17 (`generar_ddl.py`
→ `sql/15_infra/correccion_gu17_fecha_ficticia.sql`, idempotente, incluido por `aplicar.sql`). El rastro de auditoría
común es `comun.bitacora_evento` (append-only, el hash lo pone el disparador). Lo único que entregas ejecuta fuera de
su esquema es `aportes.fn_ent_usuario_beneficiario` (R10-17); `comun.registro_acceso_datos` es el registro compartido.
Decisiones: (1) toda VERIFICADA sin `verificacion_ref` es autodeclarada (nunca existió verificador): vuelve a PENDIENTE;
(2) el corte vuelve a ser configuración (R10-16 reemplaza el tope duro de R10-04 por pedido de la orquestadora; la fecha
la decide Pablo, P-18); (3) R10-10 se registra: arreglarlo exige que grupos liste participaciones no vigentes.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Prueba R10-14 sobre base con historia: cuenta VERIFICADA autodeclarada → tras aplicar, PENDIENTE con rastro y sin desembolso | roja antes | `integrationTest --tests '*CU28CuentaHeredadaTest*'` + guion sobre base vieja | HECHO (`evidencia/h8-r1014-base-con-historia.txt`: ANTES 1 VERIFICADA autodeclarada → DESPUES PENDIENTE + rastro; 2.ª corrida 0 filas; `CU28CuentaHeredadaTest` 2/2) |
| H8.S1.M2 | `verificacion_ref` + corrección generada + CHECK + trigger R-DES-02 por la fuente única | DDL ×2 idéntico; segunda corrida 0 filas | `generar_ddl.py` ×2 + guion | HECHO (semilla dev con referencia SINTÉTICA del verificador; `ci_pasos` paso 5) |
| H8.S2.M1 | R10-16: corte configurable validado al arrancar (sin tope duro) + runbook | arranque falla con fecha inválida | `test --tests '*TopeDeConvivenciaTest*'` (×2) | HECHO (2/2 en cada servicio; `docs/operacion/step-up-corte.md`) |
| H8.S2.M2 | R10-16: estado honesto de las firmas para el portal (`GET /entregas/firmas/estado`) | 200 con corte, convivencia y omitidas | `webTest` + `integrationTest` | HECHO (`EstadoDeLasFirmasWebTest` 2/2, `CU22LecturaDeEntregasTest.estadoDeLasFirmas`; la pantalla del portal es de otra sesión) |
| H8.S3.M1 | R10-17: la función del beneficiario vive en `entregas`; entregas no ejecuta nada de otro esquema | grep 0 + suites verdes | `grep` + suites | HECHO (`evidencia/h8-r1017.txt`; la función vive en `entregas` y se retira de `aportes`) |
| H8.S4.M1 | `ci_pasos.sh` + regresión `--rerun-tasks` + reporte + push + aviso | «FALLOS: ninguno», 0 fallos | comandos | HECHO (`evidencia/h8-ci-pasos.txt`, `h8-regresion.txt`) |

## H9 — REV-13 (M1) vía orquestadora · 2026-12-02
Pedido: con una evidencia ADMIN v2 obtenida por un PARTICIPANTE, entregas frenaba la firma solo por RLS y respondía
500. Identidad lo cortará en origen (EJEC-13), pero entregas no puede depender de eso.
**CA:** Dada una sesión que no es de operador (rol del token ≠ `BACKOFFICE`, el que emite identidad para el personal,
`SesionesController.ROL_DE_OPERADOR`), cuando intenta autorizar una entrega o emitir su orden, aunque traiga evidencia
válida, entonces recibe 403 con código de contrato (AP-CU22-22 / AP-CU28-14), sin tocar la base ni gastar la evidencia.
**DoD:** prueba con rol real roja antes (500/DataAccess) y verde después; prueba web 403; suites y `ci_pasos.sh`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Prueba: un PARTICIPANTE con evidencia ADMIN v2 válida autoriza / emite → 403 AP-CU22-22 / AP-CU28-14, nada cambia | roja antes | `integrationTest --tests '*CU22ActorOperadorTest*'` | HECHO (`evidencia/h9-actor-operador.txt`: antes DataAccessException de RLS) |
| H9.S1.M2 | Chequeo del rol del actor en el servicio antes de la base + 403 en el advice + contrato | verde; suites | `integrationTest` + `webTest` | HECHO (135/135 y 91/91; 32 pruebas heredadas que firmaban como participante, corregidas) |
| H9.S1.M3 | `ci_pasos.sh` + regresión `--rerun-tasks` + reporte + push + aviso | «FALLOS: ninguno» | comandos | HECHO (`evidencia/h9-ci-regresion.txt`) |

## H10 — El mismo control en núcleo (aprobar / rechazar retiro) · 2026-12-02
**CA:** Dada una sesión que no es de operador (`BACKOFFICE`), cuando aprueba o rechaza un retiro en revisión, aunque traiga
permiso o evidencia ADMIN v2 válida, entonces recibe 403 con código de contrato (AP-CU11-17), sin tocar la base.
**DoD:** prueba con rol real `svc_nucleo_financiero` roja antes y verde después; web 403; `ci_pasos.sh`; regresión núcleo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H10.S1.M1 | Prueba: un PARTICIPANTE con evidencia ADMIN v2 válida aprueba / rechaza → AP-CU11-17 y la orden sigue EN_REVISION | roja antes | `:servicios:nucleo-financiero:integrationTest --tests '*CU11AprobacionStepUpTest*'` | HECHO (`evidencia/h10-actor-operador-nucleo.txt`: antes «AP-CU11-01 esa orden no existe» por RLS) |
| H10.S1.M2 | Chequeo del actor en `ResolucionDeRetiro` antes de la base + 403 + contrato | verde; suites | `integrationTest` + `webTest` | HECHO (suites de núcleo en verde; 8 pruebas heredadas que aprobaban como participante, corregidas) |
| H10.S1.M3 | `ci_pasos.sh` + regresión núcleo `--rerun-tasks` + reporte + push + aviso | «FALLOS: ninguno» | comandos | HECHO (`evidencia/h10-ci-regresion.txt`) |

## H11 — R10-18: órdenes en vuelo hacia una cuenta degradada (REV-10 3.ª pasada @2d8b04b9) · 2026-12-02
**CA:** Dada una orden viva (ENVIADA_A_PROVEEDOR / EN_PROCESO) cuya cuenta destino ya no está apta (no VERIFICADA, sin
`verificacion_ref`, en enfriamiento o de otro titular), cuando llega la respuesta del proveedor, entonces la orden NO se
acredita: pasa a `RETENIDA`, la entrega no queda ENTREGADA, no sale `desembolso_acreditado` (que lleva el asiento) y se
abre una incidencia del sistema; la base rechaza acreditar con cualquier rol. Cuando la corrección R10-14 degrada una
cuenta, sus órdenes vivas quedan `RETENIDA` con rastro y conteo. Un operador distinto de quien emitió, con step-up, puede
anular una orden `RETENIDA` sin pago informado: pasa a `CANCELADA` y la entrega vuelve a admitir una orden.
**DoD:** pruebas con rol real `svc_entregas` rojas antes y verdes después (incluida base con historia); contrato 2.6.0 +
clientes + Postman + catálogo; `ci_pasos.sh`; regresión entregas `--rerun-tasks`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H11.S1.M1 | Pruebas rojas: acreditar con cuenta degradada; la corrección R10-14 deja órdenes vivas; anular | rojas antes | `:servicios:entregas:integrationTest --tests '*CU28OrdenEnVuelo*'` | HECHO (`evidencia/h11-orden-en-vuelo.txt`: 4/4 rojas antes — ACREDITADA, EN_PROCESO, la base aceptaba, la corrección no tocaba la orden) |
| H11.S1.M2 | Fuente única: estado `RETENIDA`, columnas de anulación, tipo de incidencia, índice de orden viva sin CANCELADA, función `entregas.fn_des_cuenta_no_apta`, trigger también en UPDATE, cuatro ojos en la base, corrección R10-14 extendida | `generar_ddl.py` + `aplicar.sql` dos veces sin error, deriva en verde | `python scripts/generar_ddl.py && psql -f sql/aplicar.sql` ×2 | HECHO (`evidencia/h11-r1018-base-con-historia.txt`, `h11-base-nueva-semillas-humo.txt`) |
| H11.S1.M3 | `anotarRespuesta` re-verifica la cuenta antes de acreditar o reintentar; respuesta tardía sobre CANCELADA no acredita | M1 verde | integrationTest | HECHO (CU28OrdenEnVueloTest 4/4, CU28Test/CU28RechazosTest/CU28CuentaHeredadaTest verdes) |
| H11.S1.M4 | Caso de uso + endpoint `POST /desembolsos/{ordenId}/anulacion` (operador, permiso, step-up acto ANULAR_DESEMBOLSO, cuatro ojos, idempotente por estado) con matriz negativa | verde | integrationTest + webTest | HECHO (CU28AnulacionTest 7/7, AnulacionDeOrdenWebTest 4/4) |
| H11.S1.M5 | Contrato 2.6.0 + clientes Angular/Dart + Postman + catálogo regenerados | generadores sin diff pendiente | `ci_pasos.sh` | HECHO (segunda corrida idéntica; typecheck del backoffice EXIT 0; `ci_pasos` «FALLOS: ninguno») |

## H12 — R10-20: el corte del step-up sin valor por omisión · 2026-12-02
**CA:** Dado entregas o núcleo sin `*_STEP_UP_EXIGIDO_DESDE`, cuando arranca, entonces falla con un mensaje que nombra la
propiedad (regla 90.3.4); el comentario de `ExigenciaDeStepUp` nombra la ruta real.
**DoD:** prueba de arranque sin la variable, roja antes y verde después, en los dos servicios.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H12.S1.M1 | Prueba de arranque sin la propiedad (entregas y núcleo) | roja antes | `--tests '*TopeDeConvivencia*'` | HECHO (`evidencia/h12-sin-omision.txt`: roja en los dos servicios) |
| H12.S1.M2 | Sin omisión en `application.yml` y en el compose de Coolify (`${VAR}` a secas, como los demás secretos obligatorios), comentario corregido | verde | ídem + `ci_pasos.sh` | HECHO (verde; arranques reales con la variable declarada) |
| H12.S1.M3 | `ci_pasos.sh` + regresión entregas y núcleo `--rerun-tasks` + reporte + push + aviso | «FALLOS: ninguno» | comandos | HECHO (`evidencia/h11-ci-regresion.txt`; 1 falla en la 1.ª corrida, PRODUCT_BUG del mensaje del trigger, corregida) |

| H11.S1.M6 | (descubierta) Las semillas de dev no corrían desde R10-01 (H7): sin la réplica `turno_del_grupo` el trigger no sabía a quién se paga. Réplica sembrada desde el participante del grupo | `sembrar_dev.sql` rc=0 dos veces | `psql -f 61_dev/sembrar_dev.sql` ×2 | HECHO (`evidencia/h11-base-nueva-semillas-humo.txt`) |
| H11.S1.M7 | (descubierta) `prueba_humo.sql` buscaba el índice por su nombre viejo | humo sin FALLA sobre base limpia | `psql -f 50_verificacion/prueba_humo.sql` | HECHO (165 OK; la única línea ERROR es el rechazo R-BIL-01 a propósito) |

Decisiones H11 (registradas, a confirmar con Pablo):
- Contra-asiento: no corresponde. El único asiento de un desembolso viaja en `entregas.desembolso_acreditado`
  (núcleo solo consume ese evento); una orden RETENIDA o CANCELADA nunca lo emitió.
- Una orden RETENIDA con pago informado por el proveedor (`referencia_proveedor` presente) NO se anula: la plata salió y
  anularla habilitaría un segundo pago. Queda la incidencia CRITICA para recuperar (DECISION_REQUIRED, P-14/P-25).
- La anulación no le avisa al proveedor (no hay integración, P-14): una respuesta tardía de pago sobre una CANCELADA no
  acredita y abre incidencia CRITICA.

## H13 — REV-10 4.ª pasada (FAIL @93fccb49): R10-21 y R10-23 · 2026-12-02
**CA (R10-21):** Dada una orden RETENIDA y vencida la convivencia, cuando otro operador la anula con una evidencia v2 REAL
(firmada por el JWKS, acto ANULAR_DESEMBOLSO, atada a la entrega y al monto), entonces la orden se anula y el `jti` queda
consumido con ese acto (antes: 500 por `ck_evidencia_step_up_entrega_acto`); sin evidencia AP-CU28-19, reusada o de otro
acto AP-CU28-20.
**CA (R10-23):** Dada una orden RETENIDA que llegó al proveedor (intento PENDIENTE o TIMEOUT), cuando se anula, entonces
se le pide la cancelación al proveedor FUERA de la transacción: si confirma → CANCELADA con su referencia y la entrega
admite otra orden; si no contesta o no se sabe → ANULACION_PENDIENTE (viva: la entrega NO admite otra orden); si la
rechaza → vuelve a RETENIDA con incidencia CRITICA (409 AP-CU28-21). Una RETENIDA sin intento abierto (el proveedor ya
contestó un fallo) se anula directo. La base no deja pasar a CANCELADA una orden con intento abierto sin la referencia
de cancelación. Un pago tardío nunca deja dos pagos.
**DoD:** pruebas con rol real rojas antes y verdes después; contrato 2.7.0 + artefactos; `ci_pasos.sh`; regresión
entregas y núcleo `--rerun-tasks`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H13.S1.M1 | Prueba roja R10-21: anular con evidencia v2 real (3 niveles) | roja antes (500) | `integrationTest --tests '*CU28AnulacionStepUpTest*'` | HECHO (`evidencia/h13-rojo.txt`: violates check constraint ck_evidencia_step_up_entrega_acto) |
| H13.S1.M2 | CHECK del acto ampliado por la fuente (`.puml` + `CK_AMPLIADOS`); revisar los demás almacenes de evidencia | verde | ídem + `generar_ddl.py` | HECHO (2/2; núcleo guarda su evidencia en `evidencia_mfa_consumida`, sin CHECK de acto: no tiene el hueco) |
| H13.S2.M1 | Pruebas rojas R10-23: proveedor confirma / no contesta / rechaza, pago tardío, barrera de la base | rojas antes | `integrationTest --tests '*CU28AnulacionProveedorTest*'` | HECHO (rojo reproducido en un worktree de 93fccb49: CANCELADA con intento abierto y segunda orden emitida) |
| H13.S2.M2 | Puerto `CancelacionDeDesembolso` (adaptador de producción: DESCONOCIDA, P-14) + estado ANULACION_PENDIENTE + `cancelacion_proveedor_ref` + trigger R-DES-07 | verde | ídem | HECHO (5/5; Anulación 7/7, OrdenEnVuelo 4/4, web 96) |
| H13.S2.M3 | Contrato 2.7.0 (202 ANULACION_PENDIENTE, 409 AP-CU28-21) + artefactos + bóveda CU-28 | `ci_pasos.sh` sin fallas | `ci_pasos.sh` | HECHO (artefactos regenerados; `ci_pasos` «FALLOS: ninguno» sobre 64c1774f) |
| H13.S3.M1 | Regresión `--rerun-tasks` entregas + núcleo, reporte, push y aviso | 0 fallos | comandos | HECHO (`evidencia/h13-ci-regresion.txt`) |

Decisiones H13 (a confirmar): el contrato real de cancelación con el proveedor no existe (P-14): el adaptador de
producción contesta «no se sabe» siempre (falla cerrado: nada se libera sin confirmación); se prueba contra un doble en
los tres niveles (regla 65). «Llegó al proveedor» = tiene un intento PENDIENTE o TIMEOUT.

## H14 — Retoma 2026-12-02: REV-10 5.ª pasada (R10-23 TIMEOUT, R10-25), REV-13 B6 y P-25 (verificador de cuentas)
Fuentes: `origin/claude/mvp-rev10-entregas` @d970c1c9 (`INFORME.md`, 5.ª pasada: R10-21 PASS, **R10-23 FAIL**, R10-25
Baja); `origin/claude/mvp-ejec13-stepup-v2` `docs/trabajo/2026-12-02-rev13-stepup-v2/INFORME.md` (B6, Baja, contrato de
EJEC-10); `origin/claude/nice-mayer-29szbv` `docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md` («Decisiones de Pablo
del 2026-12-02», **P-25**: la cuenta del beneficiario la verifica un operador de backoffice con step-up v2, con bitácora; ni
micro-depósito ni proveedor). Alcance: solo `servicios/entregas`, su contrato, el esquema de `entregas` por la fuente única
y los artefactos generados. OUT: `servicios/identidad` (EJEC-13), `apps/**` (portal), núcleo salvo la regresión.

**CA (R10-23 TIMEOUT):** Dada una orden cuyo proveedor contestó `codigoError=TIMEOUT` (desenlace desconocido), cuando se
graba el intento, entonces queda `resultado=TIMEOUT` (no FALLIDO), y si la orden queda RETENIDA y se anula con el proveedor
en «no se sabe», queda ANULACION_PENDIENTE (nunca CANCELADA sin confirmación).
**CA (R10-25):** Dada una ANULACION_PENDIENTE pedida por O, cuando otro operador P (no el emisor) la retoma con su propia
evidencia, entonces se vuelve a preguntar al proveedor (antes: 409 AP-CU28-15 para todos menos O).
**CA (B6):** Dada una evidencia ANULAR_DESEMBOLSO pedida para la orden A, cuando se usa para anular la orden B de la misma
entrega y mismo monto, entonces 409/422 AP-CU28-20 y nada se gasta: `recurso` = el id de la ORDEN.
**CA (P-25):** Dada una cuenta destino PENDIENTE, cuando un OPERADOR (`BACKOFFICE`) con permiso `VERIFICACION_RESOLVER`,
que no es su titular, la verifica con evidencia step-up v2 (`acto=VERIFICAR_CUENTA_DESTINO`, `recurso` = la cuenta, sin
monto) y una `Idempotency-Key`, entonces la cuenta queda VERIFICADA con `verificacion_ref` = el registro de la decisión,
`bloqueada_hasta = ahora + enfriamiento` (91.3.3: no cobra hasta que pase), una fila append-only de la decisión y una en
`comun.bitacora_evento`; repetir con la misma clave devuelve lo mismo sin escribir; un participante → 403; el titular
operador → rechazo (también en la base); sin evidencia tras el corte, evidencia de otra cuenta, otro acto o reusada →
rechazo sin efecto; una cuenta ya decidida → 409.
**DoD:** pruebas con rol real `svc_entregas` rojas antes / verdes después; `generar_ddl.py` ×2 sin diff; contrato
2.8.0 + artefactos; `ci_pasos.sh` «FALLOS: ninguno»; regresión entregas y núcleo `--rerun-tasks`; push tras cada lote.
**Estado:** HECHO en lo de entregas (nube, 2026-12-02; peldaño TESTED). Fuera de este repo-carril queda la emisión de `VERIFICAR_CUENTA_DESTINO` sin monto en identidad (EJEC-13) y el portal.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H14.S1.M1 | Prueba roja R10-23: TIMEOUT grabado FALLIDO y anulación directa a CANCELADA | roja antes | `integrationTest --tests '*CU28AnulacionTimeoutTest*'` | HECHO (`evidencia/h14-rojo.txt`: expected TIMEOUT but was FALLIDO ×2) |
| H14.S1.M2 | TIMEOUT/GATEWAY_TIMEOUT → `resultado=TIMEOUT` en `anotarRespuesta` y `RetencionEnVuelo` | verde | ídem + `*CU28AnulacionProveedorTest*` | HECHO (nube: `evidencia/h14-verde-nube.txt`, 19/19; fixtura de `CU28AnulacionTest` corregida, TEST_BUG) |
| H14.S1.M3 | R10-25: otro operador (no emisor) retoma una ANULACION_PENDIENTE con su evidencia | verde (roja antes) | ídem | HECHO (nube: `evidencia/h14-verde-nube.txt`, `otroOperadorRetomaLaPendiente` verde) |
| H14.S2.M1 | B6: prueba roja «evidencia de la orden A anula la orden B» (quedó en `CU28AnulacionStepUpTest`) | roja antes | `integrationTest --tests '*CU28AnulacionStepUpTest*'` | HECHO (`evidencia/h14-rojo.txt`: la evidencia vieja atada a la entrega anula, «Expecting code to raise a throwable») |
| H14.S2.M2 | B6: `recurso` de ANULAR_DESEMBOLSO = id de la orden (atadura separada del consumo por entrega) + contrato `step-up-jwt.md` | verde + suites de anulación verdes | `*CU28Anulacion*` | HECHO (código verde en la nube 19/19 `*CU28Anulacion*`; contrato entregas 2.8.0 declara el cambio INCOMPATIBLE de `recurso`; `step-up-jwt.md` actualizado con el pendiente de identidad) |
| H14.S3.M1 | P-25 esquema: `entregas.verificacion_cuenta_destino` append-only (jti y clave únicos) + trigger «el verificador no es el titular» por la fuente única | `generar_ddl.py` ×2 sin diff | `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/` | HECHO (`generar_ddl.py` ×2 idéntico; `aplicar.sql` ×2 rc=0 sobre base existente; humo 165 OK / 0 FALLA, 59 selladas; `evidencia/h14-p25-esquema.txt`) |
| H14.S3.M2 | P-25 step-up sin monto: acto VERIFICAR_CUENTA_DESTINO (atadura sin monto ni moneda) | unitaria verde | `test --tests '*EvidenciaDeStepUpJwt*'` | HECHO (cubierta con el validador de PRODUCCION y JWKS real en `CU18VerificacionPorOperadorTest`: sin monto pasa; con monto, otro acto u otra cuenta → AP-CU18-09; desvío: no unitaria aparte) |
| H14.S3.M3 | P-25 caso de uso `CU18VerificarPorOperador` (operador, titular≠operador, idempotencia, step-up, enfriamiento, bitácora, evento) | 3 niveles + authz negativa verdes | `integrationTest --tests '*CU18VerificacionPorOperadorTest*'` | HECHO (11/11 rol real; `evidencia/h14-p25-caso-de-uso.txt`) |
| H14.S3.M4 | P-25 contrato 2.8.0 `POST /cuentas-bancarias/{cuentaId}/verificacion-operador` + controlador con `@Permiso("VERIFICACION_RESOLVER")` | webTest verde | `webTest --tests '*VerificacionPorOperadorWebTest*'` | HECHO (webTest 4/4 + 13 existentes de cuentas; `evidencia/h14-p25-web.txt`) |
| H14.S3.M5 | Artefactos (Postman, catálogo de operaciones, catálogo de datos, clientes) y bóveda | `ci_pasos.sh` «FALLOS: ninguno» | `bash ci_pasos.sh` | HECHO (`ci_pasos.sh` «FALLOS: ninguno» en la 2.ª corrida; `evidencia/h14-ci-pasos.txt`) |
| H14.S4.M1 | Regresión `--rerun-tasks` entregas + núcleo, reporte y push | 0 fallos | `./gradlew :servicios:{entregas,nucleo-financiero}:{check,webTest,integrationTest,testBarrido} --rerun-tasks` | HECHO (entregas 62/100/169/2 y núcleo 112/119/528/4, 0 fallas, 0 omitidas; `ci_pasos.sh` final «FALLOS: ninguno»; `evidencia/h14-regresion.txt`) |

Ambigüedades H14 (supuesto tomado · a confirmar con Pablo):
- Permiso del verificador: no existe uno para cuentas destino; se reusa `VERIFICACION_RESOLVER` (resolver la verificación
  de una persona, roles de KYC) en vez de inventar un permiso y su reparto por rol.
- «Desenlace desconocido» del proveedor: `TIMEOUT` y `GATEWAY_TIMEOUT` (este último ya existe en las semillas). Sin
  contrato del proveedor (P-14) no hay más códigos.
- El acto VERIFICAR_CUENTA_DESTINO no lleva monto: `identidad` (EJEC-13) hoy exige monto para la audiencia de entregas;
  el contrato v2 se amplía aquí y se prueba contra el doble declarado del emisor (regla 65). Pendiente en identidad.
- Una cuenta RECHAZADA por el operador no se vuelve a abrir desde este flujo (el titular registra otra).

## H15 — REV-10 6.ª pasada (FAIL @f72f4580): R10-27 (P-25b), R10-28, R10-29, R10-30 y contrato consumidor de R10-26 · 2026-12-02 (NUBE, EJEC-10 relevo d)
Fuente: `origin/claude/mvp-rev10-entregas:docs/trabajo/2026-12-02-rev10-entregas/INFORME.md` (0 altas, 3 medias, 3 bajas).
**Decisión P-25b de Pablo (2026-12-02, vinculante, recibida en el pedido de la orquestadora):** el beneficiario puede pedir
revisión de una cuenta RECHAZADA; un SEGUNDO operador, distinto del que rechazó y con step-up v2, toma una decisión nueva.
Append-only: la decisión anterior queda; nunca UPDATE/DELETE sobre `verificacion_cuenta_destino`.
Alcance IN: `servicios/entregas`, su OpenAPI, el esquema de entregas por la fuente única (`docs/entidades/04_entregas_fondo.puml`,
`docs/Restricciones.md` R-DES-08, `scripts/modelo.py` override de FK) y artefactos generados que no estén en `apps/*`.
OUT: identidad (R10-26 lo hace EJEC-13 en `claude/mvp-ejec13-stepup-v2`; R10-31 también), aportes, grupos, notificaciones, `apps/*`.

**Diseño P-25b (supuestos registrados):**
- Pedir revisión = **re-registrar la misma cuenta real** (CU18Registrar ya la reconoce por hash): si está RECHAZADA, pasa a
  `EN_REVISION` (estado nuevo de `cuenta_bancaria_beneficiario.estado_verificacion`), con fila en `comun.bitacora_evento`
  (actor = titular) y evento `entregas.cuenta_destino_revision_pedida`. Así re-registrar no queda trabado. Sin endpoint
  nuevo (no toca `apps/*`).
- La revisión la decide un operador por el MISMO endpoint `POST /cuentas-bancarias/{cuentaId}/verificacion-operador` y el
  MISMO acto step-up `VERIFICAR_CUENTA_DESTINO` (recurso = la cuenta, sin monto): no se abre otro contrato con identidad.
- La nueva decisión es otra fila append-only con `revisa_a_id` = la decisión RECHAZADA que revisa (UQ: una revisión por
  decisión → dos revisiones concurrentes, una gana). Índice único parcial «una decisión inicial por cuenta»
  (`revisa_a_id IS NULL`) reemplaza a `uq_verificacion_cuenta_destino_cuenta_destino_id` (expandir: DROP + CREATE con
  nombre nuevo, patrón R10-18).
- El operador que tomó la decisión revisada no revisa: 403 `AP-CU18-15` (también en la base, R-DES-08).
- Si la revisión rechaza otra vez, el titular puede volver a pedir revisión; el siguiente revisor debe ser distinto del
  último que rechazó (a confirmar con Pablo si quiere tope de revisiones).

**CA (R10-27):** Dada una cuenta RECHAZADA por el operador A, cuando el titular la re-registra, entonces queda EN_REVISION
(misma fila, sin cuenta nueva); cuando el operador B (≠A, ≠titular) decide con step-up v2 VERIFICAR_CUENTA_DESTINO,
entonces hay DOS filas en `verificacion_cuenta_destino` (la de A intacta) y la cuenta queda VERIFICADA con enfriamiento;
A intentando revisar → 403 AP-CU18-15 sin efecto; dos revisiones concurrentes → una decisión; sin step-up → rechazo sin
efecto; revisar una cuenta VERIFICADA o RECHAZADA sin pedido → 409 AP-CU18-12.
**CA (R10-28):** Dado `exitoso=false` con un código que NO está en la lista de «no ejecutada» (incluido `null`), el intento
se graba `TIMEOUT` y una anulación de la RETENIDA con el proveedor en «no sé» queda ANULACION_PENDIENTE.
**CA (R10-29):** misma Idempotency-Key en dos pedidos concurrentes → los dos reciben la decisión (ninguno 409).
**CA (R10-30):** la misma clave reusada por otro operador o con otra decisión → 409 AP-CU18-16 sin efecto.
**CA (R10-26, lado consumidor):** una prueba fija el contrato que entregas consume: acto `VERIFICAR_CUENTA_DESTINO`,
audiencia `aportaya-entregas`, recurso = id de la cuenta, SIN monto ni moneda; con monto → rechazo.
**DoD:** pruebas con rol real `svc_entregas` (Testcontainers) rojas antes / verdes después; `generar_ddl.py` ×2 sin diff;
`aplicar.sql` sobre base existente rc=0; contrato 2.9.0; `ci_pasos.sh` «FALLOS: ninguno»; regresión entregas `--rerun-tasks`.
**Estado:** A MEDIAS — todo en entregas HECHO y TESTED (9/10); falta solo el espejo generado en `apps/backoffice` (H15.S4.M2), fuera del lote.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H15.S1.M1 | R10-28 prueba roja (`CU28DesenlaceDesconocidoTest`: null, SIN_RESPUESTA → TIMEOUT/ANULACION_PENDIENTE; CUENTA_CERRADA y CUENTA_INACTIVA → FALLIDO) | roja antes | `integrationTest --tests '*CU28DesenlaceDesconocidoTest*'` | HECHO (`evidencia/h15-r28-rojo.txt`: 5 tests, 3 failed, expected TIMEOUT but was FALLIDO) |
| H15.S1.M2 | R10-28 invertir: `NO_EJECUTADA` = DEFINITIVOS ∪ {CUENTA_INACTIVA}; el resto TIMEOUT | verde + `*CU28*` verdes | ídem + `--tests '*CU28*'` | HECHO (`evidencia/h15-r28-verde.txt`: `*CU28*`+`*CU133*` 96 tests, 0 fallas) |
| H15.S2.M1 | Esquema P-25b: `revisa_a_id` (FK self, UQ, NULL), `EN_REVISION`, índice parcial, R-DES-08 ampliado | `generar_ddl.py` ×2 sin diff + `aplicar.sql` rc=0 | `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/` | HECHO (`evidencia/h15-p25b-esquema.txt`: ×2 idéntico, aplicar ×2 rc=0 sobre base existente, humo 165/0, verificar_boveda en verde) |
| H15.S2.M2 | Re-registro de una RECHAZADA → EN_REVISION + bitácora + evento | prueba verde | `integrationTest --tests '*CU18RevisionPorSegundoOperadorTest*'` | HECHO (`reRegistrarPideRevision` roja en código viejo → verde; `evidencia/h15-p25b-r29-r30-{rojo,verde}.txt`) |
| H15.S2.M3 | Revisión por segundo operador en `CU18VerificarPorOperador` (AP-CU18-15) | 3 niveles verdes | ídem | HECHO (7/7 verdes; 5 de ellos rojos con el código viejo; `*CU18*` 40/40) |
| H15.S3.M1 | R10-29: releer la clave después del `FOR UPDATE` | prueba concurrente verde | `--tests '*CU18VerificacionIdempotenciaTest*'` | HECHO (`mismaClaveConcurrente` rojo → verde, carrera forzada con el lock retenido) |
| H15.S3.M2 | R10-30: replay atado a actor y decisión (AP-CU18-16) | prueba verde | ídem | HECHO (`claveDeOtroOperador`, `claveConOtraDecision` rojos → verdes) |
| H15.S4.M1 | R10-26 prueba de contrato consumidor del acto VERIFICAR_CUENTA_DESTINO (pacto `contratos/pactos/identidad-entregas-step-up-verificar-cuenta-destino.json`) | verde + rojo con el pacto mutado | `./gradlew :servicios:entregas:contractTest --rerun` | HECHO (4/4; kill-test: pacto mutado → 1 falla; `evidencia/h15-r26-contrato-consumidor.txt`) |
| H15.S4.M2 | OpenAPI 2.9.0 (EN_REVISION, AP-CU18-15/16, revisión) + artefactos generados | `ci_pasos.sh` «FALLOS: ninguno» | `bash .../evidencia/ci_pasos.sh` | HECHO (2026-12-07, conciliación): `bash evidencia/ci_pasos.sh` sobre el árbol commiteado de `dev` + esta rama: 15 pasos `exit=0`, «FALLOS: ninguno» ([salida](../2026-12-07-conciliacion-planes/evidencia/h15s4m2-ci-pasos.txt)); el paso «Catálogo de operaciones sin divergencia» (el que fallaba por el espejo `operaciones.json`) pasa |
| H15.S5.M1 | Regresión entregas `--rerun-tasks` + reporte + push | 0 fallas | `./gradlew :servicios:entregas:check webTest integrationTest contractTest testBarrido --rerun-tasks` | HECHO (62/102/185/4/2, 0 fallas, 0 omitidas; `evidencia/h15-regresion.txt`) |

## H16 — REV-10 7.ª pasada (FAIL @d555a895): R10-33 · agotar intentos con desenlace desconocido no libera · 2026-12-02 (NUBE, EJEC-10 relevo e)
Fuente: `origin/claude/mvp-rev10-entregas:docs/trabajo/2026-12-02-rev10-entregas/INFORME.md` (0 altas, 1 media R10-33, bajas R10-34/35 de otros carriles).
Alcance IN: `servicios/entregas` (CU28EmitirDesembolso, RetencionEnVuelo, RetencionDeOrdenRepositorio, CU28AnularOrden), su
OpenAPI si cambia la superficie, y la regla de base de entregas por la fuente única (`docs/Restricciones.md` → `generar_ddl.py`).
OUT: `apps/*` (R10-34 espejo de backoffice y R10-35 pantallas: otros carriles, parche ya entregado en H15), identidad, núcleo.

**Diseño (reusa R10-18/R10-23, no inventa estado):** al quedarse sin siguiente intento (tope o definitivo), si ALGÚN intento
de la orden quedó `PENDIENTE`/`TIMEOUT` (`RetencionDeOrdenRepositorio.llegoAlProveedor`, el mismo predicado de R10-23), la
orden NO pasa a `RECHAZADA` ni emite `entregas.desembolso_rechazado`: queda `RETENIDA` (sigue viva: `uq_orden_desembolso_viva_por_entrega`
impide la segunda orden) con incidencia `DESEMBOLSO_RECHAZADO` ALTA «desenlace desconocido: conciliar». Para liberar, el
camino existente: anular con cuatro ojos + step-up → como llegó al proveedor, `ANULACION_PENDIENTE` → solo con la
cancelación confirmada por el proveedor pasa a `CANCELADA` (R-DES-07). `RECHAZADA` solo si TODOS los intentos son `FALLIDO`
(«no ejecutada» documentada, `ReintentoDeDesembolso.NO_EJECUTADA`). En la base: R-DES-07 amplía el trigger: una orden con un
intento PENDIENTE/TIMEOUT no pasa a `RECHAZADA`.

**CA:** Dada una orden emitida, cuando el proveedor contesta 4 veces desenlace desconocido (null / SIN_RESPUESTA), entonces la
orden queda RETENIDA, no hay evento `desembolso_rechazado`, la entrega no admite una segunda orden y hay una incidencia abierta;
anularla con el proveedor sin saber → ANULACION_PENDIENTE. Mezcla TIMEOUT + CUENTA_CERRADA → RETENIDA. Todos «no ejecutada»
(CUENTA_CERRADA; CUENTA_INACTIVA ×4) → RECHAZADA con su evento. UPDATE directo a RECHAZADA con un intento TIMEOUT como
`svc_entregas` → excepción R-DES-07.
**DoD:** prueba roja antes / verde después (Testcontainers, rol real); `generar_ddl.py` ×2 idéntico + `aplicar.sql` rc=0;
regresión entregas `--rerun-tasks`; regresión núcleo; `ci_pasos.sh`.
**Estado:** A MEDIAS — R10-33 corregido y TESTED en entregas (5/5 microtareas HECHO); el gate `ci_pasos` sigue 14/15 solo por
R10-34 (espejo `apps/backoffice`, fuera del lote, ya registrado en H15.S4.M2).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H16.S1.M1 | Prueba `CU28DesconocidoAgotadoTest` (3 niveles) roja con el código de d555a895 | roja | `integrationTest --tests '*CU28DesconocidoAgotadoTest*'` | HECHO (`evidencia/h16-r33-rojo.txt`: 5 tests, 3 failed — 4 desconocidos y mezcla → RECHAZADA; la base no frena; los 2 controles RECHAZADA pasan) |
| H16.S1.M2 | `CU28EmitirDesembolso`: sin siguiente intento + llegó al proveedor → RETENIDA + incidencia; resolver la incidencia al anular | verde + `*CU28*` verdes | ídem + `--tests '*CU28*'` | HECHO (`evidencia/h16-r33-verde-app.txt`: `*CU28*` 79 tests, solo falla `laBaseNoDejaRechazarConTimeout`, que es H16.S2.M1; los 4 de aplicación verdes) |
| H16.S2.M1 | R-DES-07 en la base: no RECHAZADA con intento PENDIENTE/TIMEOUT (fuente `docs/Restricciones.md`) | `generar_ddl` ×2 idéntico, aplicar rc=0, prueba de base verde | `python3 scripts/generar_ddl.py` ×2 + test | HECHO (`evidencia/h16-r33-esquema.txt`: ×2 idéntico, aplicar ×2 rc=0 sobre base existente, humo 165 OK, verificar_boveda en verde; `evidencia/h16-r33-verde.txt`: `*CU28*` 79/79) |
| H16.S2.M2 | OpenAPI 2.9.1: changelog (13) R10-33 (sin cambio de forma; RETENIDA ya existe desde 2.6.0) | lint/contrato y `ci_pasos` sin divergencia nueva | `bash .../evidencia/ci_pasos.sh` | HECHO (`evidencia/h16-ci-pasos.txt`: 14/15; el único rojo es el espejo `apps/backoffice` = R10-34, diff idéntico al parche de H15; `verificar_criterios` en verde con 4 escenarios nuevos de CU-28) |
| H16.S3.M1 | Regresión entregas `--rerun-tasks` + núcleo + `ci_pasos.sh` + reporte + push | 0 fallas | `./gradlew :servicios:entregas:check webTest integrationTest contractTest testBarrido --rerun-tasks` | HECHO (`evidencia/h16-regresion.txt`: entregas 62/102/190/4/2 y núcleo 112/119/528/4, 0 fallas, 0 omitidas; 1.ª corrida roja por el barrido de 300 líneas, corregida con reflow de comentarios) |

## H17 — Merge de `origin/claude/nice-mayer-29szbv` dentro de la rama (10 conflictos de SYNC) · 2026-12-03 (NUBE, EJEC-10 relevo f)

Resultado observable: `git merge origin/claude/mvp-ejec10-entregas-stepup` dentro de `nice-mayer` queda LIMPIO (0 conflictos),
con fuentes unidas, generados regenerados con el generador oficial (nunca a mano), y la lógica de entregas sin cambios.
Kill-test: `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` informa conflictos → no está hecho.
Alcance IN: los 10 archivos en conflicto, el renumerado de la colisión de IDs (abajo), los generados que dependan de ellos.
OUT: lógica de entregas (en revisión por REV-10), `dev`/`test`/`main`/`nice-mayer`, PR.
Hallazgo (bloqueante del merge «limpio» semántico): **colisión de ID `R-DES-07`** — en esta rama R-DES-07 = «orden en vuelo
con cuenta degradada queda RETENIDA» (código, OpenAPI, catálogos, tests, mensajes `RAISE`); en `nice-mayer` R-DES-07 =
«una deducción por entrega y clave» (EJEC1). Decisión: el de `nice-mayer` pasa a **R-DES-09** (menos referencias vivas: fila,
comentario SQL, CU-22, comentario de `generar_ddl.py`, `@DisplayName` de `CU22PozoYMercadoRechazosTest`; la evidencia
histórica de EJEC1 no se reescribe). No cambia ningún predicado ni índice. Ambigüedad registrada: confirmar con la orquestadora/EJEC1.
Hallazgo 2: **colisión de versión OpenAPI de núcleo** — ambos lados publican un `1.6.0` distinto (EJEC-7 moneda; EJEC10 B-20)
y esta rama además `1.7.0`. Decisión: se conservan las tres entradas tal cual y se agrega `1.8.0` (integración) que lo declara.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H17.S1.M1 | Docs/planes: unir ambos lados (filas R-DES-07/08 de la rama + R-DES-09 deducción; conteos recalculados) | sin marcadores; conteos = los que exige el verificador | `python3 scripts/verificar_boveda.py` rc=0 | HECHO (`evidencia/h17-ci-pasos.txt` paso 6: verificar_boveda «204 restricciones · 366 tablas», resultado OK) |
| H17.S1.M2 | `generar_ddl.py`: unir las dos listas de columnas agregadas | sin marcadores, `py_compile` ok | `python3 scripts/generar_ddl.py` ×2 idéntico | HECHO (`evidencia/h17-ci-pasos.txt` paso 5 exit=0; 2.ª corrida de generar_ddl sin diff) |
| H17.S1.M3 | OpenAPI núcleo: ambas entradas + 1.8.0 | sin marcadores, pruebas de contrato verdes | `./gradlew :servicios:nucleo-financiero:contractTest` | HECHO (`evidencia/h17-regresion.txt`: `:servicios:nucleo-financiero:contractTest` 12/0 y webTest 120/0 con OpenAPI 1.8.0) |
| H17.S1.M4 | Renumerar deducción R-DES-07→R-DES-09 (fuentes vivas + DisplayName) | `git grep` sin R-DES-07 de deducción fuera de evidencia histórica | `git grep -n "R-DES-07"` revisado | HECHO (`git grep R-DES-07` sin la deducción fuera de `docs/trabajo`; R-DES-09 en fila, SQL, CU-22, generador y test) |
| H17.S2.M1 | Regenerar: `generar_ddl.py` (sql/), `inyectar_metadata.py` (metadata_enriquecida.json), `catalogo_de_datos.py --escribir`, postman/catálogo de operaciones | generados = salida del generador | `ci_pasos.sh` pasos 5, 6i, contratos sin diff | HECHO (`evidencia/h17-ci-pasos.txt` pasos 5, 6i y contratos exit=0; columnas_agregadas contiene todas las líneas de ambos lados) |
| H17.S2.M2 | `prueba_humo.sql` R-AUD-01: 59 → 61 (nice-mayer selló `componente_score` y `snapshot_reputacion` sin subir la cifra; en nice-mayer sola da «57 de 55») | humo sin FALLA | `psql -f 50_verificacion/prueba_humo.sql` | HECHO (`evidencia/h17-esquema.txt`: base nueva, humo OK=165 FALLA=0; nice-mayer sola: «57 de 55») |
| H17.S3.M1 | Commit del merge + `ci_pasos.sh` 15/15 | FALLOS: ninguno | `bash .../evidencia/ci_pasos.sh` | HECHO (`evidencia/h17-ci-pasos.txt`: 15/15, «FALLOS: ninguno») |
| H17.S3.M2 | Regresión entregas + núcleo; esquema ×2 sin deriva | 0 fallas | gradle `check integrationTest contractTest ...` | HECHO (2026-12-07, conciliación, sobre `dev` 286644936): entregas test 69 / webTest 111 / integrationTest 228 / contractTest 4 / testBarrido 2, 0 fallos ([entregas](../2026-12-07-conciliacion-planes/evidencia/h17s3m2-entregas.txt), [conteos](../2026-12-07-conciliacion-planes/evidencia/h17s3m2-conteos-entregas.txt)); núcleo test 145 / webTest 154 / integrationTest 642 / contractTest 12 / testBarrido 4, 0 fallos, `--rerun-tasks` ([núcleo](../2026-12-07-conciliacion-planes/evidencia/h17s3m2-nucleo.txt), [conteos](../2026-12-07-conciliacion-planes/evidencia/h17s3m2-conteos-nucleo.txt)) — el `testBarrido` rojo de CU-14 quedó resuelto por la partición de INTEG-7; esquema: `aplicar.sql` ×2 exit 0 / 0 ERROR sobre base nueva, 499 tablas, humo OK=166 FALLA=0 ([esquema ×2](../2026-12-07-conciliacion-planes/evidencia/h17s3m2-esquema-x2.txt)). No cubierto: verificación de deriva contra las entidades del ORM (97.2) no se corrió en esta conciliación |
| H17.S3.M3 | Merge de prueba en nice-mayer limpio + REPORTE + push sin force | 0 conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | HECHO (`git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` rc=0 contra d89dcaed y contra el tip nuevo 98f0edc1; push sin force) |

## H18 — REV-10 8.ª pasada (FAIL @fcdf80a8): R10-37 · el desenlace desconocido que se resuelve como PAGADO · 2026-12-03 (NUBE, EJEC-10 relevo g)
Fuente: `origin/claude/mvp-rev10-entregas:docs/trabajo/2026-12-02-rev10-entregas/INFORME.md` (0 altas, 1 media R10-37, bajas R10-38/34/35/10).
Resultado observable: una orden RETENIDA por desenlace desconocido (R10-33) cuyo proveedor después confirma el pago sobre una
cuenta APTA pasa a `ACREDITADA`, la entrega a `ENTREGADA`, sale `entregas.desembolso_acreditado` UNA sola vez (con la propuesta
de asiento para el mayor de núcleo) y la incidencia de desenlace queda RESUELTA, sin abrir la incidencia «recupero».
Kill-test: caso E del informe (4 TIMEOUT → RETENIDA → `exitoso=true`) deja la orden RETENIDA o sin evento → no está hecho.
Alcance IN: `servicios/entregas` (CU28EmitirDesembolso, RetencionEnVuelo, RetencionDeOrdenRepositorio, DesembolsoRepositorio,
una clase nueva `AcreditacionDePago` que EXTRAE el camino de éxito existente —no un camino paralelo—, pruebas) y su OpenAPI.
OUT: núcleo (consume el evento tal como hoy), `apps/*`, R10-38 (trigger de `intento_desembolso`: Baja, se registra), R10-34/35.

**Diseño (reusa, no inventa estado ni columna):** el trigger ya admite `RETENIDA → ACREDITADA` si la cuenta está apta (rama
`ACREDITADA` de `fn_des_validar_cuenta_destino`), así que no hay cambio de esquema. La «retenida por desenlace» se distingue por
su incidencia `DESEMBOLSO_RECHAZADO` con `evidencias @> [{ordenId}]` (la abre solo `agotadaSinDesenlace`). La transición la hace
el MISMO código del éxito en vuelo (cerrar intento → `acreditar` → entrega `ENTREGADA` → outbox `desembolso_acreditado` con
`AsientoDeEntrega`), extraído a `AcreditacionDePago` y llamado desde los dos lugares; para la retenida, el `acreditar` admite
`RETENIDA` como origen y además se resuelve su incidencia de desenlace. Idempotencia: la segunda confirmación encuentra
`ACREDITADA` y no hace nada (`esNuevo=false`); `referencia_proveedor` es `UNIQUE` en la base. Monto: `EntradaRespuesta` suma
`montoAcreditado` opcional (contrato 2.10.0, compatible); si viene y difiere del monto de la orden, NO se acredita: la orden
queda/pasa a RETENIDA con el pago anotado e incidencia CRITICA «monto distinto: conciliar». Referencia distinta sobre una orden
ya ACREDITADA: no se mueve nada, incidencia CRITICA «posible doble pago» (una sola por referencia).
Ambigüedad registrada: P-14 sigue abierta (no existe el contrato real del proveedor); la confirmación se ejercita con el doble
declarado de siempre (regla 65), en tres niveles.

**CA:** (E) 4 TIMEOUT → RETENIDA → pago `PAGO-1` sobre cuenta apta → ACREDITADA, entrega ENTREGADA, 1 `desembolso_acreditado`
con asiento que cuadra, incidencia de desenlace RESUELTA, 0 incidencias `CUENTA_DESTINO_NO_VERIFICADA`. (límite) la misma
confirmación dos veces → 1 evento; pago sobre retenida cuya cuenta dejó de estar apta → sigue RETENIDA (CRITICA, como hoy).
(inválido) monto distinto → no acredita, RETENIDA + CRITICA; otra referencia sobre ACREDITADA → 1 evento, CRITICA. R10-23
(anulación con cancelación confirmada) sin cambios.
**DoD:** prueba roja antes / verde después (Testcontainers, rol real `svc_entregas`); `*CU28*` verdes; regresión entregas y núcleo
`--rerun-tasks`; `ci_pasos.sh` 15/15; esquema ×2 sin deriva.
**Estado:** A MEDIAS — 5/5 microtareas HECHO, peldaño TESTED en entregas; el hito no pasa a HECHO porque el gate de regresión de núcleo
sigue con el `testBarrido` rojo preexistente (CU-14, EXTERNAL, H17.S3.M2) y porque la confirmación del proveedor es un DOBLE (P-14):
falta repetir contra el aviso firmado real y la 9.ª pasada de REV-10.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H18.S1.M1 | Prueba `CU28PagoTardioRetenidaTest` (caso E, repetida, cuenta no apta, monto distinto, otra referencia) roja con `1e3fa68c` | roja en E | `integrationTest --tests '*CU28PagoTardioRetenidaTest*'` | HECHO (`evidencia/h18-r37-rojo.txt`: 5 tests, 3 failed — caso E queda RETENIDA en vez de ACREDITADA; los 2 controles de «sigue retenida» pasan) |
| H18.S1.M2 | Extraer el éxito a `AcreditacionDePago` y llamarlo para la RETENIDA por desenlace con cuenta apta | verde + `*CU28*` verdes | ídem + `--tests '*CU28*'` | HECHO (`evidencia/h18-r37-verde.txt`: `*CU28*` 87 tests, 0 fallas; caso E, repetida, cuenta no apta y retenida por cuenta verdes) |
| H18.S1.M3 | Monto distinto y referencia distinta → incidencia CRITICA sin mover plata | casos inválidos verdes | ídem | HECHO (`evidencia/h18-r37-verde.txt`: `CU28PagoTardioRetenidaTest` 8/8 — monto distinto en retenida y en vuelo → RETENIDA + `MONTO_NO_COINCIDE` una vez; otra referencia → `ENTREGA_DUPLICADA` una vez, 1 solo evento) |
| H18.S2.M1 | OpenAPI 2.10.0: `montoAcreditado` opcional + changelog (14) R10-37 | contrato y `ci_pasos` sin divergencia | `bash evidencia/ci_pasos.sh` 15/15 | HECHO (`evidencia/h18-ci-pasos.txt`: 15/15, «FALLOS: ninguno»; postman y catálogo de operaciones regenerados con su generador; 5 criterios nuevos de CU-28 en la bóveda — la 1.ª corrida dio 6d rojo por eso) |
| H18.S3.M1 | Regresión entregas + núcleo `--rerun-tasks`, esquema ×2, REPORTE, push sin force | 0 fallas nuevas | gradle + ci_pasos | HECHO (`evidencia/h18-regresion.txt`: entregas 62/102/199/4/2, 0 fallas; núcleo 112/120/544/12 verde y `testBarrido` 1 falla PREEXISTENTE de CU-14 (H17, EXTERNAL; H18 no toca núcleo, diff 0); `evidencia/h18-esquema.txt`: generar_ddl ×2 sin diff, aplicar ×2 en base nueva y existente rc=0, humo sin FALLA) |

## H19 — REV-10 9.ª pasada (FAIL @3231ac99): R10-40 · pago confirmado durante `ANULACION_PENDIENTE` + barrido de estados + R10-41/42/43 · 2026-12-03 (NUBE, EJEC-10 relevo h)
Fuente: `origin/claude/mvp-rev10-entregas:docs/trabajo/2026-12-02-rev10-entregas/INFORME.md` (9.ª pasada: 0 altas, 1 media R10-40,
bajas R10-41/42/43 nuevas; R10-38/35/10 de antes) y su ataque `evidencia/r9-ataques.java.txt` (caso J).
Resultado observable: una orden en `ANULACION_PENDIENTE` (RETENIDA por desenlace, anulación pedida, proveedor «no sabe») cuyo pago
el proveedor confirma sobre una cuenta APTA pasa a `ACREDITADA` por `AcreditacionDePago` (mismo camino que R10-37: un evento
`desembolso_acreditado` con asiento que cuadra, idempotente), la anulación pendiente queda sin efecto (datos de anulación limpios,
incidencia de desenlace RESUELTA) y una confirmación de cancelación que llega DESPUÉS no la mueve: 409 AP-CU28-16 + incidencia CRITICA
«el proveedor se contradice».
Kill-test: el caso J de REV-10 deja la orden `RETENIDA` (o `ANULACION_PENDIENTE`) sin `desembolso_acreditado` → no está hecho.
Alcance IN: `servicios/entregas` (RetencionEnVuelo, CU28AnularOrden, CU28EmitirDesembolso, AcreditacionDePago, DesembolsoRepositorio,
RetencionDeOrdenRepositorio, CondicionesDeEmision, ConflictosDeEntregas, pruebas) y su OpenAPI + changelog; merge de nice-mayer.
OUT: núcleo, `apps/*` (salvo generados que regenere `ci_pasos`), esquema (no hace falta: el trigger ya admite
`ANULACION_PENDIENTE → ACREDITADA` con cuenta apta y el CHECK de anulación se cumple limpiando los datos al acreditar), R10-38
(trigger de `intento_desembolso`, Baja, preexistente: se registra), R10-35/R10-10 (otros carriles).

**Barrido de la máquina de estados de `orden_desembolso`** (CHECK: CREADA, ENVIADA_A_PROVEEDOR, EN_PROCESO, ACREDITADA, RECHAZADA,
DEVUELTA_POR_BANCO, CANCELADA, RETENIDA, ANULACION_PENDIENTE) frente a «pago confirmado por el proveedor»:
| Estado | Hoy (3231ac99) | Patrón R10-37/40 (pago real sin salida) | Decisión |
|---|---|---|---|
| vivas (CREADA/ENVIADA/EN_PROCESO) | acredita, o RETENIDA si cuenta no apta / monto distinto | no | sin cambio |
| RETENIDA por desenlace, cuenta apta | acredita (R10-37) | cerrado | sin cambio; además resuelve la incidencia «recupero» de ESA orden (R10-42 I) |
| **ANULACION_PENDIENTE**, cuenta apta | anota pago, sigue pendiente, luego vuelve a RETENIDA trabada | **sí (R10-40)** | acreditar por `AcreditacionDePago` desde `ANULACION_PENDIENTE` |
| ANULACION_PENDIENTE, cuenta no apta / monto distinto | anota pago, sigue pendiente | parcial: la anulación queda colgada | vuelve a RETENIDA en el mismo paso (como R10-18/R10-37), sin datos de anulación |
| **RECHAZADA** | `nuevo=false`, **nada anotado** (pago real perdido en silencio) | **sí** (mismo patrón, sin rastro) | anota la referencia + incidencia CRITICA `ENTREGA_DUPLICADA` (posible doble pago) una vez; no acredita (la entrega ya se liberó) |
| CANCELADA | anota + CRITICA, la orden siguiente se emite (R10-43) | sí (doble pago con evidencia) | la emisión se frena con 409 AP-CU28-22 mientras haya un pago informado sin conciliar en la entrega |
| ACREDITADA | otra ref → `ENTREGA_DUPLICADA` | no | sin cambio |
| DEVUELTA_POR_BANCO | ningún código la escribe (solo se consulta) | n/a | registrado, sin cambio |
| RETENIDA por cuenta no apta o monto distinto, con pago | anota + CRITICA, sin camino de operador a ACREDITADA | decisión de negocio | **DECISION_REQUIRED** (qué hace una persona con plata pagada a una cuenta que dejó de ser apta / por otro monto): se registra, a Pablo/negocio |

**CA (H19.S1):** (correcto) caso J: `ANULACION_PENDIENTE` + `PAGO-J` sobre cuenta apta → `ACREDITADA`, `nuevo=true`, entrega
`ENTREGADA`, 1 `desembolso_acreditado`, `MayorDeDoble` 1 asiento suma 0, incidencia de desenlace RESUELTA, ninguna `CUENTA_DESTINO_NO_VERIFICADA`
ABIERTA, `anulada_por` NULL. (límite) la misma confirmación repetida → `nuevo=false`, 1 evento; la confirmación de la cancelación llega
después → 409 AP-CU28-16, orden ACREDITADA, incidencia CRITICA de contradicción; anular otra vez → AP-CU28-15. (inválido) monto distinto
durante `ANULACION_PENDIENTE` → RETENIDA + `MONTO_NO_COINCIDE`, 0 acreditaciones; otra referencia después → `ENTREGA_DUPLICADA`; cuenta no
apta durante `ANULACION_PENDIENTE` → RETENIDA con el pago anotado, 0 acreditaciones. RECHAZADA + pago → referencia anotada + 1 CRITICA.
**DoD:** prueba roja antes / verde después (Testcontainers, rol real); `*CU28*` verdes; regresión entregas y núcleo `--rerun-tasks`;
`ci_pasos.sh` 15/15; esquema ×2; `git merge-tree` limpio contra nice-mayer.
**Desvío D-H19-2:** `git pull --rebase` con el merge local intentó linealizar los commits de nice-mayer (conflicto en un commit
de EJEC8): se abortó al instante (`git rebase --abort`, HEAD intacto). Desde ahí, antes de cada push: `git fetch` + comprobar que el
remoto es ancestro (fast-forward), que es lo que el `pull` habría hecho sin reescribir nada. Ningún force.
**Desvío D-H19-3:** para no pasar el barrido de 300 líneas se extrajeron `PagoSobreOrdenCerrada`, `ContradiccionDelProveedor` y la base
de pruebas `EscenarioDePagoTardio`; la prueba quedó en dos clases (`CU28PagoDuranteAnulacionTest` 8, `CU28PagoSobreOrdenCerradaTest` 5).
**Desvío D-H19-1:** `CU28AnulacionProveedorTest.pagoTardioNuncaDosPagos` (l.159) afirmaba el estado intermedio `ANULACION_PENDIENTE`
tras un pago informado sobre cuenta no apta: es justo la anulación colgada que R10-40 corrige. Clasificado `TEST_BUG` por cambio de
requisito declarado en esta tabla; la aserción pasa a `RETENIDA` (igual de estricta) y el resto del test queda intacto.
**Estado:** A MEDIAS — 9/9 microtareas HECHO, peldaño TESTED en entregas, regresión y gates en verde; el hito no pasa a HECHO porque
la confirmación del proveedor sigue siendo un DOBLE declarado (P-14) y falta la 10.ª pasada de REV-10 (revisión independiente).
Queda además una DECISION_REQUIRED (RETENIDA por cuenta no apta o por monto con pago informado: sin camino de cierre).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H19.S1.M1 | Prueba `CU28PagoDuranteAnulacionTest` (caso J y sus límites/inválidos, RECHAZADA + pago) roja con `3231ac99` | roja en J | `integrationTest --tests '*CU28PagoDuranteAnulacionTest*'` | HECHO (`evidencia/h19-r40-rojo.txt`: 11 tests, 10 failed — caso J queda ANULACION_PENDIENTE/RETENIDA sin acreditar, RECHAZADA pierde el pago, CANCELADA deja emitir; el control R10-23 pasa) |
| H19.S1.M2 | Acreditar desde `ANULACION_PENDIENTE` por `AcreditacionDePago` (limpia datos de anulación; el booleano del `UPDATE` ya no se ignora) | J verde | ídem + `*CU28*` | HECHO (`evidencia/h19-r40-verde.txt`: `*CU28*` 98/0; `CU28PagoDuranteAnulacionTest` 13/13 — caso J ACREDITADA, 1 evento, asiento 6000.00/6000.00, anulada_* NULL, desenlace RESUELTA) |
| H19.S1.M3 | Anulación que se resuelve después del pago: 409 AP-CU28-16 + CRITICA si el proveedor confirma la cancelación; cuenta no apta / monto distinto en `ANULACION_PENDIENTE` → RETENIDA | límites e inválidos verdes | ídem | HECHO (`evidencia/h19-r40-verde.txt`: `*CU28*` 98/0; `CU28PagoDuranteAnulacionTest` 13/13 — cancelación confirmada después → AP-CU28-16 + BENEFICIARIO_NO_RECIBIO/CRITICA, re-anular → AP-CU28-15; monto distinto y cuenta no apta → RETENIDA; concurrencia → 1 acreditación. TEST_BUG clasificado en `CU28AnulacionProveedorTest` l.159, ver desvío D-H19-1) |
| H19.S1.M4 | RECHAZADA + pago: referencia anotada + `ENTREGA_DUPLICADA` CRITICA una vez | verde | ídem | HECHO (`evidencia/h19-r40-verde.txt`: `*CU28*` 98/0; `CU28PagoDuranteAnulacionTest` 13/13 — RECHAZADA + pago → ref anotada, ENTREGA_DUPLICADA una vez) |
| H19.S2.M1 | R10-42: la conciliación resuelve la incidencia «recupero» de ESA orden; sin «recupero» en el texto cuando la cuenta está apta | casos I y G2 verdes | `*CU28PagoTardioRetenidaTest*` + nuevo | HECHO (`evidencia/h19-r40-verde.txt`: `*CU28*` 98/0; `CU28PagoDuranteAnulacionTest` 13/13 — caso I: recupero RESUELTA al acreditar; G2 sin «recupero» con cuenta apta) |
| H19.S2.M2 | R10-43: emitir se frena (409 AP-CU28-22) con un pago informado sin conciliar en la entrega | J2 verde | ídem + `*CU28*` | HECHO (`evidencia/h19-r40-verde.txt`: `*CU28*` 98/0; `CU28PagoDuranteAnulacionTest` 13/13 — J2 y RECHAZADA → AP-CU28-22; CANCELADA sin pago sigue emitiendo) |
| H19.S2.M3 | OpenAPI 2.11.0 + changelog (15) + criterios CU-28 + generados | `ci_pasos.sh` 15/15 | `bash evidencia/ci_pasos.sh` | HECHO (`evidencia/h19-ci-pasos.txt`: 15/15 «FALLOS: ninguno» sobre el árbol commiteado; 13 criterios nuevos en CU-28; Postman regenerado) |
| H19.S3.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` (R10-41; en `docs/trabajo/2026-12-01-mvp-ciclo-central/*` gana nice-mayer; generados regenerados) | merge commit, generadores sin diff | `git merge-tree` limpio + generadores | HECHO (`evidencia/h19-merge.txt`: merge `4f952718`, 2 conflictos resueltos (humo 61 = 57 + 4, verificada 165/0 en base limpia y existente; metadata regenerada 3997), ciclo-central = nice-mayer, `merge-tree` rc=0, generadores sin diff) |
| H19.S3.M2 | Regresión entregas + núcleo `--rerun-tasks`, `ci_pasos` 15/15, esquema ×2, `merge-tree` contra nice-mayer, REPORTE, push | 0 fallas nuevas | gradle + ci_pasos + merge-tree | HECHO (`evidencia/h19-regresion.txt`: entregas 62/102/212/4/2 y núcleo 112/120/544/12/4, 0 fallas, 0 omitidas (1.ª corrida de entregas: `testBarrido` rojo por tamaño, partido en `f6e3bb2f`); `ci_pasos` 15/15; `merge-tree` rc=0 contra `f1c206a5`; `evidencia/h19-esquema.txt`: generar_ddl ×2 sin diff, aplicar ×2 base nueva + existente rc=0, humo 165/0 y «61 tablas selladas») |

## H20 — Integración 25 en ROJO: `uuidDe` del simulado con signo + re-merge de nice-mayer `53d7c5f6b` · 2026-12-03 (NUBE, EJEC-10f)
**CA:** Dado el árbol de la rama con nice-mayer `53d7c5f6b` unido, cuando se corre `yarn test:front` completo, entonces el simulado
pasa 433/433: `entregas/consultarEntrega` trae `fondeadaPor` con formato uuid y `uuidDe` devuelve un UUID v4 válido para toda semilla,
incluida la que hace negativo `h1 ^ h2` (con signo en JS) y los límites 0 y 2^32-1 del hash.
**DoD:** test rojo con el código viejo y verde con el fix; `yarn test:front`, `yarn lint`, `yarn typecheck` exit 0; `ci_pasos.sh` 15/15;
regresión entregas + núcleo + auditoría `--rerun-tasks`; `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` limpio.
**Alcance:** IN `packages/simulado/src/muestra.ts`, su prueba nueva, ejemplos regenerados del simulado, docs de este trabajo.
OUT: el resto del simulado y EJEC-18 (`claude/mvp-ejec18-pasarela-simulada` agrega 4 ejemplos `aportes/*Simulado*.json`, no toca `muestra.ts`).
**Estado:** HECHO — 4/4 microtareas HECHO con salida pegada; gates de la integración 25 re-ejecutados en verde sobre el árbol unido.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H20.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` (`53d7c5f6b`); 6 conflictos como la integradora (humo 62, metadata regenerada, cifras 205/366/116/57) | merge commit sin marcadores | `python3 scripts/verificar_boveda.py` → TODO OK | HECHO (merge `b19d7d8d0`; `verificar_boveda.py`: rc=0, 116 CU · 366 tablas · 205 restricciones · 57 ADR (salida literal en `evidencia/h20-merge.txt`)) |
| H20.S1.M2 | Test `uuid-de.spec.ts` en tres niveles (semilla normal; semilla con XOR negativo; hash 0 y 2^32-1) ROJO con el código viejo | rojo en XOR negativo | `yarn workspace @aportaya/simulado vitest run pruebas/uuid-de.spec.ts` | HECHO (`evidencia/h20-uuid-rojo.txt`: 5 failed / 4 passed — p. ej. `7c9b9f12-8368-4ba8-80-c-0b4600040aba`, XOR 0x80000000 → `8800`) |
| H20.S1.M3 | Fix `uuidDe`: `>>> 0` sin signo y relleno a 8; regenerar ejemplos afectados | spec verde | ídem + `ejemplos` | HECHO (`evidencia/h20-uuid-verde.txt`: 9/9; simulado 437/437; `fondeadaPor` = `93473614-6c08-4774-8f4f-9160ff4fdd88`) |
| H20.S1.M4 | Gates: `yarn test:front` completo, `yarn lint`, `yarn typecheck`, `ci_pasos.sh` 15/15, regresión entregas+núcleo+auditoría `--rerun-tasks`, `merge-tree` limpio | todo exit 0 | comandos | HECHO (`evidencia/h20-test-front.txt` 14/14 tareas, simulado 442, movil 959; `h20-lint-typecheck.txt` 10/10 y 14/14; `h20-ci-pasos.txt` 15/15 «FALLOS: ninguno»; `h20-regresion.txt` 1405/0/0; `h20-esquema.txt` ×2 rc=0, humo 165/0 «62 selladas»; `h20-merge-tree.txt` rc=0) |
