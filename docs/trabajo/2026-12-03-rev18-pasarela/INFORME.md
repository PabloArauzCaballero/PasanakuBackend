VEREDICTO: PASS — 0 Alta · 0 Media · 4 Baja

# Informe REV-18 — segunda pasada (EJEC-18c, cierre de R18-01)

> **AVANCE: 14 / 14 — 100 %** de las microtareas de la revisión (H1 6/6 + H2 8/8, ver [PLAN.md](./PLAN.md)).

- Fecha: 2026-12-03 · Revisora: REV-18 (no escribió el código revisado)
- Revisado: `origin/claude/mvp-ejec18-pasarela-simulada` @ `a8853ec4b` (sin modificar; ejecutado en un worktree desacoplado)
- Rama de la revisión: `claude/mvp-rev18-pasarela` · sin PR
- Peldaño: `REGRESSION_VERIFIED` para lo ejercitado (salidas en `evidencia/P2-*`); ver «No cubierto».

## Resumen
R18-01 (Media) **queda cerrado** para la navegación normal: en un entorno sin simulador el enlace no se pinta y la ruta
directa lleva a «No encontramos esta página», sin rótulo de prueba; en TEST el enlace y la pantalla aparecen. La fuente de
verdad es la existente (el propio servidor: `@Profile({"local","test"})` + modo `simulada` de aportes, sondeado con la
consulta existente `listarPagosSimuladosDelGrupo`); no hay bandera paralela en el front. El backend no cambió
(`git diff 5c6bf52c4 a8853ec4b -- servicios contratos sql` vacío) y sigue siendo la barrera real.
Logré romper la guarda con una URL fabricada (**R18-06, Baja**): no mueve dinero ni abre nada en el servidor, pero
conviene corregirla antes de desplegar a producción. R18-03 y R18-04 quedaron resueltos por texto; R18-02 y R18-05 siguen
abiertos (Baja, fuera del alcance de EJEC-18c).

## Hallazgos de la segunda pasada

### R18-06 · Baja · La guarda de la ruta se puede saltear con un `?grupo=` fabricado (inyección de ruta en la sonda)
- Dónde: `apps/backoffice/src/app/rutas/operacion/pagos-simulados/dominio/pagos-simulados.ts` — `urlDeLaSonda` interpola
  `grupoId` sin validar ni codificar (`${gateway}/qr/simulador/grupos/${grupoId}/pagos`); lo mismo `pagosSimuladosDelGrupo`
  y el POST de `crearAvisarPagosSimulados`. El `grupo` sale crudo de la query (`operacion.routes.ts`, `simuladorDisponible`).
- Qué pasa (ejecutado): con «producción» simulada (404 a todo `/qr/simulador/**`, 200 a `/grupos/backoffice/{id}` que sí
  existe en producción), navegar a `/operacion/pagos-simulados?grupo=..%2F..%2F..%2Fgrupos%2Fbackoffice%2F<id>%3Fx%3D` hace
  que el navegador normalice la sonda a `GET /api/v1/grupos/backoffice/<id>?x=/pagos` → 200 → la guarda deja pasar →
  **monta la pantalla de prueba** («Pagos simulados · AportaYa», rótulo «Entorno de prueba: pagos simulados. Nada de esto
  mueve dinero real.») y revienta con `TypeError: Cannot read properties of undefined (reading 'map')` en `periodosDe`.
  Evidencia: `evidencia/P2-ataques-sonda-e2e.txt` (test B, `sondas-desviadas=2 titulo="Pagos simulados · AportaYa"
  rotuloDePrueba=2 noEncontrada=0`), captura `evidencia/R18-06-traversal-produccion.png` (tomada antes de que termine la
  navegación; el texto de la pantalla montada está en el log, línea `REV18B-B main:`).
- Por qué Baja y no Media: exige que un ADMIN_PLATAFORMA abra una URL fabricada; el servidor sigue respondiendo 404 a todo
  `/qr/simulador/**` en producción (verificado), así que nada se acredita. El POST del botón usaría la misma interpolación
  (otro endpoint del gateway con cuerpo fijo `{periodoId, alcance, pagoIds}`), pero para llegar al botón la respuesta
  desviada tendría que traer `items` con forma de pago; no lo demostré (`DISCOVERED`).
- Corrección sugerida: validar `grupo` como UUID en la guarda y en la pantalla (si no es UUID ⇒ «no encontrada»), y/o
  `encodeURIComponent` en las tres URLs (patrón ya presente en `configuracion/dominio/cu132-parametros.ts:24`,
  `acceso/dominio/cuenta.ts:86`). Invertir el test B de `apps/backoffice/e2e/rev18b-ataques-sonda.e2e.ts` al corregir.

### R18-07 · Baja · En producción cada detalle de grupo abierto por ADMIN_PLATAFORMA deja un 404 en red y consola
- Ejecutado (test A de `rev18b-ataques-sonda.e2e.ts`, consola SIN filtro): `GET …/qr/simulador/grupos/<id>/pagos` → 404 y
  `error: Failed to load resource: the server responded with a status of 404 (Not Found)`. Es el costo de la sonda
  (fail-closed, correcto), pero contradice «consola y red sin errores nuevos» (regla 95.7.3) y el E2E visual de EJEC-18c lo
  oculta con el filtro `/40[0-9]|50[0-9]|Failed to load resource/`. También suma un 404 por vista en los logs del gateway.
- Sugerencia: declararlo explícitamente como 404 esperado (y no filtrarlo en bloque), o sondear una sola vez por sesión.
- Nota: en la primera corrida vi una segunda sonda con UUID nulo desde el detalle; **no se reprodujo** en la siguiente
  corrida con trazas (`desde /grupos/<id>` muestra una sola sonda). No se reporta.

### Arrastrados de la primera pasada
| ID | Estado en `a8853ec4b` | Evidencia |
|---|---|---|
| R18-01 Media | **Cerrado** (navegación normal); ver R18-06 para la URL fabricada | specs `ruta-del-simulador.spec.ts` 4/4, `rev18-enlace-simulador.spec.ts` 4/4 dentro de backoffice 1474/1474; visual 30/30 |
| R18-02 Baja | Abierto (CU-100 SELECT→INSERT; 409 al perdedor concurrente). Mis ataques siguen en verde: 1 fila de webhook | `integrationTest` 241/241 incluye `CU100Rev18AtaquePasarelaSimuladaTest` 3/3 |
| R18-03 Baja | Resuelto por texto: DUPLICADO ahora dice «Ya tenía un aviso (no se duplicó): su estado real está en la tabla» | captura `resultado.*` (mirada) |
| R18-04 Baja | Resuelto: el vacío explica «Si aportes se reinició…» | captura `vacio.*` (mirada) |
| R18-05 Baja | Abierto (lectura del operador sin bitácora de lectura) — código sin cambios | `git diff` vacío en `servicios/` |

### Nit (no cuenta para el veredicto)
- «No encontramos esta página» aparece dos veces (cabecera de página + título del estado vacío). Visto en las 6 capturas.

## Verificado por ejecución propia (segunda pasada)
| Qué | Resultado | Evidencia |
|---|---|---|
| Sin simulador: enlace | no se pinta con sonda 404, 500, ni sin ADMIN_PLATAFORMA (sin sondear) | `rev18-enlace-simulador.spec.ts` 4/4 (en test:front); visual `detalle-sin-simulador.*` 6/6 |
| Sin simulador: ruta directa | «No encontramos esta página», sin «Entorno de prueba» ni «simulad» (con y sin `?grupo=`) | `ruta-del-simulador.spec.ts` 4/4; visual `no-encontrada.*` 6/6 |
| Backend fuera de TEST | 5 rutas `/qr/simulador/**` → 404 en `production` aun con todos los permisos; arranque production/staging con simulador **rechazado**; production+real no arranca | `PasarelaSimuladaEnProduccionWebTest` (webTest 130/130), `ArranqueRev18ProduccionTest` 3/3 (integrationTest 241/241) — `P2-regresion-aportes.full.txt` |
| Sonda contra el **proceso real** de aportes (perfil test, HTTP real, JWT RS256 con JWKS local de la revisora, base real) | UUID nulo → **200 `{"items":[]}`**; grupo al azar → 200; sin token 401; sin ADMIN_PLATAFORMA 403; ruta inexistente 404 | `CU100Rev18SondaRealTest` 3/3 — `P2-sonda-real.txt` |
| TEST de punta a punta del acreditado | mismo camino CU-100 firmado; doble clic y lote (serie y paralelo) → una sola fila de webhook | `CU100SimularPagosDePasarelaTest` + `CU100Rev18AtaquePasarelaSimuladaTest` en integrationTest 241/241 |
| Fuente de verdad del entorno | el servidor (perfil Spring + modo de pasarela); no existe ni se agregó bandera de entorno en el backoffice (`grep -i entorno` en `apps/backoffice/src` solo textos) | lectura + specs |
| Visual 360/768/1280 × claro/oscuro | 30/30 con `--retries=0`; las 36 capturas miradas (detalle con/sin, no-encontrada, con-pagos, resultado, vacío): sin recortes, contraste correcto en oscuro, enlace solo con sonda 200 | `P2-visual-e2e.txt` |
| `yarn lint` | 10/10 tareas, EXIT=0 | `P2-yarn-lint.txt` |
| `yarn test:front` | 14/14 tareas, EXIT=0 (backoffice 1474, web 74, ui 233, simulado 434, movil 969, diseño-flutter 152, …) | `P2-yarn-test-front.full.txt` |
| Regresión aportes `--rerun-tasks` | test 97 · webTest 130 · testBarrido 4 · integrationTest 241 (235 del producto + 6 de la revisora), 0 fallas, BUILD SUCCESSFUL | `P2-regresion-aportes.full.txt` |
| `ci_pasos.sh` | 15/15 `exit=0`, «FALLOS: ninguno» | `P2-ci-pasos.txt` |

## No cubierto
- Stack completo de TEST (gateway → aportes → nucleo-financiero) con el backoffice real: no levantado. La sonda se verificó
  contra el proceso real de aportes **sin gateway**; el front, contra HTTP simulado (`page.route`), declarado.
- Cuadre del **mayor** tras el aviso simulado: no lo ejercitó la revisora (CU-100 PROCESADO concilia `webhook_pasarela`; los
  asientos los produce CU-21). Sin verificar por REV-18 — igual que en la primera pasada.
- «Producción» no puede levantarse hoy (production+simulada no arranca; production+real no tiene adaptador): el 404 se
  verificó con MockMvc en perfil `production`, no con un proceso desplegado.
- R18-06: no demostré que el POST desviado llegue a ejecutarse.
- El conteo de `test` de la primera pasada (102) difiere del actual (97) con el mismo código de backend; hipótesis no
  verificada: XML viejos de las clases `Rev18*` antes de renombrarlas. No afecta el veredicto (0 fallas en ambas).

## Desvíos
- Ejecución en worktree desacoplado de `a8853ec4b` (`/home/user/rev18b`) con los tests de la revisora copiados solo para
  correrlos; nada se commiteó ni empujó a la rama revisada.
- ENVIRONMENT (no del producto): `dart` faltaba (Flutter 3.44.8 clonado); 90 rojos de movil por clientes Dart sin generar
  → `./gradlew generateOpenApiClients` + `yarn workspace @aportaya/movil build` → 969/969. Postgres desde `mirror.gcr.io`.
  Esos pasos regeneran `clientes/dart/{cumplimiento,garantia,identidad,notificaciones,tarifas}` y ejemplos de `simulado`
  (ya anotado en la primera pasada; no son de EJEC-18).

## Decisiones y ambigüedades
- R18-06 clasificado Baja (no Media) por: entrada fabricada + servidor como barrera verificada + sin efecto de dinero. A
  confirmar con Pablo si quiere bloquearlo antes del próximo despliegue a producción del backoffice (recomendado).
- «Solo en TEST» = perfil `local` de TEST (`despliegue/TEST.md:89`); `local` de desarrollo también lo tiene. Sigue abierto
  para Pablo, como en la primera pasada.

---

VEREDICTO PRIMERA PASADA (5c6bf52c4): FAIL — 0 Alta · 1 Media · 4 Baja

# Informe REV-18 — revisión independiente de EJEC-18 (pasarela simulada: «simular recibir / cargar pagos» solo en TEST)

> **AVANCE: 6 / 6 — 100 %** de las microtareas de la revisión (ver [PLAN.md](./PLAN.md)). El FAIL es de la rama revisada, no de la revisión.

- Fecha: 2026-12-03 · Revisora: REV-18 (no escribió el código revisado)
- Revisado: `origin/claude/mvp-ejec18-pasarela-simulada` @ `5c6bf52c4` contra `origin/claude/nice-mayer-29szbv`
- Rama de la revisión: `claude/mvp-rev18-pasarela` (la rama revisada NO se modificó; sin PR)
- Pedido de Pablo: «un botón que simule recibir pagos y cargar pagos, de momento solo en este entorno (TEST)».
- Peldaño de la revisión: `REGRESSION_VERIFIED` para lo que se ejercitó (salidas en `evidencia/`); ver «No cubierto».

## Resumen en una línea
El backend está bien cerrado (no arranca en production/staging con el simulador, el aviso va firmado por el camino real
CU-100, no hay doble acreditación ni con clics simultáneos, autorización correcta), pero **el backoffice muestra el
enlace «Cargar pagos simulados» y su pantalla en cualquier entorno, producción incluida** (R18-01, Media): el pedido
decía «solo en este entorno (TEST)». Con 1 Media el veredicto es FAIL.

## Hallazgos

### R18-01 · Media · El enlace y la pantalla «Cargar pagos simulados» existen en producción (backoffice)
- Dónde: `apps/backoffice/src/app/rutas/grupos/detalle-de-grupo.ts` (`puedeSimular = sesion.puede('ADMIN_PLATAFORMA')`,
  enlace `/operacion/pagos-simulados`), `apps/backoffice/src/app/rutas/operacion/operacion.routes.ts` (ruta
  `pagos-simulados` con solo `requierePermiso('ADMIN_PLATAFORMA')`).
- Qué pasa: la condición del enlace es solo el permiso; no depende del entorno ni de que el servidor exponga
  `/qr/simulador/**`. En producción un ADMIN_PLATAFORMA ve «Cargar pagos simulados (solo entorno de prueba)» en cada
  grupo, entra a una pantalla titulada «Cargar pagos simulados» con el rótulo «Entorno de prueba: pagos simulados. Nada
  de esto mueve dinero real.» y recién ahí lee «Este entorno no tiene pasarela simulada» (la captura propia de EJEC-18
  `evidencia/backoffice/no-disponible.*` muestra exactamente esa pantalla en un entorno sin simulador).
- Contraste: la app móvil está doblemente cerrada (bandera de build `PAGOS_DE_PRUEBA`, que solo pone el APK de prueba
  `.github/workflows/apk-de-prueba.yml:114`, + 404 del servidor). El backoffice no tiene ninguna de las dos para el enlace.
- Por qué Media y no Alta: no mueve dinero ni abre una ruta (el servidor responde 404 en prod, ver «Lo que está bien»).
  Pero incumple el pedido literal y el CA 3 del propio PLAN de EJEC-18 («en producción/staging nada de esto existe …
  la app/backoffice no muestran el botón»), y pone un rótulo «Entorno de prueba» en la consola de producción.
- Evidencia (ejecutada): `apps/backoffice/src/app/rutas/grupos/rev18-enlace-simulador.spec.ts` — servidor SIN simulador,
  sesión ADMIN_PLATAFORMA → el enlace se pinta con texto «Cargar pagos simulados (solo entorno de prueba)» y href
  `/operacion/pagos-simulados?grupo=…`, con **0** pedidos a `/qr/simulador/`. `evidencia/R18-01-enlace-en-produccion.txt`
  (1/1 PASS; el spec documenta el defecto y debe invertirse cuando se corrija).
- Corrección sugerida (no aplicada): mostrar el enlace y habilitar la ruta solo si el servidor lo confirma (p. ej. el
  enlace aparece tras un `GET /qr/simulador/grupos/{id}/pagos` ≠ 404, o un `canMatch` que haga esa sonda), o con una
  bandera de build del backoffice análoga a `PAGOS_DE_PRUEBA`. Mantener el 404 del servidor como la barrera real.

### R18-02 · Baja · Doble clic SIMULTÁNEO: sin duplicado, pero el perdedor recibe 409 genérico y un lote concurrente se corta
- Dónde: `CU100RecibirWebhookPasarela.recibir` deduplica con SELECT (`porClaveDeEvento`) y luego INSERT; la unicidad la
  sostiene `uq_webhook_idem`. Pre-existente (CU-100 quedó OUT en el plan de EJEC-18), pero los botones nuevos lo exponen.
- Ejecutado: `CU100Rev18AtaquePasarelaSimuladaTest` — 5 vueltas de dos `avisarMio` en paralelo: siempre 1 fila de
  webhook y un solo PROCESADO; el otro hilo `IntegrityConstraintViolationException`. Dos lotes TODOS en paralelo: un
  lote 2×PROCESADO, el otro excepción a mitad (los pagos restantes de ese pedido no se informan). La web lo traduce a
  **409 `AP-BD-01`** (`ManejadorGlobalDeErrores.restriccionDeLaBase` → `FallaDeLaBase` `23505 → DUPLICADO`), así que no
  es 500 y la plata no se duplica; el usuario ve «No pudimos simular…» y, al releer, PROCESADO.
- Evidencia: `evidencia/M3-ataques-resumen.txt` (3/3 PASS, líneas `REV18 vuelta N` y `REV18 lote`).
- Sugerencia: en `CU100RecibirWebhookPasarela`, capturar la violación de `uq_webhook_idem` y devolver DUPLICADO
  (regla 91.6.2 «violación de unicidad capturada» en el propio caso de uso, no solo en el manejador global).

### R18-03 · Baja · Un aviso DESCARTADO se reporta como «Ya estaba confirmado (no se duplicó)»
- Dónde: `CU100SimularPagosDePasarela.avisarLote` (TODOS reenvía todo lo que no es PROCESADO) +
  `textosPagosSimulados.resultados.DUPLICADO`.
- Ejecutado: `CU100Rev18AtaquePasarelaSimuladaTest.descartadoSaleComoDuplicado` — aviso con la misma clave de evento y
  otro monto → DESCARTADO; el lote TODOS lo reenvía y devuelve `DUPLICADO`; el pago sigue `DESCARTADO`. El backoffice
  pintaría en «Resultado del último envío» «Ya estaba confirmado» para un pago **no confirmado**, mientras la tabla dice
  «Rechazado». `evidencia/R18-03-descartado.txt`.
- Por qué Baja: el botón nunca produce ese DESCARTADO por sí solo (firma con el monto de la orden); hace falta otro aviso
  previo con la misma clave. Sugerencia: no reenviar DESCARTADO en TODOS, o informar el estado real del aviso existente.

### R18-04 · Baja · Tras reiniciar `aportes` en TEST, los pagos anteriores desaparecen del simulador sin explicación
- `PasarelaSimulada` guarda las órdenes en memoria (`ConcurrentHashMap`; su Javadoc lo declara). Tras un redeploy de TEST
  `tieneOrdenSimulada` da falso: la app oculta el panel y el backoffice muestra el vacío «Este grupo no tiene pagos
  esperando…» / «Aparecen cuando alguien paga…», que no menciona el reinicio. Comportamiento cubierto por el test de
  EJEC-18 `sinOrdenEnElDoble` (en verde dentro de `integrationTest` 235/235). Sugerencia: decirlo en el texto del vacío.

### R18-05 · Baja · La lectura de pagos ajenos por el operador no deja rastro de lectura
- `listarPagosSimuladosDelGrupo` / `consultarMiPagoSimulado` leen importes atribuibles a personas y no registran
  bitácora de lectura (regla 90.2.7); el aviso sí deja auditoría (`CU100EmitirAvisoDePagoSimulado`, verificado por el test
  `duenoAvisaSuPago`). Hallazgo por lectura de código (`DISCOVERED`); solo existe en TEST con datos sintéticos.

## Lo que está bien (verificado por ejecución propia)
| Aspecto | Resultado | Evidencia |
|---|---|---|
| Arranque real con perfil `production` (modo por defecto = simulada) | el proceso NO arranca: `GuardiaDePasarelaSimulada` «fuera de los perfiles local/test» | `ArranqueRev18ProduccionTest` 3/3, `evidencia/M3-ataques-resumen.txt` |
| `staging` + `simulada` | no arranca (misma guardia) | ídem |
| `production` + `real` | no arranca (falta adaptador real); nunca con el simulador | ídem |
| Rutas en prod por HTTP | 5 rutas `/qr/simulador/**` → 404 aun con todos los permisos | `PasarelaSimuladaEnProduccionWebTest` 1/1 (`evidencia/M1-M3-resumen-tests.txt`) |
| `@Profile({"local","test"})` vs «solo TEST» | correcto: TEST corre con `PERFIL_SPRING=local` (`despliegue/TEST.md:89`) | lectura + perfil test 5/5 |
| Mismo camino que el real | el doble firma, CU-100 verifica firma y ventana, deduplica y concilia por monto+moneda | `CU100SimularPagosDePasarelaTest` en `integrationTest` 235/235 |
| Idempotencia doble clic / doble lote (serie y paralelo) | una sola fila de webhook siempre | EJEC `dosClicsNoDuplican`, `loteIdempotente`; REV-18 5 vueltas paralelas |
| Autorización | dueño 200; otro usuario 404 sin cuerpo; sin token 401; sin permiso 403; lote solo ADMIN_PLATAFORMA (PARTICIPANTE/TESORERIA/AUDITOR 403); mass-assignment 400 | `PagosSimuladosWebTest` 8/8 |
| PII | URL solo UUID; logs con referencia técnica, sin importes; `SinImportesEnLogs` | `testBarrido` 4/4 |
| Front | `yarn lint` (8 Angular/TS + movil + diseno-flutter) TODO OK; `test:front` backoffice 1467/1467, web, ui, etc. 11/11 tareas; movil 969, diseno 152 «All tests passed»; `flutter analyze` sin issues | `evidencia/M4-*.txt` |
| Regresión aportes `--rerun-tasks` | test 102 · webTest 130 · testBarrido 4 · integrationTest 235, 0 fallas (spotless: único rojo fue un archivo de la revisora, corregido: `M5-spotless.txt` exit 0) | `evidencia/M5-regresion-aportes.full.txt` |
| `ci_pasos.sh` | 15/15, «FALLOS: ninguno» | `evidencia/M5-ci-pasos.txt` |

## Evidencia (índice)
```text
evidencia/M1-arranque-produccion.full.txt   arranque production/staging (primera corrida)
evidencia/M2-dirigidos.full.txt             tests dirigidos de EJEC-18 + perfil (+ 2 rojos de la revisora: TEST_BUG, ver Desvíos)
evidencia/M1-M3-resumen-tests.txt           AvisoSimuladoWebTest 5/5 · PagosSimuladosWebTest 8/8 · PasarelaSimuladaEnProduccionWebTest 1/1
evidencia/M3-ataques-integracion.full.txt   integrationTest --tests '*Rev18*' + spotlessCheck → EXIT=0
evidencia/M3-ataques-resumen.txt            ArranqueRev18ProduccionTest 3/3 · CU100Rev18AtaquePasarelaSimuladaTest 3/3
evidencia/R18-01-enlace-en-produccion.txt   spec del enlace en entorno sin simulador 1/1
evidencia/R18-03-descartado.txt             DESCARTADO → lote DUPLICADO
evidencia/M4-yarn-lint.txt · M4-yarn-test-front.txt · M4-flutter-lint-test.txt · M4-flutter-analyze.txt
evidencia/M5-regresion-aportes.full.txt · M5-spotless.txt · M5-ci-pasos.txt
```

## No cubierto
- El efecto en el **mayor** (`nucleo-financiero`) no lo ejercitó la revisora: el aviso PROCESADO de CU-100 solo concilia
  `webhook_pasarela` y no publica outbox (lectura de código, `DISCOVERED`); los asientos los produce CU-21 (pago con
  saldo), que EJEC-18 respaldó con `CUConsumoDeAportesTest` (no re-ejecutado aquí). Cuadre del mayor: sin verificar por REV-18.
- Stack completo de TEST (gateway → aportes → grupos real) y la app/backoffice contra el backend real: no levantados;
  front verificado contra HTTP simulado y backend por MockMvc/Testcontainers.
- Prueba visual: no se re-tomaron capturas; se revisó la lógica de los 4 estados por specs (en verde).
- Caída del dependido `grupos` (pertenencia) no ejercitada por la revisora.

## Desvíos del plan
- Docker no corría: se levantó `dockerd`; `postgres:16` desde `mirror.gcr.io` re-etiquetada. `generateJooq` pide base en
  `127.0.0.1:5433`: se levantó un `postgres:16` con `sql/aplicar.sql` (contenedor `rev18-pg`, bajado al cierre).
- `yarn` 4 vía corepack con `COREPACK_NPM_REGISTRY` y `NODE_USE_ENV_PROXY=1` (repo.yarnpkg.com no resolvía). Flutter
  3.44.8 clonado; la primera corrida de movil dio 90 rojos por `.g.dart` sin generar (ENVIRONMENT: faltaba el paso CI
  f0d `yarn workspace @aportaya/movil build`); tras correrlo, 969/969.
- TEST_BUG de la revisora (no del producto): (1) propiedades del arranque pasadas como defaults de menor prioridad
  → `'url' must start with "jdbc"`; corregido a argumentos `--clave=valor`. (2) clases con contenedor nombradas `Rev18*`
  caían en el corredor `test` de 5 s → `armar() timed out`; renombradas a `CU100Rev18…`/`ArranqueRev18…` (corredor
  `integrationTest`). (3) `console.log` en el spec → `no-console`; reemplazado por aserciones. Ningún test del producto
  se tocó.

## Riesgos residuales
- R18-01 hasta que se corrija: la consola de producción ofrece una función de prueba (sin efecto, pero confunde).
- CU-100 SELECT→INSERT (R18-02) también vale para la pasarela real cuando exista: el reintento concurrente del proveedor
  recibirá 409 en vez de 200-DUPLICADO; conviene corregirlo antes de P-04.

## Decisiones y ambigüedades
- «Solo en TEST» se interpretó como: el perfil Spring de TEST es `local` (documentado), así que `@Profile({"local","test"})`
  es correcto. A confirmar con Pablo si `local` de desarrollo también debe tener los botones (hoy sí).
- Observaciones fuera de alcance (NO son de EJEC-18, existen igual en `nice-mayer`): regenerar clientes Dart cambia
  `clientes/dart/{cumplimiento,garantia,identidad,notificaciones,tarifas}`, y `yarn workspace @aportaya/simulado build`
  produce 4 ejemplos de aportes no versionados (`consultarCuotasDelPeriodo`, `consultarMiObligacion`,
  `emitirAvisoDePagoSimulado`, `listarMisObligacionesAbiertas`) y cambia `identidad/asignarRolesUsuarioInterno.json`.
  Se descartaron esos artefactos locales; quedan anotados para quien sea dueño de los generadores.

## Completado / A medias / Pendiente (de la revisión)
- Completado: H1.S1.M1–M6 (ver PLAN.md).
- A medias: ninguna.
- Pendiente: ninguna de la revisión. La corrección de R18-01..05 corresponde a la rama de ejecución (no se toca acá).
