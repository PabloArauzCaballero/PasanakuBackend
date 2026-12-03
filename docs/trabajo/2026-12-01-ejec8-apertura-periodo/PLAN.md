# Plan — EJEC8 · B-15: ningún periodo pasa a ABIERTO después de iniciar el grupo

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec8-apertura-periodo` (desde `dev` `da44e755`)
- Predecesor: EJEC5 (`claude/mvp-ejec5-punta-a-punta`, `028bf0e2`), hallazgo B1 de su REPORTE.
- Resultado observable: después de `POST /grupos/{id}/inicio`, el periodo 1 del grupo queda `ABIERTO` sin intervención
  manual, y `POST /aportes/periodos/{periodo1}/obligaciones` deja de responder 422 `AP-CU21-04`; los periodos 2..N se
  abren solos cuando llega su `fecha_inicio`.
- Kill-test: con el stack real, iniciar un grupo y consultar `SELECT estado FROM grupos.periodo WHERE numero = 1`:
  si dice `PROGRAMADO`, no está hecho.

## Alcance
- IN: `servicios/grupos` (mecanismo de apertura: caso de uso + repositorio + trabajo programado + llamada desde
  `CU69IniciarGrupo`), sus tests, este directorio. Los dos archivos de reproducción de EJEC5
  (`despliegue/ensayos/ciclo_central_stack.sh`, `scripts/ciclo_central_recorrido.py`) traídos tal cual.
- OUT: `servicios/aportes/**` (otras sesiones abiertas en CU-19; el consumidor `grupo_iniciado` no necesita cambio),
  `servicios/cumplimiento/**`, `apps/**`, `sql/**` (no hace falta: `svc_grupos` ya tiene UPDATE sobre `grupos.periodo`,
  sin RLS ni trigger de estado), la transición del grupo a `EN_CURSO`, B2/B3/B4 de EJEC5, el evento
  `grupos.periodo_abierto` + consumidor en `aportes` (F2.L1.M04 del plan de correcciones).
- Ambigüedades registradas (a confirmar con Pablo):
  - A1. **Cuándo abre el periodo 1.** Supuesto: al iniciar el grupo, aunque su `fecha_inicio` sea futura. Se deriva de
    R-GRP-20 («la cuota 1 nace al iniciar», `CU69IniciarGrupo.java:130-137`) + CU-21 flujo 1 («Al abrir el período se
    generan las obligaciones», `docs/CasosDeUso/CU-21 …md:31`): si la cuota nace al iniciar, el periodo se abre al iniciar.
  - A2. **Cuándo abren los periodos 2..N.** Supuesto: el día de su `fecha_inicio` (zona `America/La_Paz`), por un trabajo
    diario de `grupos`, solo si el grupo está `CONFORMADO` o `EN_CURSO`, y en orden (no se abre el n si el n-1 sigue
    `PROGRAMADO`). Fuente: el modelo `Periodo.abrir()` en `docs/entidades/02_grupos_turnos.puml:363` (la transición es de
    `grupos`) y el supuesto ya registrado en `CalendarioDelGrupoRepositorio.java:12-16`.
  - A3. Quién genera las obligaciones de los periodos 2..N al abrirse: hoy sigue siendo el endpoint de operaciones
    `POST /aportes/periodos/{id}/obligaciones` (decisión O2-O2). El disparo automático es F2.L1.M04, fuera de alcance.

## Descubrimiento (hechos con ruta)
- `grupos.periodo.estado` admite `PROGRAMADO, ABIERTO, EN_GRACIA, CERRADO, LIQUIDADO, CANCELADO`
  (`sql/10_tablas/02_grupos_turnos/periodo.sql:17`). Sin RLS, sin trigger de estado.
- El único escritor de `grupos.periodo` es `CalendarioDelGrupoRepositorio.generar`, que inserta `'PROGRAMADO'`
  (`servicios/grupos/.../infraestructura/CalendarioDelGrupoRepositorio.java:46`). Ninguna línea de `servicios/**` escribe
  `ABIERTO` en `grupos.periodo`.
- `aportes` exige `ABIERTO` para generar obligaciones (`GenerarObligacionesDelPeriodo.java:81-85`, AP-CU21-04).
- `aportes` abre la cuota 1 por el evento `grupos.grupo_iniciado` sin mirar el estado del periodo
  (`CU21AbrirPrimeraCuota.java:41,84-96`); el estado solo viaja como etiqueta (`RegistroDelCalendario.java:103`).
- El cobro admite `PROGRAMADO|ABIERTO|EN_GRACIA` (`ConsultasRepositorio.java:267`): abrir no restringe el pago.
- Infra de trabajos lista en cada servicio: `@EnableScheduling` + ShedLock por esquema
  (`plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:40-41,74`); patrón vecino `RecargosDeMoraDiarios`.

## H1 — Reproducir el corte y demostrar la causa raíz
**CA:** Dado el stack real (NGINX→gateway→16 servicios→Postgres/Kafka), cuando se recorre EJEC5 hasta P5, entonces se
observa `AP-CU21-04` con el periodo 1 `PROGRAMADO`, y la causa queda demostrada con consultas y búsqueda de código.
**DoD:** salida del guion y del recorrido en `evidencia/`; consultas de estado del periodo, del outbox y del consumidor.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Stack real arriba | 16/16 healthy, nginx 200 | `bash despliegue/ensayos/ciclo_central_stack.sh` → «servicios healthy: 16/16» | HECHO (`evidencia/stack-arranque-antes.txt`) |
| H1.S1.M2 | Reproducir P5·apertura FAIL | la tabla del recorrido trae `P5·apertura FAIL` | `python3 scripts/ciclo_central_recorrido.py` → línea P5·apertura | HECHO (`evidencia/recorrido-antes.txt`) |
| H1.S1.M3 | Causa raíz demostrada | estados de los periodos tras el inicio, evento en outbox `PUBLICADO`, consumo en `aportes.evento_consumido`, obligaciones cuota 1, y grep sin escritores de `ABIERTO` | `psql` + `grep` pegados en `evidencia/causa-raiz.txt` | HECHO |

## H2 — `grupos` abre los periodos (corrección en el servicio dueño)
**CA:** Dado un grupo que se inicia, cuando `CU69IniciarGrupo` confirma, entonces el periodo 1 queda `ABIERTO` en la misma
transacción; y dado un grupo `CONFORMADO`/`EN_CURSO` con un periodo `PROGRAMADO` cuya `fecha_inicio` llegó y el anterior
ya abierto, cuando corre la apertura diaria, entonces ese periodo pasa a `ABIERTO` una sola vez.
**DoD:** `./gradlew :servicios:grupos:integrationTest --tests '*CU21AperturaDePeriodosTest*'` en verde con rol `svc_grupos`; la misma prueba
en rojo sin el cambio; regresión `:servicios:grupos:check` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Test de integración que falla antes | `CU21AperturaDePeriodosTest` contra Postgres real con `SET LOCAL ROLE svc_grupos` está en rojo sobre `dev` (no compila o falla la aserción de `ABIERTO`) | `./gradlew :servicios:grupos:integrationTest --tests '*CU21AperturaDePeriodosTest*'` → FAIL pegado | HECHO (`evidencia/test-antes-sin-cambio.txt`: 5/8 FAIL «PROGRAMADO»; sin la clase nueva, no compila) |
| H2.S1.M2 | `CalendarioDelGrupoRepositorio.abrirLosQueLlegaron/abrirElPrimero` + `AperturaDePeriodos` | transición `PROGRAMADO→ABIERTO` con la precondición en el `UPDATE` (estado, fecha, grupo vivo, anterior no `PROGRAMADO`) | el test de M1 de apertura por fecha en verde | HECHO (en `CalendarioDelGrupoRepositorio`; 8/8 PASS, `evidencia/test-despues.txt`) |
| H2.S1.M3 | `CU69IniciarGrupo` abre el periodo 1 | tras iniciar, periodo 1 `ABIERTO`, 2..N `PROGRAMADO` | test de M1 «al iniciar» en verde | HECHO (8/8 PASS) |
| H2.S1.M4 | Trabajo diario `AperturaDePeriodosDiaria` (ShedLock) | se registra en el contexto de Spring y el servicio arranca | `ArranqueTest` verde dentro de `:servicios:grupos:check` + contenedor `aportaya-grupos` healthy con el jar nuevo | HECHO (`ArranqueTest` en la regresión; contenedor healthy; el trabajo real abrió el periodo 2: `evidencia/trabajo-programado-real.txt`) |
| H2.S1.M5 | Duplicado / idempotencia | segunda corrida = 0 aperturas; reintento del inicio con la misma clave no cambia nada; dos aperturas concurrentes → una sola transición | tests de duplicado y concurrencia en verde | HECHO (8/8 PASS: segunda vuelta, reintento del inicio, dos réplicas) |
| H2.S1.M6 | Regresión del módulo | toda la suite de `grupos` en verde | `./gradlew :servicios:grupos:check` → BUILD SUCCESSFUL | HECHO (`evidencia/regresion-grupos.txt`: 125+345+184+2, 0 fallidos, BUILD SUCCESSFUL) |

## H3 — Recorrido real después del arreglo
**CA:** Dado el stack real con la imagen nueva de `grupos`, cuando se corre el recorrido de EJEC5, entonces `P5·apertura`
deja de fallar y P5 pasa **sin** el doble de apertura, con el mayor cuadrado.
**DoD:** salida del recorrido en `evidencia/` + consulta de cuadre.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Imagen nueva de `grupos` en el stack | `aportaya-grupos` healthy con el jar nuevo | `bootJar` + `docker build` + `compose up grupos` → healthy | HECHO (grupos healthy con el jar nuevo) |
| H3.S1.M2 | Recorrido completo | `P5·apertura` no aparece como FAIL; P5 PASS sin «CONTRA DOBLE de apertura» | `python3 scripts/ciclo_central_recorrido.py` → tabla pegada | HECHO (`evidencia/recorrido-despues-1.txt`, `-2.txt`, `diff-tablas-despues.txt`) |
| H3.S1.M3 | Cuadre del mayor | 0 asientos descuadrados; cobrado 2.1.02 periodo 1 = pozo | consulta SQL pegada | HECHO (`evidencia/despues-base.txt`: 0 descuadrados, 3 asientos 100.00/100.00) |
| H3.S1.M4 | P7: aportes reales del periodo 2 (pedido de la orquestadora, R5-01 de REV-5) | el trabajo programado real abre el periodo 2; `creadas=3`; 3/3 cuota 2 PAGADO; duplicado sin efecto; asientos cuadran; periodo 3 → 422 | `python3 scripts/ciclo_central_recorrido.py` (stack desde cero) → `P7 PASS` dos corridas | HECHO (`evidencia/recorrido-final-1/2.txt`, `diff-tablas-final.txt`) |

## H4 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | REPORTE.md con avance primero | report gate pasa | `python3 .claude/hooks/report_gate.py --self-test` | HECHO (report_gate self-test PASS) |
| H4.S1.M2 | Push de la rama | rama en el remoto | `git ls-remote origin claude/mvp-ejec8-apertura-periodo` | HECHO (`git ls-remote` → 9e78bdaf refs/heads/claude/mvp-ejec8-apertura-periodo) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El build del stack o la red bloquean imágenes | No se reproduce con el stack real | mirror.gcr.io (ya en el guion); si no, BLOQUEADO con evidencia |
| Abrir el periodo 1 al iniciar contradice una decisión de negocio no escrita | Cambio de semántica | Registrado como A1, derivado de R-GRP-20 + CU-21; reversible (una línea) |
| Periodos 2..N abiertos sin obligaciones generadas | La cuota 2 no nace sola | Fuera de alcance (A3, F2.L1.M04); se declara en el reporte |

## Cambios al plan (registrados)
- 2026-12-02 · El test se llama `CU21AperturaDePeriodosTest` y no `AperturaDePeriodosTest`: con el nombre original caía en el
  corredor `test` (5 s, sin contenedor; `buildSrc/.../aportaya.base.gradle.kts:147`) y moría por timeout del `@BeforeAll`.
  El corredor con Postgres es `integrationTest` (patrón `**/CU*Test.class`).
- 2026-12-02 · Hallazgo de causa raíz que acota el arreglo: la cadena outbox → Kafka → consumidor `grupo_iniciado` **sí**
  funciona (evento `PUBLICADO`, `aportes.evento_consumido` = 1, primera generación tras el doble `creadas: 0`). Lo único que
  falta es la transición `PROGRAMADO → ABIERTO`, que no implementa nadie. Por eso no se toca `aportes`.
- 2026-12-02 · Se agregó al recorrido (archivo de EJEC5) la rama `else` que registra `P5·apertura PASS` con el nivel inválido
  real (periodo 2 → 422): sin ella, con el arreglo el paso desaparecía de la tabla en vez de figurar como PASS.
- 2026-12-02 · Se quitó `TOPE_DE_PASADAS = 400` de `AperturaDePeriodos`: el barrido `sin-umbral-literal` (invariante 10) lo
  marcó; el bucle termina solo porque cada pasada saca al menos un periodo de `PROGRAMADO` y nada lo devuelve.
- 2026-12-02 · Pedido de la orquestadora (corrección REV-5 R5-01: el periodo 1 se paga en `PROGRAMADO`; el corte real es
  2..N): se agregó H3.S1.M4 y el paso `P7` al recorrido; el guion del stack pone el cron del trabajo cada minuto solo en su
  override temporal. El diagnóstico de este trabajo ya coincidía (`evidencia/causa-raiz.txt` §6).

## H5 — Observaciones de REV-8 (pedido de la orquestadora, 2026-12-02)
Fuente: `origin/claude/mvp-rev8-apertura-periodo` @ bbdf961c, `docs/trabajo/2026-12-01-rev8-apertura-periodo/INFORME.md`.
Alcance ampliado por la orquestadora: el **consumidor** de `periodo_abierto` en `servicios/aportes` (lo mínimo).
**CA:** Dado un grupo iniciado, cuando `grupos` abre un periodo, entonces en la misma transacción queda un evento
`grupos.periodo_abierto` en su outbox y `aportes` crea las obligaciones de ese periodo una sola vez aunque el mensaje llegue
dos veces; y en el recorrido real el periodo 2 se paga sin llamar a `POST /aportes/periodos/{id}/obligaciones`.
**DoD:** tests dirigidos de productor, pacto y consumidor (con duplicado) en verde; regresión `grupos` y `aportes` con
`--rerun-tasks`; `ci_pasos.sh` con «FALLOS: ninguno»; recorrido real con P7 sin endpoint manual.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Pacto `contratos/pactos/grupos-aportes-periodo-abierto.json` v1 | el pacto describe tópico, campos, ejemplo y garantías | lo leen las pruebas de M2 y M3 | HECHO (lo leen `CU21PeriodoAbiertoEventoTest` y `PactoPeriodoAbiertoTest`, ambos PASS) |
| H5.S1.M2 | Productor: `grupos.periodo_abierto` por outbox en la misma transacción de cada apertura (periodo 1 al iniciar y 2..N por fecha), con el calendario de `CalendarioDeAportesRepositorio` | un evento por apertura, ninguno si no abre; campos del pacto | `integrationTest --tests '*CU21PeriodoAbiertoEventoTest*'` | HECHO (`evidencia/h5-grupos-dirigidos.txt`) |
| H5.S1.M3 | Consumidor en `aportes`: `ConsumidorDePeriodoAbiertoKafka` + `CU21AbrirCuotaDelPeriodo`, idempotente por `event_id` (`evento_consumido`) y reusando la validación/registro de `GenerarObligacionesDelPeriodo` | correcto 3→3; mismo mensaje 2 veces → 1 vez; otro id → 0 nuevas; inválido (no ABIERTO / sin cupos) → rechazo sin marca | `:servicios:aportes:integrationTest --tests '*CU21CuotaDelPeriodoTest*'` + `test --tests '*PeriodoAbierto*'` | HECHO (`evidencia/h5-aportes-dirigidos.txt`; 1 PRODUCT_BUG del borde hallado y corregido) |
| H5.S1.M4 | R8-03: tope derivado (periodos `PROGRAMADO` con fecha cumplida al empezar) + timeout de transacción configurable | un repositorio que nunca deja de devolver filas corta en el tope y revierte | test «tope» en `CU21AperturaDePeriodosTest` | HECHO (test del tope PASS) |
| H5.S1.M5 | R8-02 + R8-12: MDC `trazaId`, contadores de vueltas/aperturas/fallos y gauge de último éxito, log por vuelta sin PII; test del disparador (éxito y `catch`) | métricas y MDC observables en el test | `test --tests '*AperturaDePeriodosDiariaTest*'` | HECHO (`AperturaDePeriodosDiariaTest` 3/3) |
| H5.S1.M6 | Bajas: R8-05 cron horario, R8-06 `reloj.hoy()` en el inicio, R8-07 `reloj.hoy()` en la apertura, R8-08 UUID de proceso propio, R8-11 doble del reloj que corre todo el calendario | compila y la regresión sigue verde | regresión de M8 | HECHO (en el código; la regresión de M8 lo cubre) |
| H5.S1.M7 | Recorrido real: P7 paga la cuota 2 sin el endpoint manual | P7 PASS sin `POST …/obligaciones` del periodo 2 | `python3 scripts/ciclo_central_recorrido.py` ×2 | HECHO (`evidencia/recorrido-h5-{1,2,3}.txt`, `diff-tablas-h5.txt`, `h5-runtime.txt`, `h5-carrera-y-consumidores.txt`) |
| H5.S1.M8 | Regresión + CI | `grupos` y `aportes` en verde con `--rerun-tasks`; `ci_pasos.sh` → «FALLOS: ninguno» | salidas pegadas | HECHO (`evidencia/regresion-h5.txt`, `evidencia/ci-pasos-salida.txt` «FALLOS: ninguno») |
| H5.S1.M9 | Reporte, push y aviso | REPORTE actualizado, rama publicada | `git ls-remote` | HECHO (`git ls-remote` → 5a0bdac6) |

Registrados sin cambio: R8-04 (DECISION_REQUIRED, Pablo; la orquestadora lo registra), R8-09 (plataforma, otro dueño),
R8-10 (comentario en `CU21AbrirPrimeraCuota`, se deja a la sesión de `aportes` para no chocar).

## H6 — Segunda vuelta de REV-8 (`origin/claude/mvp-rev8-apertura-periodo` @ 6b7da476)
**CA:** Dado un periodo que `grupos` abrió y cuyo `grupos.periodo_abierto` `aportes` no llegó a procesar (el manejador de
errores de la plataforma confirmó el offset tras agotar el backoff), cuando corre la reconciliación de `aportes`, entonces
las cuotas del periodo se crean una sola vez, y otra vuelta no crea nada.
**DoD:** test de integración (rol real) de la reconciliación en los tres niveles; test de la relectura contra un consumidor
Kafka simulado (`MockConsumer`, declarado); escenario de REV-8 reproducido en el stack real (quitar el permiso, abrir,
restaurar → 0 cuotas → reconciliación → 3 cuotas, 1 generación); `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks`.
**Estado:** HECHO

**Decisión de diseño (registrada):** la red de seguridad vive en `aportes` (dueño de las cuotas) y **relee el tópico
`aportaya.grupos.periodo_abierto` desde el principio** con un consumidor propio que **no confirma offsets**; todo evento sin su
marca en `aportes.evento_consumido` pasa por el mismo `CU21AbrirCuotaDelPeriodo` (idempotente). Alternativas descartadas:
(1) endpoint nuevo en `aportes` para que `grupos` pregunte «¿este periodo tiene cuotas?»: obliga a regenerar
`apps/backoffice/.../operaciones.json` (prohibido tocar `apps/**` en este trabajo); (2) `aportes` le pregunta a `grupos`:
`aportes` no tiene identidad de servicio (solo `grupos`, `entregas`, `inversiones`, `garantia`); (3) re-emitir periódicamente
desde `grupos` todo periodo ABIERTO: sin detección, ruido sin fin. **Límite declarado:** depende de la retención del tópico
(por omisión del broker, 7 días; `base.yml` no la cambia): si `aportes` estuviera caído más que eso, el evento ya no existe.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Relectura del tópico (`RelecturaDePeriodosAbiertosKafka`): desde el principio hasta los offsets finales tomados al empezar, sin confirmar, con plazo | lee todo lo publicado antes de empezar, nada después; corta con excepción si pasa el plazo | `:servicios:aportes:test --tests '*RelecturaDePeriodosAbiertos*'` (MockConsumer) | HECHO (`evidencia/h6-aportes-dirigidos.txt`: 4/4 contra MockConsumer) |
| H6.S1.M2 | Trabajo `ReconciliacionDePeriodosAbiertos` (ShedLock, MDC, métricas, último éxito) que procesa lo releído por `CU21AbrirCuotaDelPeriodo` | evento sin marca → cuotas; con marca → nada; inválido → contado como rechazado sin cortar la vuelta | `:servicios:aportes:integrationTest --tests '*CU21ReconciliacionDePeriodosTest*'` | HECHO (reconciliación 3/3 con rol real; disparador 2/2) |
| H6.S1.M3 | R8-14: gherkin de CU-21 reescrito en términos de producto (incluida la reconciliación) y las pruebas alineadas a él | `verificar_criterios.py` sin divergencias; sin «el reintento lo vuelve a evaluar» | `python3 scripts/verificar_criterios.py` | HECHO (`verificar_criterios.py` «Sin divergencias»; escenarios reescritos antes de alinear las pruebas) |
| H6.S1.M4 | Bajas: R8-16 inserciones ordenadas por `cupo_id`; R8-15 reclasificado; R8-17 registrado (plataforma) | regresión verde | regresión de M6 | HECHO (R8-16 aplicado; R8-15 reclasificado y R8-17 registrado en el REPORTE) |
| H6.S1.M5 | Escenario de REV-8 en el stack real | 0 cuotas tras el fallo; reconciliación → 3 cuotas, 1 generación; otra vuelta → igual | evidencia `h6-escenario-rev8.txt` | HECHO (`evidencia/h6-escenario-rev8.txt`, guion `h6_escenario_rev8.sh`) |
| H6.S1.M6 | CI + regresión | «FALLOS: ninguno»; `grupos` y `aportes` en verde con `--rerun-tasks` | salidas pegadas | HECHO (`evidencia/ci-pasos-salida-h6.txt` «FALLOS: ninguno»; `evidencia/regresion-h6.txt`) |
| H6.S1.M7 | Reporte, push y aviso | rama publicada | `git ls-remote` | HECHO (`git ls-remote` → 3c9947c5) |

## H7 — Tercera pasada de REV-8 (`a5decaa0`) e integración
**CA:** Dado un periodo ABIERTO según `grupos` que no tiene cuotas en `aportes` (aviso perdido o expirado del broker),
cuando corre la reconciliación de `grupos`, entonces lo detecta por la API de `aportes`, lo expone en una métrica y vuelve a
publicar `grupos.periodo_abierto`, de modo que las cuotas nacen una sola vez; si `aportes` no contesta, la vuelta queda en
ERROR (no en OK).
**DoD:** merge de `origin/claude/nice-mayer-29szbv` con los dos guiones combinados; tests dirigidos (rojo→verde del hueco);
escenario con el aviso borrado del broker en el stack real; `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks`;
recorrido completo.
**Estado:** HECHO (M2 DESCARTADO con motivo)

**Decisión (reemplaza la de H6, a pedido de la orquestadora / R8-18):** la red de seguridad deja de releer Kafka y pasa a
`grupos`, dueño del estado del periodo y con identidad de servicio: recorre por lotes (keyset por id, sin cargar todo en
memoria) sus periodos `ABIERTO` con la fecha cumplida en grupos en curso, y le pregunta a `aportes` por su API ya existente
`GET /aportes/periodos/{id}/recaudo` (200 = tiene cuotas; 422 `AP-CU21-05` = no tiene) con la identidad `SERVICIO_GRUPOS`
(se agrega como `@PermisoAlternativo`, que no cambia catálogos generados ni `apps/**`). Si no tiene, vuelve a publicar
`grupos.periodo_abierto` por outbox; el consumidor idempotente genera. Se excluyen los periodos con un aviso de menos de
`margen` (por omisión 15 min) para no competir con el listener. Se retiran la relectura de Kafka y sus pruebas de `aportes`
(H6): el mecanismo que probaban deja de existir; queda constancia acá y en el REPORTE (regla 80.5.5).

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Merge de la integración (28 + 8 bloques add/add) conservando EJEC-5 y P7 | sin marcadores; P5 de EJEC-5 + verificación de apertura; P7 de EJEC8; `ESPERADOS` sin B1 | `python3 -c ast.parse` + recorrido (M6) | HECHO (merge `9c3ef5cf`) |
| H7.S1.M2 | `aportes`: `SERVICIO_GRUPOS` como alternativo en `consultarRecaudoDelPeriodo` + su prueba web | grupos 200/422, sin permiso 403 | `:servicios:aportes:webTest --tests '*RecaudoWebTest*'` | DESCARTADO por F1.L1.M07 (IdentidadDeServicioWebTest exige 403 para SERVICIO_GRUPOS en recaudo): reemplazado por M9 |
| H7.S1.M3 | `grupos`: puerto + cliente HTTP `CuotasDelPeriodoPorHttp` (200/422 AP-CU21-05/otro) | tres niveles contra servidor HTTP de prueba | `:servicios:grupos:test --tests '*CuotasDelPeriodoPorHttp*'` | HECHO (cliente al endpoint `/cuotas`; `CuotasDelPeriodoPorHttpTest` 4/4) |
| H7.S1.M4 | `grupos`: `ReconciliacionDeCuotas` (lotes, margen, plazo) + trabajo con ShedLock, MDC, métricas (`sin_cuotas` gauge, `reavisados`, `sin_respuesta`, último éxito); R8-19: sin respuesta → vuelta ERROR | hueco: periodo ABIERTO sin cuotas → re-aviso; con cuotas → nada; aportes caído → ERROR | `:servicios:grupos:integrationTest --tests '*CU21ReconciliacionDeCuotasTest*'` (rojo con la red de H6 / sin la clase → verde) | HECHO (rojo `evidencia/h7-rojo-hueco.txt` 2/4 FAIL → verde 4/4; disparador 3/3) |
| H7.S1.M5 | Retirar la relectura de Kafka de `aportes` y ajustar CU-21 | sin clases ni pruebas de H6; `verificar_criterios` sin divergencias | `python3 scripts/verificar_criterios.py` | HECHO (5 clases/pruebas de H6 retiradas; `verificar_criterios.py` sin divergencias) |
| H7.S1.M6 | Escenario en el stack real: permiso quitado + `kafka-delete-records` del aviso | 0 cuotas y aviso borrado → reconciliación → 3 cuotas, 1 generación | `evidencia/h7-escenario-aviso-borrado.txt` | HECHO con `/cuotas` (`evidencia/h7-escenario-aviso-borrado.txt`, `h7-r8-19-aportes-caido.txt`; las corridas con `recaudo` quedan como `*-con-recaudo.txt`) |
| H7.S1.M7 | Recorrido completo + CI + regresión | recorrido con `ESPERADOS`; «FALLOS: ninguno»; `--rerun-tasks` verde | salidas pegadas | HECHO (recorrido final rc=0 ×2 `recorrido-h7-final.txt`, `diff-tablas-h7-final.txt`; CI «FALLOS: ninguno»; `regresion-h7.txt`) |
| H7.S1.M9 | (decisión de la orquestadora 04:05) Endpoint mínimo `GET /aportes/periodos/{id}/cuotas` solo `SERVICIO_GRUPOS` + BOLA + versión menor del contrato; catálogos regenerados con su generador (incluye el de `apps/backoffice`, autorizado) | 200 para grupos; 403 para cualquier otro; `IdentidadDeServicioWebTest` intacto | `:servicios:aportes:webTest` + `ci_pasos.sh` | HECHO (`evidencia/h7-dirigidos-endpoint.txt`: web 27, conteo con svc_aportes, cliente, reconciliación) |
| H7.S1.M10 | Preexistente de la integración (autorizado): `AportesController` ≤ 300 líneas y `CU21ObligacionesDelParticipanteTest` partido por responsabilidad, sin cambiar comportamiento; spotless en los 7 archivos de `aportes` | `testBarrido` y `spotlessJavaCheck` de `aportes` en verde; mismas pruebas y mismos nombres | `:servicios:aportes:check` | HECHO (`AportesController` 257 líneas + `RutasDeObligacionesDelParticipante`; prueba partida 5+6 = 11 casos con los mismos nombres; barrido y spotless de `aportes` en verde) |
| H7.S1.M8 | Reporte, push y aviso | rama publicada | `git ls-remote` | HECHO (`git ls-remote` → 9d674359) |

## H8 — Cuarta pasada de REV-8 (R8-20, R8-21, R8-22) y B-58

Pedido de la orquestadora (2026-12-02, tras integrar `98cced6a` en `claude/nice-mayer-29szbv` @ `f172dcdc`).
Merge de la integración hecho al abrir (`f172dcdc`, sin conflictos).

**CA:** Dado un periodo ABIERTO con menos cuotas que cupos ocupados, cuando corre la reconciliación, entonces `grupos` lo
re-avisa y las cuotas faltantes nacen una sola vez; dado un periodo ya confirmado con todas sus cuotas, la vuelta siguiente
NO vuelve a preguntar por él (salvo que cambie la cantidad de cupos ocupados). Dado un cobro de aporte, cuando `aportes`
publica `aporte_cobrado`, entonces el evento trae `grupoNombre` y `periodoNumero` (campos sumados, compatibles). El guion
exige que la reversa sea el espejo exacto del asiento original.
**DoD:** dirigidos rojo→verde; `ci_pasos.sh` «FALLOS: ninguno»; regresión grupos/aportes `--rerun-tasks`; recorrido real;
deriva del esquema en verde (columnas nuevas).
**Estado:** A MEDIAS (detenido por pedido de la cuenta, 2026-12-02)

**Decisiones de diseño (H8):**
- R8-20: la respuesta de `aportes` se compara con los cupos `OCUPADO` con titular que `grupos` conoce (los mismos que viajan
  en `periodo_abierto`); `generadas < esperados` → re-aviso (idempotente por la unicidad periodo + cupo, genera solo las que
  faltan). La regla de negocio para un cupo que entra a mitad de periodo no está escrita: con esto ese cupo recibe la cuota
  del periodo en curso en la vuelta siguiente — se registra como ambigüedad `DECISION_REQUIRED` (Pablo), no se adivina más.
- R8-21: marca local durable en `grupos.periodo` (`cuotas_confirmadas SMALLINT NULL`, `cuotas_confirmadas_en TIMESTAMPTZ NULL`,
  por `COLUMNAS_AGREGADAS` del generador). La vuelta solo pregunta por periodos sin marca o cuya marca difiere de los cupos
  ocupados actuales; régimen estable = cero llamadas. La vuelta se mide (temporizador) y corta ordenadamente antes del
  plazo, dejando el resto para la siguiente en vez de fallar.
- B-58: `aportes` no guarda el nombre del grupo ni el número del periodo. Se suman (opcionales) a la respuesta de
  `GET /grupos/obligaciones/admisibilidad` que `aportes` ya consulta antes de todo cobro, y viajan a `aporte_cobrado`.
  D-5: el destinatario ya se publica como `usuarioId` (titular verificado, AP-CU21-06) — se declara, no se duplica.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Esquema: `cuotas_confirmadas` y `cuotas_confirmadas_en` en `grupos.periodo` (puml + generador) | columnas en `sql/` y en la base; deriva en verde | `python3 scripts/generar_ddl.py` + aplicar dos veces + deriva | HECHO (`evidencia/h8-esquema-x2.txt`: HEAD→nueva ×2 exit 0, deriva «ninguna» 26 tablas, jOOQ con las 2 columnas) |
| H8.S1.M2 | R8-20: cliente devuelve `generadas`; reconciliación compara con cupos esperados y re-avisa la cobertura parcial | 1 cuota / 3 cupos → re-aviso → 3 | `:servicios:grupos:integrationTest --tests '*CU21ReconciliacionDeCuotasTest*'` (rojo→verde) | HECHO (`evidencia/h8-dirigidos-grupos.txt`: CU21Reconciliacion 7/7 con «1 cuota para tres cupos → re-aviso»; rojo = hallazgo del revisor `v4-r8-18-hueco-intento1-cobertura-parcial.txt`, la prueba nueva no se corrió contra el código viejo porque cambió el puerto) |
| H8.S1.M3 | R8-21: marca de reconciliado, candidatos solo sin marca o con marca desactualizada, vuelta medida y acotada por plazo | 2.ª vuelta = 0 consultas; cupo nuevo → vuelve a preguntar | mismo test + `ReconciliacionDeCuotasDePeriodosTest` | HECHO (mismo archivo: «confirmado no se vuelve a preguntar» + «plazo agotado corta ordenado»; disparador 4/4 ×3 tras el arreglo del gauge NaN) |
| H8.S2.M1 | R8-22: el guion espera la reversa por `origen_id = tx AND glosa LIKE 'Reversa:%'` y exige neto 0 por cuenta | chequeo falla con un asiento no espejo | recorrido real | HECHO (corrido en el stack real en H9.S2.M3: `evidencia/h9-recorrido.txt` «espejo exacto del asiento original: … 2.1.01 BOB neto 0.00, 2.1.02 BOB neto 0.00; ESPEJO», Reversa PASS) |
| H8.S3.M1 | B-58 grupos: `AdmisibilidadDePago` suma `grupoNombre` y `periodoNumero` (opcionales, versión menor) solo al titular | titular los recibe; ajeno no | `:servicios:grupos:*Test --tests '*Admisibilidad*'` | HECHO (`evidencia/h8-dirigidos-grupos.txt`: `CU21RotuloDelPeriodoTest` 3/3 — titular, periodo ajeno y no titular; contrato grupos 1.1.0) |
| H8.S3.M2 | B-58 aportes: `aporte_cobrado` suma `grupoNombre` y `periodoNumero`; pacto v2 compatible | evento con los dos campos; consumidor previo sigue leyendo | `CU21EventoDeAporteTest` + `ConsumidorDeAportesKafkaTest` (nucleo) | HECHO (`evidencia/h8-dirigidos-aportes.txt`: `CU21EventoDeAporteTest` 6/6 con rotulo y sin rotulo (v1), cliente 11/11, web 35/35; consumidor de núcleo 4/4 leyendo el ejemplo v2) |
| H8.S4.M1 | CI + regresión + recorrido + reporte + push + aviso | «FALLOS: ninguno»; `--rerun-tasks` verde; recorrido rc=0 | salidas pegadas | HECHO (nube 2026-12-02: regresión `h9-regresion-2.txt` BUILD SUCCESSFUL; `h9-ci-pasos.txt` «FALLOS: ninguno»; recorrido rc=0 `h9-recorrido.txt` con Reversa espejo exacto y B-58·rotulo PASS; escenario `h8-escenario-cobertura-parcial.txt` exit=0: 2 de 3 → re-aviso → 3 cuotas, confirmadas=3, vueltas siguientes 0 consultas; aviso = mensaje de cierre con SHA) |

## H9 — P-22: la cuota PAGADA cuyo aporte se reversa (CU-14) vuelve a PENDIENTE / EN_MORA

Pedido de la orquestadora (2026-12-02, reanudación EJEC-8). Decisión vinculante de Pablo P-22 (REPORTE de
`claude/nice-mayer-29szbv`, «Decisiones de Pablo del 2026-12-02»): la cuota **vuelve a PENDIENTE**, o a **EN_MORA** si ya venció.

**Descubrimiento (hechos con ruta):**
- La cuota es `aportes.obligacion_aporte` (servicio `aportes`). La reversa es de `nucleo-financiero`
  (`CU14ReversarTransaccion.java:281-305`): escribe billetera + contra-asiento del mayor (B-47) y publica por outbox
  `nucleo_financiero.transaccion_reversada` con `origenTipo`, `origenId` (= la obligación, para un aporte), `monto`, `moneda`
  y `asientoContraId` (campos sumados por EJEC-7 justamente para que `aportes` converja sin leer su base).
- `aportes` no consume ese evento (git grep vacío). El contra-asiento del mayor ya lo hace `nucleo` en la misma tx de la
  reversa: `aportes` NO escribe asientos (no es dueño del mayor); 91.1.3 queda cubierta en el productor.
- Patrón existente a copiar: `CU21CompensarAporte` + `ConsumidorDeAportesNoAplicadosKafka` (misma transición
  PAGADO→PENDIENTE/EN_MORA vía `SaldoDeLaObligacion.estadoSegunSaldo`, `pagos.reversar` con precondición en la escritura
  y `uq_historial_estado_pago_salida`, candado de la obligación, `evento_consumido` en la misma tx, auditoría, outbox).
- El evento NO trae `pagoId` (la clave del libro `aporte-cobrado:<pagoId>` vive en `nucleo`). Agregarlo es tocar `nucleo`
  (fuera del lote). Se resuelve en `aportes` con lo que el contrato da (obligación + importe + moneda).

**Ambigüedad registrada (a confirmar con Pablo / REV-8):** A9-1. Si la obligación tiene **varios pagos vigentes del mismo
importe**, el evento no dice cuál se reversó. Supuesto: se marca `REVERSADO` el más reciente (orden determinista
`fecha_hora_acreditacion DESC, id DESC`). El estado y el saldo de la cuota quedan iguales con cualquiera de ellos; lo que
cambia es qué pago queda disponible para un reembolso CU-19 posterior. Arreglo de fondo: `pagoId` aditivo en
`transaccion_reversada` (lote de `nucleo-financiero`).

**CA:** Dado un aporte PAGADO cuya transacción de billetera se reversa por CU-14, cuando `aportes` consume
`transaccion_reversada`, entonces el pago queda `REVERSADO` y la cuota vuelve a `PENDIENTE` (o `EN_MORA` si su fin de gracia
ya pasó), una sola vez aunque el evento llegue repetido o con otro id; un evento de otro origen no toca nada; un evento
incoherente (importe/moneda que no corresponde a ningún pago vigente) no cambia nada y queda visible.
**DoD:** dirigidos `:servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` verde contra Postgres real con
`svc_aportes`; consumidor + pacto; regresión `aportes` `--rerun-tasks`; `ci_pasos.sh`; recorrido real (o NO COMPROBADO con
el error literal).
**Estado:** HECHO a nivel de microtareas (6/6, nube 2026-12-02); pendiente la revisión independiente de REV-8 (no autoaprobado)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Caso de uso `CU14RevertirAporte` (aportes): ubica el pago, lo reversa con precondición en la escritura, recalcula el estado con `estadoSegunSaldo`, idempotente por evento y por transacción original y auditoría (sin evento nuevo: no hay consumidor que lo pida; ver riesgos) | correcto (PENDIENTE), límite (repetido, otro evento misma original, justo al vencimiento → PENDIENTE, vencida → EN_MORA, dos pagos), inválido (otro origen, importe sin pago, moneda distinta, con reembolso) | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` | HECHO (nube 2026-12-02, `evidencia/h9-dirigidos-nube-1.txt` 8/8 + 7/7; re-corrido tras H9.S1.M3 en `evidencia/h9-dirigidos-nube-2.txt` 8/8 + 8/8) |
| H9.S1.M2 | Borde Kafka `ConsumidorDeTransaccionesReversadasKafka` + pacto `nucleo-financiero-aportes-transaccion-reversada.json` | lee el ejemplo del pacto; sin cabecera/campo → rechaza | `./gradlew :servicios:aportes:test --tests '*ConsumidorDeTransaccionesReversadas*'` | HECHO (mismo archivo: 3/3) |
| H9.S1.M3 | Precondición en el UPDATE de la cuota (pedido EJEC-8 nube): `revertirPagoSiSigue` con `version` esperada y `monto_pagado >= monto` en el WHERE; si no afecta 1 fila, se aborta la tx (el pago tampoco queda REVERSADO) | UPDATE con 0 filas → excepción y rollback; caminos existentes sin cambio | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` con caso nuevo «versión cambiada → nada cambia» | HECHO (rojo con el CU14 de HEAD `evidencia/h9-m3-rojo.txt`: «Expecting code to raise a throwable», 8 tests/1 failed; verde `evidencia/h9-dirigidos-nube-2.txt`: 8/8 + 8/8 + consumidor 3/3) |
| H9.S2.M1 | Regresión `aportes` + `grupos` `--rerun-tasks` (incluye `integrationTest` y `check`) | BUILD SUCCESSFUL | `./gradlew --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:aportes:integrationTest :servicios:aportes:check` | HECHO (1.ª corrida `evidencia/h9-regresion-1.txt` FAIL: `testBarrido` tamaño de archivo, `ObligacionRepositorio.java` 305 líneas por H9.S1.M3 → PRODUCT_BUG propio, método movido a `ReversaDePagoRepositorio`; 2.ª corrida `evidencia/h9-regresion-2.txt` BUILD SUCCESSFUL, aportes 213+95+4+121, grupos 368+132+2+184, 0 fallos) |
| H9.S2.M2 | Réplica `ci_pasos.sh` | «FALLOS: ninguno» | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (1.ª corrida FAIL `6b verificar_seguridad`: `CU14ReversaDeAporteTest.java:55 — SQL concatenado` (TEST_BUG, spotless partió el literal) → bloque de texto; dirigidos re-corridos `h9-dirigidos-nube-3.txt` 8/8+8/8+3/3; 2.ª corrida `h9-ci-pasos.txt` «FALLOS: ninguno») |
| H9.S2.M3 | Recorrido del ciclo en el stack real (incluye Reversa espejo exacto H8.S2.M1 y la cuota que vuelve a PENDIENTE) | recorrido rc=0 con Reversa PASS | `bash despliegue/ensayos/ciclo_central_stack.sh` + `python3 scripts/ciclo_central_recorrido.py` | HECHO (nube: stack 16/16 + nginx 200 `h9-stack-arranque.txt`; recorrido rc=0 `h9-recorrido.txt`: Reversa PASS espejo exacto, **P-22·cuota PASS** cuota=PENDIENTE, 1 pago REVERSADO, monto_pagado 0.00; re-entrega real por Kafka DUPLICADO / YA_REVERTIDO sin cambios `h9-stack-idempotencia.txt`) |

## H10 — Quinta pasada de REV-8 (`origin/claude/mvp-rev8-apertura-periodo`, INFORME FAIL: R8-23, R8-24 Media; R8-25, R8-26 Baja)

Relevo c de EJEC-8, sesión de nube 2026-12-02, sin interlocutor. Lote: solo `servicios/aportes` (+ su contrato y `sql/` de
aportes si hiciera falta; no hizo falta tocar esquema).

**Descubrimiento (hechos con ruta):**
- CU-19 `solicitar` toma un advisory lock (pago+clave) y lee el estado del pago sin el candado de la obligación
  (`CU19ReembolsarPago.java:105-119`); el INSERT de `reembolso` no tiene precondición (`PagoRepositorio.solicitarReembolso`).
  `aprobar` ejecuta el reembolso (`ejecutarReembolso`) antes de bloquear la obligación y no vuelve a mirar el pago (`:188-199`).
- CU-14 escribe la marca por transacción original antes de decidir (`CU14RevertirAporte.java:114`) y, si no aplica
  (`OBLIGACION_INEXISTENTE`, `SIN_PAGO_QUE_COINCIDA`, `NO_REVERTIBLE`), solo queda un `WARN` en el consumidor
  (`ConsumidorDeTransaccionesReversadasKafka.java:60-66`).
- `comun.bitacora_evento` es append-only, encadenada por hash, con índices por `entidad`, `entidad_id` y `accion`
  (`sql/30_indices/09_auditoria_reportes.sql:7-14`), y `accion` admite `RECHAZO` (`bitacora_evento.sql:30`). Sirve de rastro
  durable y consultable sin tocar esquema. `aportes` ya tiene Micrometer (`build.gradle.kts:72`).

**Decisión técnica (registrada):** R8-24 se registra en la bitácora (`entidad='transaccion_reversada'`,
`entidad_id=transaccionOriginalId`, `accion='RECHAZO'`, `valor_nuevo` con `resultado`, `obligacionId`, `pagoId`, `eventoId`,
`requiereRevision:true`), una sola vez por original (marca `aportes.transacciones-reversadas.no-aplicada`), sin importes ni
datos de personas; más el contador `aportes.reversas{resultado}`. La marca por original pasa a escribirse **solo cuando la
reversa se aplica**; la comprobación previa es de lectura bajo el candado de la obligación. Así un reverso no aplicado se puede
reprocesar cuando operaciones destrabe la causa (p. ej., rechazar el reembolso).

**CA:** Dado un pago ACREDITADO, cuando un reembolso CU-19 y una reversa CU-14 compiten, entonces gana exactamente uno: o el
reembolso queda SOLICITADO y la reversa no se aplica (y queda registrada), o el pago queda REVERSADO y el reembolso se rechaza
con AP-CU19-01; ninguna aprobación ejecuta un reembolso sobre un pago REVERSADO. Dado un reverso que no se aplica, entonces
queda una fila consultable en la bitácora y nada más cambia; el mismo mensaje dos veces deja una sola fila.
**DoD:** dirigidos `:servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*' --tests '*CU19*'` verdes contra
Postgres real con `svc_aportes`; test de carrera real (dos transacciones, latches) rojo antes / verde después; regresión
`aportes` `--rerun-tasks`; `ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO a nivel de microtareas (7/7, nube 2026-12-02); pendiente la revisión independiente de REV-8 (no autoaprobado)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H10.S1.M1 | Test de carrera R8-23 (dos transacciones con latches, en los dos órdenes) — rojo contra el código actual | el test falla en HEAD reproduciendo el reembolso sobre pago REVERSADO | `./gradlew :servicios:aportes:integrationTest --tests '*CU19CarreraConReversa*'` → FAIL en HEAD | HECHO (rojo en HEAD `evidencia/h10-r8-23-rojo.txt`: solicitudPrimero «expected NO_REVERTIBLE but was REVERTIDO», reversaPrimero y aprobarSobrePagoReversado «Expecting code to raise a throwable»; 3 tests/3 failed. Corridas descartadas: Docker Hub 429 y base reusada → DATA, ver REPORTE) |
| H10.S1.M2 | CU-19 `solicitar` bajo el candado de la obligación + INSERT con precondición del estado del pago; `aprobar` bloquea la obligación antes de ejecutar y el INSERT de ejecución exige pago vigente | carrera: solo uno gana en los dos órdenes; caminos CU-19 existentes sin cambio | mismo comando + `--tests '*CU19*'` → verde | HECHO (`evidencia/h10-r8-23-verde.txt`: BUILD SUCCESSFUL; CU19CarreraConReversa 3/3, CU19* + CU14ReversaDeAporte* + AppendOnly + CU21Compensa* 68 tests, 0 fallos) |
| H10.S2.M1 | CU-14: marca por original solo al aplicar; no aplicada → fila en bitácora (una por original) + contador | correcto (REVERTIDO deja marca), límite (mismo mensaje ×2 → 1 fila; otro evento misma original no aplicada → 1 fila; reproceso tras destrabar → REVERTIDO), inválido (SIN_PAGO, NO_REVERTIBLE, OBLIGACION_INEXISTENTE → fila y nada más) | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` → verde | HECHO (`evidencia/h10-r8-24-dirigidos.txt`: BUILD SUCCESSFUL; CU14ReversaNoAplicada 6/6, CU14* + CU19* + CU21Compensa* + consumidor sin fallos. 1.ª corrida: TEST_BUG del doble de datos, faltaba `ejecutado_por`) |
| H10.S3.M1 | R8-25 (Baja): emitir `aportes.aporte_revertido` por outbox en la reversa aplicada (sin consumidor; si avisa o recarga es DECISION_REQUIRED de Pablo) | REVERTIDO deja 1 fila en outbox; no aplicada, 0 | `--tests '*CU14ReversaDeAporte*'` → verde | HECHO (`evidencia/h10-r8-25-dirigidos.txt`: BUILD SUCCESSFUL, CU14* 22 + CU19Carrera 3, 0 fallos; `aplicadaNoDejaFila` y `reprocesoTrasDestrabar` exigen 1 `aporte_revertido`, `sinPagoDejaFila` 0) |
| H10.S3.M2 | R8-26 (Baja): el productor verifica también el pacto `aportes-notificaciones-aporte-cobrado.json`. **Plan corregido**: el pacto se trae byte a byte desde EJEC-12 (`b58cccfc5`, `cmp` idéntico) en vez de descartarlo | el cobro con rótulo publica todo lo que notificaciones exige y el rótulo v2 bien tipado | `./gradlew :servicios:aportes:integrationTest --tests '*CU21EventoDeAporte*'` | HECHO (`evidencia/h10-r8-26-pacto.txt`: BUILD SUCCESSFUL, CU21EventoDeAporteTest 7/7 con `cumpleElPactoConNotificaciones`) |
| H10.S4.M1 | Regresión `aportes` `--rerun-tasks` (test, integrationTest, webTest, testBarrido, check) | BUILD SUCCESSFUL | `./gradlew --continue --rerun-tasks :servicios:aportes:check :servicios:aportes:integrationTest` | HECHO (1.ª corrida `evidencia/h10-regresion-aportes-1.txt` FAIL: barrido `CU19ReembolsarPago.java` 314 y `PagoRepositorio.java` 301 líneas + `spotlessJavaCheck` → PRODUCT_BUG propio: regla a `dominio/PagoReembolsable`, comentarios compactados, `spotlessApply`; 2.ª corrida `evidencia/h10-regresion-aportes-2.txt` BUILD SUCCESSFUL: test 95, integrationTest 223, webTest 121, testBarrido 4, 0 fallos) |
| H10.S4.M2 | Réplica `ci_pasos.sh` | «FALLOS: ninguno» | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (1.ª corrida `evidencia/h10-ci-pasos-1.txt` FAIL `6d verificar_criterios`: prueba CU-19 sin prefijo admitido → TEST_BUG de convención, renombrada a «rechaza · …» (misma aserción; `CU19CarreraConReversa` re-corrido BUILD SUCCESSFUL); 2.ª corrida `evidencia/h10-ci-pasos-2.txt` «FALLOS: ninguno») |

## H11 — Sexta pasada de REV-8 (INFORME FAIL solo por R8-27 Media; R8-28 Baja)

Relevo d de EJEC-8, sesión de nube 2026-12-02, sin interlocutor. Lote: solo `servicios/aportes` (+ contrato y `sql/` de
aportes si hiciera falta). INFORME: `origin/claude/mvp-rev8-apertura-periodo:docs/trabajo/2026-12-02-rev8-aportes/INFORME.md`.

**Descubrimiento (hechos con ruta):**
- CU-14 decide NO_REVERTIBLE si `reembolsadoDe` no es cero (`CU14RevertirAporte.java:145-148`), y `reembolsadoDe` cuenta todo
  lo que no está RECHAZADO, SOLICITADO incluido (`PagoRepositorio.java:162-171`). En ese caso el pago sigue ACREDITADO aunque
  la plata ya volvió a la billetera en `nucleo`.
- `aprobar` (`CU19ReembolsarPago.java:188-199`) toma el candado de la obligación y `ejecutarReembolso` exige solo reembolso
  SOLICITADO + pago ACREDITADO/CONCILIADO: nada mira la reversa no aplicada → ataque A3 de REV-8 ejecuta el reembolso.
- `historial_estado_reembolso.ejecutado_por` es NOT NULL con FK a `usuario` (`sql/10_tablas/03_aportes_pagos_qr/
  historial_estado_reembolso.sql:11`): el sistema no puede rechazar un reembolso solo sin un usuario → la variante «la reversa
  aplicada rechaza el reembolso pendiente» exigiría esquema nuevo. `aportes.evento_consumido` es de `aportes`, INSERT-only para
  `svc_aportes` (`sql/00_base/03_permisos.sql:220`).
- Límite de 300 líneas por archivo (`BarridoTest`): `CU19ReembolsarPago.java` 299, `PagoRepositorio.java` 297.

**Decisión técnica (registrada):** se mantiene la decisión vigente «un pago con reembolso solicitado no se revierte solo»
(tests `conReembolso`, `solicitudPrimero`, `reprocesoTrasDestrabar` sin cambio) y la defensa va en `aprobar`, segunda opción del
INFORME: cuando CU-14 queda NO_REVERTIBLE escribe, en la misma transacción y bajo el candado de la obligación, una marca durable
del **pago** en `aportes.evento_consumido` (`id_evento = pagoId`, consumidor `aportes.transacciones-reversadas.pago-no-aplicado`,
append-only). La escritura de ejecución del reembolso exige `NOT EXISTS` de esa marca (precondición en la escritura, 96.3.2).
Sin esquema nuevo. Ambigüedad: si el negocio prefiere que SOLICITADO no bloquee la reversa — confirmar con Pablo.

**CA:** Dado un pago con un reembolso SOLICITADO, cuando llega la reversa de su transacción y queda NO_REVERTIBLE, entonces la
aprobación posterior se rechaza con AP-CU19-01, no escribe historial EJECUTADO, no emite `reembolso_ejecutado` y no baja lo
pagado de la cuota. Los ataques A1, A2, A4 y los dirigidos CU-14/CU-19 siguen verdes.
**DoD:** test A3 rojo en HEAD / verde después; `--tests '*CU14*' --tests '*CU19*'`; regresión `aportes` `--rerun-tasks`;
`ci_pasos.sh` «FALLOS: ninguno».
**Estado:** HECHO a nivel de microtareas (5/5, nube 2026-12-02); pendiente la revisión independiente de REV-8 (no autoaprobado)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H11.S1.M1 | Test A3 (secuencial) + A1/A2/A4 de REV-8 como tests del producto (`CU14ReversaConReembolsoSolicitadoTest`) — rojo en HEAD | A3 falla mostrando el reembolso ejecutado | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaConReembolsoSolicitado*'` → FAIL solo A3 | HECHO (`evidencia/h11-r8-27-rojo.txt` en HEAD `8d185b3cb`: 6 tests, 2 failed — A3 y «segundo reembolso» «Expecting code to raise a throwable»; A1, A2, A4 y el control de otro pago verdes) |
| H11.S1.M2 | Marca por pago en NO_REVERTIBLE + `NOT EXISTS` en `ejecutarReembolso` + mensaje AP-CU19-01 | A3 verde (límite: reproceso tras destrabar; inválido: aprobar tras NO_REVERTIBLE) | mismo comando + `--tests '*CU14*' --tests '*CU19*'` → verde | HECHO (`evidencia/h11-r8-27-verde.txt`: BUILD SUCCESSFUL; CU14* + CU19* 61 tests, 0 fallos; `CU14ReversaConReembolsoSolicitadoTest` 6/6) |
| H11.S2.M1 | R8-28 (Baja): declarar el destrabe como manual en el javadoc de CU-14 y el REPORTE (sin herramienta nueva) | comentario y reporte dicen que no hay reproceso automático | `grep -n "manual" CU14RevertirAporte.java` | HECHO (`evidencia/h11-r8-28-grep.txt`: `CU14RevertirAporte.java:135` «R8-28 · el destrabe es MANUAL: no hay caso de uso de reproceso»; declarado en el REPORTE) |
| H11.S3.M1 | Regresión `aportes` `--rerun-tasks` | BUILD SUCCESSFUL | `./gradlew --continue --rerun-tasks :servicios:aportes:check :servicios:aportes:integrationTest` | HECHO (`evidencia/h11-regresion-aportes.txt`: BUILD SUCCESSFUL; test 95, integrationTest 229, webTest 121, testBarrido 4, 0 fallos) |
| H11.S3.M2 | Réplica `ci_pasos.sh` | «FALLOS: ninguno» | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (`evidencia/h11-ci-pasos.txt`: 15 pasos exit=0, «FALLOS: ninguno», árbol limpio) |
