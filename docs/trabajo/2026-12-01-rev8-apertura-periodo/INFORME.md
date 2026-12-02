# Informe REV8 — revisión estricta de EJEC8 (B-15 · apertura de periodos)
> **Segunda vuelta (33949ce5): FAIL — 1 Alta (R8-13: el consumidor de grupos.periodo_abierto pierde el evento tras ~16 s de fallos; periodo ABIERTO sin cuotas). Ver «Segunda vuelta» al final.**

> **Primera vuelta (54cfb980): PASS CON OBSERVACIONES — 0 Bloqueante · 0 Alta · 5 Media (una es DECISION_REQUIRED y otra preexistente de plataforma) · 7 Baja.**
> Ítems: 6 PASS (V1, V2, V3, V4, V7, V8) · 2 FAIL (V6 visibilidad, V9 palabras) · 1 BLOCKED por decisión de negocio (V5).

- Fecha: 2026-12-02 · Rama revisada: `claude/mvp-ejec8-apertura-periodo` @ `54cfb980` contra `origin/dev` @ `da44e755`
- Rama de este informe: `claude/mvp-rev8-apertura-periodo` (solo `docs/`; **ningún cambio de producto**).
- Todo lo de abajo se **reprodujo en esta sesión**; no se tomó nada del REPORTE de EJEC8 como evidencia.
- Entorno: `dockerd` local; Testcontainers (Postgres 16) para las suites; stack real con
  `bash despliegue/ensayos/ciclo_central_stack.sh` (16/16 healthy, `nginx /nginx-vivo -> 200`, `evidencia/v8-stack-arranque.txt`).
- Cambios temporales de producto **solo para reproducir** (revertidos, `git status` limpio en `servicios/` antes del commit):
  (a) comentar `CU69IniciarGrupo.java:136`, (b) mutar el `NOT EXISTS` de `CalendarioDelGrupoRepositorio.java:92`.
  La prueba extra de revisión no se commitea como test: queda como texto en `evidencia/CU21Rev8AperturaBordesTest.java.txt`.

## Veredictos por ítem

### V1 — ¿La causa raíz explica todos los síntomas? — PASS

Síntomas: (s1) `POST /aportes/periodos/{id}/obligaciones` → 422 AP-CU21-04 aun para el periodo 1; (s2) los periodos 2..N
nunca pasaban a `ABIERTO`; (s3) la cuota 1 sí se podía pagar.

- En `origin/dev` el único escritor de `grupos.periodo` es el `INSERT … 'PROGRAMADO'` (`CalendarioDelGrupoRepositorio.java:45`);
  en la rama, los únicos `UPDATE` de estado son los dos nuevos (`:73` y `:92`):
  ```text
  $ grep -rn "grupos.periodo" servicios/*/src/main --include=*.java | grep -v SELECT
  servicios/grupos/.../CalendarioDelGrupoRepositorio.java:45:  INSERT INTO grupos.periodo
  servicios/grupos/.../CalendarioDelGrupoRepositorio.java:73:  UPDATE grupos.periodo SET estado = 'ABIERTO'
  servicios/grupos/.../CalendarioDelGrupoRepositorio.java:92:  UPDATE grupos.periodo p SET estado = 'ABIERTO'
  ```
- (s1) `GenerarObligacionesDelPeriodo.java:81` exige `"ABIERTO".equals(p.estado())` → explica el 422 de todos los periodos.
- (s3) `ConsultasRepositorio.java:267` admite `('PROGRAMADO','ABIERTO','EN_GRACIA')` → explica que la cuota 1 se pagara.
- (s2) sin escritor de `ABIERTO`, el 2..N no se abre nunca. La causa explica los tres.
- Matiz (no invalida el PASS): el síntoma de negocio «la cuota 2 no nace sola» **sigue**: nadie llama a la generación al abrir
  (no hay evento `periodo_abierto`); EJEC8 lo declara en Pendiente (F2.L1.M04). Ver R8-01.

### V2 — Rojo→verde con el rol real — PASS

```text
# verde (código de la rama)
$ ./gradlew -q :servicios:grupos:integrationTest --tests '*CU21AperturaDePeriodosTest*'
TEST-bo.aportaya.grupos.CU21AperturaDePeriodosTest.xml  tests="8" failures="0" errors="0"
# rojo (CU69IniciarGrupo.java:136 comentada; restaurada después)
rc=1   tests="8" failures="5" errors="0"
# mutación del orden (NOT EXISTS ... a.estado='NUNCA'; restaurada después)
rc=1   tests="8" failures="1"  -> «Dado un periodo 2 todavia PROGRAMADO con fecha futura y un periodo 3 con fecha cumplida …»
```
Rol real: los helpers del test hacen `SET LOCAL ROLE svc_grupos` antes de `inicio.iniciar` y `apertura.abrirHasta`
(`CU21AperturaDePeriodosTest.java:173-185`). Coincide con lo declarado (5/8 → 8/8).
Regresión del módulo (reproducida): `BUILD SUCCESSFUL in 2m 39s` · test 125/0 · integrationTest 345/0 · webTest 184/0 ·
testBarrido 2/0 (`evidencia/regresion-grupos-raw.txt`).
Evidencia: `evidencia/v2-rojo-raw.txt`, `evidencia/mutacion-orden-raw.txt`, `evidencia/v2-v3-v4-raw.txt`.

### V3 — Concurrencia: dos réplicas + el inicio en paralelo — PASS

1. **Dos sesiones Postgres reales** en la base del stack, rol `svc_grupos`, el `UPDATE` literal de `:92` con `hoy=2026-12-16`;
   A retiene la fila 4 s:
   ```text
   A empieza 21:41:06.106 → UPDATE 1 (numero 3, 6cbed8fd…) → A commit 21:41:10.111
   B empieza 21:41:07.079 → (espera el lock de fila) → UPDATE 0 (0 rows) → B termina 21:41:10.112
   ```
   La precondición en la escritura (`estado='PROGRAMADO'`, re-evaluada por READ COMMITTED tras el commit de A) impide el
   doble. `evidencia/v3-concurrencia-sql-real.txt`.
2. **4 vueltas de puesta al día a la vez** (prueba extra, rol real): `aperturas del grupo=2` (el 2 y el 3, una vez cada uno),
   final `[ABIERTO, ABIERTO, ABIERTO]`.
3. **Inicio ‖ 3 vueltas de apertura** (grupo con fecha de inicio hoy, prueba extra): `[1|2026-12-02|ABIERTO, 2|2027-01-02|PROGRAMADO, 3|2027-02-02|PROGRAMADO]`
   — el periodo 1 una sola vez; las vueltas no ven filas sin commit del inicio.
   ```text
   CU21Rev8AperturaBordesTest  tests="3" failures="0" errors="0"
   ```
4. ShedLock: la fila existe y se usa en el contenedor real:
   `grupos-apertura-periodos | 2026-12-01 21:40:00.001-04 | 2026-12-01 21:40:30-04 | b623931bdfff` (`evidencia/v6-v8-trabajo-real.txt`).

**No cubierto:** dos **contenedores** `grupos` reales compitiendo por ShedLock (el compose fija `container_name`). La
corrección no depende del lock (punto 1).

### V4 — Zona horaria y bordes — PASS (con R8-06 preexistente)

Prueba extra con `Reloj.fijo` sobre `AperturaDePeriodos.abrirLosDeHoy` (el camino real del trabajo):
```text
REV8 calendario 31-ene MENSUAL: [1|2027-01-31|ABIERTO, 2|2027-02-28|PROGRAMADO, 3|2027-03-31|PROGRAMADO]
REV8 tras 2027-02-28T03:30Z (27-feb 23:30 BOT): [... 2|2027-02-28|PROGRAMADO ...]
REV8 tras 2027-02-28T04:05Z (28-feb 00:05 BOT): [... 2|2027-02-28|ABIERTO, 3|2027-03-31|PROGRAMADO]
```
- UTC vs local: a las 03:30Z ya es 28 en UTC pero 27 en La Paz → no abre; a las 00:05 BOT sí. Correcto.
- Fin de mes: 31-ene → 28-feb → 31-mar (se suma desde la base, sin arrastre). Correcto.
- Hoy / mañana: cubiertos por `abreElPeriodoDosEnSuFechaUnaSolaVez` y `antesDeSuFechaNoAbre` (8/8 verde).
- DST: Bolivia UTC-4 fijo; `@Scheduled(zone="America/La_Paz")` no tiene hora ambigua.
- Hallazgo preexistente R8-06: el calendario se genera con la fecha **UTC** del inicio y la apertura compara con la fecha **La Paz**.

### V5 — ¿Abrir N con N-1 impago es la regla de negocio? — BLOCKED (DECISION_REQUIRED, a Pablo)

- `docs/CasosDeUso/CU-21 …md:25,28` solo dice «al abrir el período se generan las obligaciones»; no define **cuándo** se abre ni
  qué pasa si el anterior tiene impagos. Modelo `docs/entidades/02_grupos_turnos.puml:331-338,363-364` declara `abrir()`/`cerrar()`
  sin precondiciones. `cerrar()` / `EN_GRACIA` no están implementados: los periodos abiertos se acumulan en `ABIERTO`.
- Skill `contribution-calendar` §7: «Cuando el grupo se atrasa … **Prohibido resolver esto en el código sin que esté en el
  reglamento.**» EJEC8 lo resolvió con el supuesto A2 (abre por fecha, sin mirar N-1) y lo declaró como ambigüedad. Correcto
  declararlo; **no es un PASS**.
- Observado en el stack (grupo `EN_CURSO` de la semilla de dev, tras la vuelta con hoy=2026-12-16):
  ```text
   numero |  periodo   |      obligacion       | count
        2 | ABIERTO    | CUBIERTO_POR_GARANTIA |     1
        2 | ABIERTO    | PAGADO                |     5
        3 | ABIERTO    | PENDIENTE             |     1
  ```
  El 3 se abrió con el 2 todavía `ABIERTO` y con un impago cubierto por garantía (`evidencia/v5-n-1-impago.txt`).
- Segunda pregunta abierta: el trabajo abre periodos de grupos `CONFORMADO` (sin sorteo revelado; la skill
  `rosca-group-lifecycle` §5 pone el sorteo como condición de `EN_CURSO`, y nadie escribe `EN_CURSO`/`ACTIVO` hoy).
  ¿Se cobran cuotas 2..N a un grupo que nunca sorteó? → Pablo.

### V6 — Visibilidad del trabajo — FAIL

Lo que hay: log `INFO` solo con ids (sin PII, regla 90.2.1 cumplida) y la fila de ShedLock (`locked_at` = último **disparo**,
no último **éxito**). Lo que falta según 96.7.4 / 98.5.2:
```text
2026-12-02 01:40:00.031 [scheduling-16] INFO  b.a.g.t.AperturaDePeriodosDiaria [app=grupos traza=sin-traza cu= usr=] - B-15 · periodo d9ca8448-… ABIERTO
```
- `traza=sin-traza`: la `Traza` creada en `AperturaDePeriodosDiaria.java:36` no va al MDC → sin `correlationId` (98.5.2).
- Un día con 0 aperturas no deja rastro; un fallo deja `WARN` con solo el nombre de la clase (`:41`), sin métrica ni alerta.
- Sin métrica (el patrón existe: `inversiones/.../EjecucionDeCorridas.java:122` `Counter.builder`).
- Además (preexistente, R8-09): las líneas del contenedor salen pegadas con un `%n` literal (89 en este arranque); el `grep`
  por línea del log del trabajo **falla** si no se sabe. Evidencia: `evidencia/v6-v8-trabajo-real.txt`.

### V7 — ¿Abrir el periodo 1 dentro del inicio cambia el pago de la cuota 1 o los eventos? — PASS

- Pago: `ConsultasRepositorio.java:267` acepta `PROGRAMADO|ABIERTO|EN_GRACIA` → sin cambio. Recorrido real: P5 `3/3 aportes PAGADO`,
  duplicado `esNuevo=False filas=1`, 3 asientos cuadran.
- Evento: `grupos.grupo_iniciado` no lleva el estado del periodo (`CU69IniciarGrupo.java:183-196` arma `periodoUno` con id y
  fechas); el pacto no cambia.
- Nuevo camino posible: ahora `POST /aportes/periodos/{p1}/obligaciones` es válido, así que hay **dos escritores** de la cuota 1
  (consumidor de `grupo_iniciado` y el endpoint). Ambos usan `RegistroDelCalendario` con `ON CONFLICT DO NOTHING` sobre
  `uq_obligacion_periodo_cupo (periodo_id, cupo_id) WHERE tipo='APORTE_PERIODICO' AND estado<>'ANULADO'`
  (`sql/40_reglas/restricciones.sql:2213`) y emiten solo si `nuevas` no está vacío → no hay doble cuota ni doble evento.
  Observado: P5·apertura `generar -> 200 creadas=0`. **No cubierto:** la carrera endpoint-antes-que-consumidor (el consumidor
  llegó primero en las dos corridas).
- La constante `PERIODO_AL_INICIAR = "PROGRAMADO"` de `aportes/.../CU21AbrirPrimeraCuota.java:41` quedó falsa (R8-10); no decide nada.

### V8 — Recorrido real (o el tramo del periodo 2) — PASS (contra doble del reloj, declarado)

`python3 scripts/ciclo_central_recorrido.py` contra el stack recién levantado (`evidencia/v8-recorrido.txt`):
```text
| P5·apertura | PASS | periodo 1 ABIERTO tras el inicio, sin doble; generar -> 200 creadas=0 …; invalido: periodo 2 PROGRAMADO -> 422 AP-CU21-04 |
| P5 | PASS | … 3/3 aportes PAGADO; duplicado mismo pagoId esNuevo=False filas=1; 3 asientos, cuadran=True …
| P7 | PASS | periodo 2 ABIERTO por el trabajo programado real; generar -> 200 creadas=3, otra vez creadas=0; 3/3 cuota 2 PAGADO; …
         cobrado 2.1.02 periodo 2=300.00 == esperado 300.00; invalido periodo 3 PROGRAMADO -> 422 AP-CU21-04 [CONTRA DOBLE solo del reloj]
| Cuadre | PASS | descuadrados=0; mayor 300.00 == pozo 300.00 |
| P4b·verificacion publica | FAIL | … 422 AP-DOM-01 (B2, ajeno a EJEC8)
| P6·acreditacion | BLOCKED | webhook del proveedor de desembolsos no existe (ajeno)
```
Asientos P7: 29, 30, 31 · `2.1.01 debe 100.00 / 2.1.02 haber 100.00` cada uno · `Σdebe=300.00 Σhaber=300.00`.
Quién abrió el 2: el trabajo real (`[scheduling-16] … B-15 · periodo d9ca8448-… ABIERTO` a las 01:40:00 UTC, cron por minuto
solo en el override temporal del guion). El guion sale `rc=1` por P4b (B2) y P6·acreditación, **no** por este trabajo.
Observación R8-11: el doble deja el calendario no monótono (periodo 2 `2026-12-01` < periodo 1 `2026-12-09`).

### V9 — Palabras del reporte vs evidencia — FAIL (sobre-afirmaciones menores)

| Frase del REPORTE de EJEC8 | Qué muestra la evidencia | Severidad |
|---|---|---|
| «dos réplicas a la vez abren una vez (test)» | Son dos **hilos** en una JVM sin ShedLock (`CU21AperturaDePeriodosTest.java:136-161`); prueba la precondición, no réplicas | Baja |
| H2.S1.M4 «PASS · `ArranqueTest` + contenedor + log real» | `ArranqueTest` no se tocó ni referencia el trabajo; no hay ningún test de `AperturaDePeriodosDiaria.correr()` (rama del `catch`) | Baja |
| Seguridad: «Riesgo residual: ninguno nuevo» | Transición sin rastro de auditoría (R8-01), sin timeout (R8-03), sin último éxito (R8-02) | Baja |
| «`servicios/grupos`: **VERIFIED**» | Aceptable: camino real + persistencia + log observados; el cron por omisión no se observó y está declarado | — |
| «AVANCE 15/15 — 100 %» en la 1.ª línea con P4b FAIL al lado | Correcto por fórmula; el FAIL ajeno está en la misma línea | — |
| Supuestos A1/A2/A3 «a confirmar con Pablo» | Correctamente declarados como ambigüedad (no como hecho) | — |

## Hallazgos

| ID | Sev. | Archivo:línea | Qué | Reproducción | Corrección |
|---|---|---|---|---|---|
| R8-01 | Media | `AperturaDePeriodos.java:37,60` · `CalendarioDelGrupoRepositorio.java:73,92` | La transición `PROGRAMADO→ABIERTO` (habilita cobrar) no deja rastro: ni historial ni evento outbox. `PROCESO` solo viaja en el contexto; nada lo persiste. Además, sin evento nadie genera las cuotas 2..N (sigue manual) | `grep -n "outbox\|historial" AperturaDePeriodos.java CalendarioDelGrupoRepositorio.java` → 0; el único rastro es un log INFO | Emitir `grupos.periodo_abierto` por outbox en la misma transacción del `UPDATE … RETURNING` (destraba F2.L1.M04) y/o historial de estado de periodo desde el modelo (regla 97.1) |
| R8-02 | Media | `AperturaDePeriodosDiaria.java:36-43` | Sin último éxito, sin métrica, sin alerta; la traza no entra al MDC (`traza=sin-traza`); fallo = `WARN` con solo el nombre de la clase (96.7.4, 98.5.2) | `evidencia/v6-v8-trabajo-real.txt` | `MDC.put("trazaId",…)`; `Counter`/`Timer` de vueltas, aperturas y fallos; gauge de «periodos con fecha cumplida en PROGRAMADO» con alerta |
| R8-03 | Media | `AperturaDePeriodos.java:63-66` | Bucle `while` sin tope ni timeout de transacción; el tope se quitó por el barrido `sin-umbral-literal`. Con el predicado actual termina, pero un cambio que haga que el `UPDATE` devuelva filas sin sacarlas de `PROGRAMADO` cuelga el trabajo con la transacción abierta, y `lockAtMostFor=PT10M` deja entrar a otra réplica | Mutación mal armada (`… AND TRUE OR NOT EXISTS …`): la suite colgó hasta `timeout 590` → `rc=124` (`evidencia/mutacion-mal-armada-bucle-raw.txt`) | `@Transactional(timeout=…)` o `SET LOCAL statement_timeout`; tope derivado (cantidad de `PROGRAMADO` al empezar), no literal |
| R8-04 | Media · DECISION_REQUIRED | `CalendarioDelGrupoRepositorio.java:92-99` | Abre N con N-1 `ABIERTO`/impago y en grupos `CONFORMADO` sin sorteo. No hay regla de negocio escrita | `evidencia/v5-n-1-impago.txt` | Pablo decide; luego precondición en el `UPDATE` |
| R8-05 | Baja | `AperturaDePeriodosDiaria.java:32` | Un solo disparo diario; si el servicio está caído a las 00:05, el periodo abre hasta ~24 h tarde. Sin corrida al arrancar | Estático (cron `0 5 0 * * *`) | Cron horario (idempotente) o vuelta en `ApplicationReadyEvent` |
| R8-06 | Baja · preexistente | `CU69IniciarGrupo.java:76,132` | El calendario se genera con la fecha UTC (`atOffset(UTC).toLocalDate()`) y la apertura compara con la de La Paz: entre 20:00 y 24:00 BOT un grupo con fecha de inicio hoy arranca su periodo 1 mañana | Estático; no ejercitado en runtime | `calendario.generar(dsl, grupoId, reloj.hoy())` (`Reloj.java:30-32`) |
| R8-07 | Baja | `AperturaDePeriodos.java:39,54` | Duplica la zona (`BOLIVIA`) en vez de `reloj.hoy()` | Estático | Usar `reloj.hoy()` |
| R8-08 | Baja | `AperturaDePeriodos.java:37` vs `transparencia/.../VerificarController.java:25` | El mismo UUID de proceso (`…00f5`) nombra dos procesos distintos | `grep -rn 0000000000f5 servicios/*/src/main` → 2 | Asignar un id propio |
| R8-09 | Media · preexistente (plataforma) | `plataforma/comun-web/src/main/resources/logback-spring.xml:11` | Las líneas del contenedor salen pegadas con `%n` literal (89 en un arranque); rompe el análisis por línea de cualquier log, incluido el del trabajo | `docker logs aportaya-grupos 2>&1 \| grep -c "%n"` → 89 | Dueño de plataforma: revisar el conversor `%maskPii` / el patrón |
| R8-10 | Baja | `aportes/.../CU21AbrirPrimeraCuota.java:18,41` | Comentario y constante dicen que el periodo 1 está «todavía PROGRAMADO»; ya no es cierto | Estático | Corregir en la sesión de `aportes` |
| R8-11 | Baja | `scripts/ciclo_central_recorrido.py:753-767` | El doble del reloj mueve solo la `fecha_inicio` del periodo 2 a hoy → calendario no monótono (2 antes que 1) | `evidencia/v6-v8-trabajo-real.txt` (consulta de periodos) | Doble del reloj real (cron + `Reloj.fijo`/`abrirHasta`) o desplazar todo el calendario |
| R8-12 | Baja | `docs/trabajo/2026-12-01-ejec8-apertura-periodo/REPORTE.md` | Sobre-afirmaciones de V9; sin test de `AperturaDePeriodosDiaria` | Tabla V9 | Reescribir las tres frases; test del disparador (éxito y `catch`) |

Conteo: **Bloqueante 0 · Alta 0 · Media 5** (R8-01, R8-02, R8-03, R8-04, R8-09) **· Baja 7** (R8-05, R8-06, R8-07, R8-08, R8-10, R8-11, R8-12).
De las Media, R8-04 es decisión de negocio y R8-09 es preexistente y de otro dueño.

## No cubierto

- Dos contenedores `grupos` reales compitiendo por ShedLock.
- La carrera «generar del periodo 1 antes de que el consumidor de `grupo_iniciado` procese».
- El cron por omisión (00:05 BOT) disparando de verdad; solo se vio el cron por minuto del override del ensayo.
- Grupos `ACTIVO`/`EN_CURSO` creados por el flujo (nadie escribe esos estados); solo la semilla `EN_CURSO` en el SQL directo.
- R8-06 en runtime (inicio entre 20:00 y 24:00 BOT).
- Regresión de los otros 14 servicios y CI.

## Ambigüedades para Pablo

1. (V5/R8-04) ¿Se abre el periodo N si el N-1 tiene impagos o sigue `ABIERTO`? ¿Quién lo cierra y cuándo?
2. (V5) ¿Se abren periodos 2..N de un grupo `CONFORMADO` que todavía no reveló el sorteo?
3. (A1 de EJEC8) ¿El periodo 1 se abre al iniciar aunque su `fecha_inicio` sea futura? (derivado de R-GRP-20; razonable, no escrito).

---

# Segunda vuelta — EJEC8 H5 (`54cfb980..33949ce5`)

Las evidencias de esta sección están en `evidencia/v2/`.

> **VEREDICTO SEGUNDA VUELTA: FAIL — 1 Alta (R8-13) · 1 Media nueva (R8-14) · 3 Baja nuevas.** Lo corregido de la primera vuelta
> está bien hecho y reproducido (R8-01, 02, 03, 05, 06, 07, 08, 11, 12). Pero las cuotas 2..N ahora dependen de un consumidor
> Kafka que **pierde el evento** cuando falla más de ~16 s. Con eso, R8-01 queda **A MEDIAS**: una caída corta de `aportes` deja el
> periodo abierto y sin cuotas, sin alerta ni reconciliación.

- Revisado: `claude/mvp-ejec8-apertura-periodo` @ `33949ce5` (6 commits sobre `54cfb980`), probado en un checkout desacoplado;
  esta rama sigue siendo **solo docs**.
- Stack real reconstruido desde cero con el código `33949ce5` (16/16 healthy, `nginx -> 200`; `evidencia/v2/v2-stack-arranque.txt`).
- Cambios temporales **solo para reproducir** (todos revertidos; `git status` limpio antes de volver a esta rama): mutación del
  `catch` de `ConsumidorDePeriodoAbiertoKafka.java:105-108`, el CU-21 de la bóveda vuelto a su versión de `54cfb980`, y la
  prueba `CU21Rev8CarreraTest` (fuente en `evidencia/v2/CU21Rev8CarreraTest.java.txt`). En el stack descartable:
  `REVOKE`/`GRANT INSERT ON aportes.evento_consumido` y adelantar una `fecha_inicio` (doble del reloj, como en P7).

## Gates

| Gate | Resultado | Evidencia |
|---|---|---|
| `ci_pasos.sh` (16 pasos de `boveda` + `contratos`) | **PASS** · `FALLOS: ninguno` | `v2-ci-pasos.txt` |
| Regresión `grupos` `--rerun-tasks integrationTest check` | **PASS** · `BUILD SUCCESSFUL in 3m 49s` · test 128/0 · integrationTest 349/0 · webTest 184/0 · testBarrido 2/0 | `v2-regresion-grupos-raw.txt` |
| Regresión `aportes` `--rerun-tasks integrationTest check` | **PASS** · `BUILD SUCCESSFUL in 2m 51s` · test 81/0 · integrationTest 181/0 · webTest 106/0 · testBarrido 4/0 | `v2-regresion-aportes-raw.txt` |
| Recorrido real | P5·apertura, P5, P7, Cuadre **PASS**; P4b·verificación FAIL (B2, ajeno); P6·acreditación BLOCKED (ajeno) | `v2-recorrido.txt` |

## Estado de los hallazgos de la primera vuelta

| ID | Estado | Evidencia reproducida |
|---|---|---|
| R8-01 | **A MEDIAS** | El camino feliz funciona en el recorrido real: `P7 PASS — … grupos.periodo_abierto PUBLICADO -> aportes creo 3 cuotas SIN el endpoint manual (marca de consumido=1); mismo mensaje re-entregado por Kafka -> DUPLICADO, cuotas 3, generaciones 1`. **Falla ante un fallo transitorio: ver R8-13.** |
| R8-02 | CERRADO (métricas solo `TESTED`) | Runtime: `renglones B-15 con traza=sin-traza: 0` de 18; `… traza=ba81d49d-… - B-15 · vuelta de apertura de periodos OK: 0 abierto(s)`. Las métricas no se pudieron leer en runtime: el actuator responde `401` y el stack no tiene `otel-collector`. Quedan cubiertas solo por `AperturaDePeriodosDiariaTest`, que está en la regresión verde. |
| R8-03 | CERRADO (timeout sin ejercitar) | El tope derivado (`porAbrir + 1`, `AperturaDePeriodos.java:70-76`) tiene su test en la regresión. Ningún test ejercita el `@Transactional(timeoutString=…)` (`:58,64`). |
| R8-04 | ABIERTO · DECISION_REQUIRED | Sin cambios, como corresponde (Pablo). |
| R8-05 | CERRADO (código) | `AperturaDePeriodosDiaria.java:65` cron `0 5 * * * *`. El cron por omisión no se observó; en el stack corre el override de cada minuto. |
| R8-06 / R8-07 / R8-08 | CERRADOS (código + regresión) | `calendario.generar(dsl, grupoId, reloj.hoy())`; `reloj.hoy()` en la apertura; UUID `…00b5`. No se ejercitó en runtime un inicio entre las 20:00 y las 24:00 de Bolivia. |
| R8-09 | ABIERTO (plataforma) | Se sigue viendo el `%n` literal en los logs de los contenedores. |
| R8-10 | ABIERTO (sesión de `aportes`) | Sin cambio. |
| R8-11 | CERRADO | Calendario monótono tras el doble: `1 | 2026-11-24`, `2 | 2026-12-01`, `3 | 2026-12-08` (`v2-fallo-transitorio.txt`). |
| R8-12 | CERRADO | Las frases del REPORTE están corregidas; `AperturaDePeriodosDiariaTest` cubre éxito, cero aperturas y el `catch`. |

## Preguntas de la orquestadora

**¿Qué pasa si el consumidor procesa la apertura antes de que el periodo sea visible?** — No puede pasar, y lo confirma el diseño.
El evento sale por outbox en la misma transacción del `UPDATE` (`AperturaDePeriodos.java:82`, `CU69IniciarGrupo.java:137-145`),
y el relevo publica solo lo que ya hizo commit. Además, `aportes` no lee `grupos`: el evento trae `estado`, fechas y cupos, y
`validar` rechaza lo que no esté `ABIERTO`. En el recorrido real, P7 pasó sin endpoint manual.

**¿Y si llega fuera de orden?** — Los periodos son independientes: cada evento genera solo las cuotas de su `periodoId`. Para el
periodo 1 hay tres escritores posibles (`grupo_iniciado`, `periodo_abierto` y el endpoint), y los tres pasan por
`RegistroDelCalendario` con `ON CONFLICT DO NOTHING` sobre `uq_obligacion_periodo_cupo`. En el recorrido real:
`P5·apertura … obligaciones del periodo 1=3`.

**¿El endpoint manual y el consumidor pueden duplicar cuotas en carrera?** — No. Reproducido con rol real, tres escritores a la
vez por ronda (`v2-carrera-resultado.txt`):
```text
     12 REV8 mismo-orden creadas[endpoint,consumidor,reemision]=[3, 0, 0] cuotas=3 generaciones=1
      3 REV8 mismo-orden creadas[endpoint,consumidor,reemision]=[0, 3, 0] cuotas=3 generaciones=1
```
15 de 15 rondas dejan 3 cuotas y 1 `aportes.obligaciones_generadas`, sin errores. **Se confirma lo que dice EJEC8.**
Fuera del contrato actual (cupos en orden inverso en uno de los escritores), el invariante también se mantiene (15/15:
`cuotas=3 generaciones=1`). Pero aparecen `PSQLException` en 13 de 15 rondas (ver R8-16).

**PRODUCT_BUG de 3 decimales** — Rojo→verde reproducido. Sin `ErrorDeDominio` en el `catch`, `PactoPeriodoAbiertoTest` da
`tests="2" failures="1"` con `… but was: bo.aportaya.plataforma.dominio.ErrorDeDominio: Un importe no …`; con el arreglo, la
regresión de `aportes` queda verde. Sin efecto en runtime: las dos excepciones son reintentables para el `DefaultErrorHandler`
y terminan igual (R8-13). Además, el productor no puede emitir 3 decimales
(`CalendarioDeAportesRepositorio.java:53-55`, `setScale(Dinero.ESCALA, HALF_EVEN)`). Es endurecimiento del borde, correcto pero
menor (R8-15).

**Los 5 escenarios nuevos del gherkin de CU-21** — **Corresponden a comportamiento real**: `CU21CuotaDelPeriodoTest` 5/5 verde,
contra Postgres real con `svc_aportes`. **Se escribieron para pasar el gate**: son copia literal de los `@DisplayName`. Con el
CU-21 de `54cfb980`, `verificar_criterios.py --servicio aportes` da `5 FALLAS: … prueba sin criterio en la boveda — «Dado el
periodo 2 …»` (`v2-criterios-sin-escenarios.txt`). El orden fue test → especificación. Uno de ellos promete algo que el sistema
no cumple: «sin marca de consumido **(el reintento lo vuelve a evaluar)**». El reintento existe solo 4 veces en ~16 s; después
el mensaje se descarta (R8-13). Ver R8-14.

## R8-13 — Alta — el consumidor de `grupos.periodo_abierto` pierde el evento tras ~16 s de fallos

- **Dónde:** `plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:61-64`:
  `DefaultErrorHandler(new ExponentialBackOff(1000, 2.0))` con `setMaxElapsedTime(10000)` y **sin recoverer ni DLT**. Al agotar
  el backoff registra el error y **confirma el offset**. `ConsumidorDePeriodoAbiertoKafka.java:54` depende de eso para el
  único camino automático de las cuotas 2..N.
- **Reproducción 1 (mensaje inválido, Kafka real):** se publicó un `periodo_abierto` sintético con `estado=PROGRAMADO`.
  `02:23:20 ERROR o.s.k.listener.DefaultErrorHandler … Backoff … attempts=4} exhausted for aportaya.grupos.periodo_abierto-0@0`.
  El grupo de consumo queda en `CURRENT-OFFSET 1 LOG-END-OFFSET 1 LAG 0` y la marca de consumido en `0`
  (`v2-rechazo-kafka.txt`).
- **Reproducción 2 (fallo transitorio, el caso grave):** se quitó a `svc_aportes` el `INSERT` sobre `aportes.evento_consumido`
  durante unos 80 s (02:25:28 → 02:26:49), y en ese lapso **el trabajo real abrió el periodo 3** del grupo del recorrido:
  ```text
  periodo 3 ABIERTO 02:26:04
  grupos.periodo_abierto | PUBLICADO | 1
  02:26:16.053 ERROR o.s.k.listener.DefaultErrorHandler [app=aportes traza=sin-traza …] - Backoff … attempts=4} exhausted for aportaya.grupos.perio…
  aportaya.grupos.periodo_abierto 0 5 5 0          ← lag 0: el mensaje se dio por procesado
  cuotas del periodo 3 = 0 ; 2 minutos después = 0
  ```
  Con el permiso ya restaurado, el periodo 3 sigue **`ABIERTO` y sin una sola cuota**, y nada lo detecta (`v2-fallo-transitorio.txt`).
  Cualquier caída de `aportes` o de su base de más de ~16 s mientras se abre un periodo produce lo mismo.
- **Por qué es Alta:** rompe *at-least-once* (regla 98.3.4). Es un periodo en el que nadie cobra, sin alerta ni reconciliación;
  la única salida es que alguien llame a mano al endpoint de operaciones. El gherkin nuevo de CU-21 afirma lo contrario («el
  reintento lo vuelve a evaluar»). No es Bloqueante porque no mueve dinero de más y existe esa salida manual.
- **Corrección:**
  - (a) Reintento sin tope para errores transitorios, y clasificar como no reintentables solo los de lectura y validación.
  - (b) Recoverer a DLT (`DeadLetterPublishingRecoverer`) con alerta.
  - (c) Red de seguridad independiente de Kafka: una vuelta de reconciliación «periodo `ABIERTO` sin obligaciones» que genere
    con la misma regla idempotente, más una métrica o alerta sobre ese conteo.
  - Como la configuración es de plataforma y también afecta a `grupo_iniciado`, (a) y (b) son del dueño de
    `comun-mensajeria`; (c) es de este trabajo.

## Hallazgos nuevos

| ID | Sev. | Archivo:línea | Qué | Reproducción | Corrección |
|---|---|---|---|---|---|
| R8-13 | **Alta** | `ConfiguracionMensajeria.java:61-64` · `ConsumidorDePeriodoAbiertoKafka.java:54` | Evento perdido tras ~16 s de fallos: el periodo queda `ABIERTO` sin cuotas, sin alerta | `v2-fallo-transitorio.txt`, `v2-rechazo-kafka.txt` | Ver arriba (a)(b)(c) |
| R8-14 | Media | `docs/CasosDeUso/CU-21 Cobrar el aporte del período.md:272-291` | Los 5 criterios se copiaron de los tests para pasar `verificar_criterios`. Llevan dato de prueba («Bs 500»), detalle de implementación («no se le pregunta nada a grupos») y una promesa falsa de reintento. Ningún responsable de producto los validó (regla 00.1.6) | `v2-criterios-sin-escenarios.txt` | Que Pablo los valide; reescribirlos en términos de negocio; quitar «el reintento lo vuelve a evaluar» o cumplirlo (R8-13) |
| R8-15 | Baja | `ConsumidorDePeriodoAbiertoKafka.java:105-108` | El «PRODUCT_BUG» de 3 decimales solo cambia el tipo de excepción: en runtime termina igual (reintento y descarte) y el productor no puede emitirlo | `v2-mutacion-3decimales-raw.txt` | Reclasificarlo como endurecimiento del borde; hacer que la lectura ilegible sea no reintentable y vaya a DLT |
| R8-16 | Baja | `RegistroDelCalendario` (orden de inserción) | Con dos escritores que traen los cupos en distinto orden aparecen `PSQLException` concurrentes; el invariante se mantiene. Hoy no ocurre porque los dos productores ordenan por `numero`. Sin confirmar el SQLSTATE (probable interbloqueo) | `v2-carrera-resultado.txt` | Ordenar las inserciones por `cupo_id` |
| R8-17 | Baja | Logs del error del consumidor | La línea `ERROR DefaultErrorHandler` del consumidor sale con `traza=sin-traza`: el `correlation_id` del evento se pierde justo cuando falla (regla 98.5.2) | `v2-fallo-transitorio.txt` | Poner `correlation_id` en el MDC antes de procesar y mantenerlo en el camino de error |

Conteo de la segunda vuelta: **Bloqueante 0 · Alta 1 · Media 1 · Baja 3** nuevas. Siguen abiertas de la primera vuelta: R8-04
(Pablo), R8-09 (plataforma) y R8-10 (`aportes`).

## No cubierto (segunda vuelta)

- El `@Transactional(timeoutString=…)` disparando de verdad.
- Las métricas leídas desde un colector o desde el actuator.
- El cron horario por omisión.
- Dos contenedores `grupos` reales compitiendo por ShedLock.
- Caída de Kafka o del relevo de `grupos` (el outbox retiene; no ejercitado).
- El SQLSTATE exacto de R8-16.
