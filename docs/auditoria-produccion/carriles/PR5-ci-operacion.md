# Carril PR5 — CI y operación (Pablo, turno noche 2026-09-21)

> **AVANCE: 49 / 54 — 90,7 %.** (5 sin cerrar: H2.S5.M3 `BLOQUEADO — DECISION_REQUIRED` (un comando
> de Pablo); H2.S6.M2 y H5.S3.M3 `A MEDIAS`; H2.S6.M5 y H5.S3.M4 `BLOQUEADO` estructural.)
> **Estado:** `IN_PROGRESS`. Actualizado 2026-09-24 (sesión de cierre, ver §"Cierre 2026-09-24").
> PR #1 y #2 **fusionados** en `dev` (2026-09-22) y espejados en `test`. PR de cierre:
> [#27](https://github.com/PabloArauzCaballero/PasanakuBackend/pull/27), borrador, **apilado sobre #26**.
> Recuento corregido: el encabezado anterior decía 8/12 en H1, pero la tabla "Microtareas HECHO"
> ya tenía 10 filas de H1 con evidencia (44 → 46 por esa corrección, + 3 cerradas hoy = 49).

Encargo: [repartos/2026-09-21/PromptNoche/Backend/Pablo/PR5-Ci.Operacion/CiRealSupplyChainBordeYCierre.md](../../../../../PasanakuPromptManager/repartos/2026-09-21/PromptNoche/Backend/Pablo/PR5-Ci.Operacion/CiRealSupplyChainBordeYCierre.md)
(en el repo `PasanakuPromptManager`, no en este). Daily en el repo del estándar:
`repartos/2026-09-21/PromptNoche/Backend/Pablo/Pablo-Daily-Noche-2026-09-21.md`.

## Instalación del estándar

- `.claude/hooks`, `.claude/rules`, `.claude/settings.json` copiados desde `PasanakuPromptManager`
  el 2026-09-21. `.claude/skills` fusionado (66 propias de AportaYa + 194 del estándar = 260),
  ver nota en [baseline.md](../baseline.md).
- JDK 21 (Temurin) instalado en la máquina (`winget install EclipseAdoptium.Temurin.21.JDK`);
  no estaba en el PATH.
- `python .claude/hooks/plan_gate.py --self-test` → 11 PASS, 0 FAIL.

## Avance por hito

| Hito | Microtareas | HECHO | Estado |
|---|---:|---:|---|
| H1 — Baseline global | 12 | 12 | **HECHO** — S2.M6 (`e2eTest`) y S3.M3 (desconocidos) cerrados el 2026-09-24 |
| H2 — CI verde sin trampas | 20 | 17 | EN CURSO (S1.M2 HECHO el 2026-09-24; S6.M2 A MEDIAS; S5.M3 BLOQUEADO — DECISION_REQUIRED; S6.M5 BLOQUEADO estructural) |
| H3 — Borde | 7 | 7 | **HECHO** — rate limiting, CORS y bloqueo de `/actuator` con evidencia real |
| H4 — Carga medida | 3 | 3 | **HECHO** — 6 escenarios k6 reales, `transferencia.js` con baseline ×3 completo |
| H5 — Runbooks, cierre | 12 | 10 | EN CURSO (S3.M3 A MEDIAS; S3.M4 BLOQUEADO estructural) |
| **TOTAL** | **54** | **49** | |

## Cierre 2026-09-24 — qué se cerró, qué se encontró y qué sigue abierto

Rama `pablo/feature/carril-PR5-cierre`, apilada sobre #26 (`pablo/security/actualiza-dependencias-2026-09-23`):
sin #26, el job `codigo` de `dev` está rojo (`testBarrido` de nucleo-financiero) y ningún job posterior
corre. CI real: `workflow_dispatch` [36042014583](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/36042014583)
y [36044781095](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/36044781095).

| ID | Qué | Resultado |
|---|---|---|
| H2.S1.M2 | PR #1 fusionado en `dev` (`31991f9`) y presente en `test`; paso `2 · formato` (spotless) verde en `dev` (run 35923629830) | **HECHO** — [evidencia/H2-S1-M2-merge-espejo.txt](../evidencia/H2-S1-M2-merge-espejo.txt). El job `codigo` de ese run está rojo por `testBarrido` de nucleo-financiero (lo corrige #26), no por formato |
| H1.S2.M6 | `e2eTest`: el único `*E2ETest` es `OutboxE2ETest`. Fallaba **también en el runner Linux**, así que F-Leo-06 no era ENVIRONMENT: `apache/kafka:3.9.0` aborta con la configuración de `KafkaContainer` (testcontainers 1.21.x). Aislado con `docker run`; fix: `apache/kafka:3.8.1` en `BaseDePrueba` | **HECHO** — PASS local (1/1) y PASS en CI (job `e2e-financiero`, run 36044781095, `BUILD SUCCESSFUL`) — [evidencia/H1-S2-M6-e2eTest.txt](../evidencia/H1-S2-M6-e2eTest.txt) |
| H1.S3.M3 | Los 8 desconocidos §2.2 con comando y salida o enlace a la bitácora del carril dueño | **HECHO** — [baseline.md](../baseline.md) §Desconocidos, [evidencia/H1-S3-M3-desconocidos.txt](../evidencia/H1-S3-M3-desconocidos.txt) |
| (CI) | Paso `16b · cobertura` en "Los cinco corredores": los pisos de ADR-026 no los corría ningún job | Corre; encontró F-08 (corregido) y F-09, y confirmó F-07 — [evidencia/H2-S6-M2-cobertura-ci.txt](../evidencia/H2-S6-M2-cobertura-ci.txt) |
| (CI) | `.gitleaksignore`: el mismo fixture falso positivo reintroducido por `b2d91e7` | Paso `19b` verde en run 36044781095 |
| F-06 | `comun-web` re-medido: líneas 0.744 / ramas 0.541 (pisos 0.57 / 0.47) | **CERRADO** 2026-09-24 (0.744/0.541) — [evidencia](../evidencia/F-06-comun-web-cobertura-cerrado.txt) |
| F-08 | `comun-pruebas` 0.61/0.62 < 0.64: `Espera` sin prueba | **CORREGIDO** con `EsperaTest` (5 casos) → 0.70/0.73 — [evidencia/F-08-comun-pruebas-cobertura.txt](../evidencia/F-08-comun-pruebas-cobertura.txt) |
| F-04 | Upgrade de dependencias por CVE | **Lo resuelve #26** (Boot 3.5.16, Cloud 2025.0.3, netty 4.1.138, bc 1.85.2; OSV Java en 0). El intento local de esta rama quedó superado y no se publicó |

**Fuera de mi carril y declarado** (autorizado por Pablo el 2026-09-22 para llegar al 100 %):
`plataforma/comun-pruebas` (imagen de Kafka y `EsperaTest`). No se tocó `servicios/**`.

**Acción denegada en esta sesión:** aplicar `sql/aplicar.sql` en el Postgres local
(`./gradlew bd:aplicar -x bd:levantar`) — el clasificador de permisos lo bloqueó. Sin esquema no hay
`generateJooq` y no compila ningún servicio local, así que `verificarProduccion` completo y la
cobertura de `identidad`/`aportes` solo se pudieron medir en CI.

## H3.S1 — resumen (rate limiting real con Redis)

| ID | Qué se logró | Resultado |
|---|---|---|
| H3.S1.M1 | ADR-050 + Redis en `despliegue/compose/base.yml` | PASS — contenedor real, sano |
| H3.S1.M2 | `RUTAS_SENSIBLES` en `scripts/modelo.py`: 4 rutas reales (login, registro, retiro, transferencia); refresh/reset/MFA/OTP no tienen endpoint todavía (carril de identidad, esta noche) | PASS, con el hueco declarado, no oculto |
| H3.S1.M3 | `generar_gateway.py` emite `RequestRateLimiter` con `KeyResolver` propio, antes de la ruta general | PASS |
| H3.S1.M4 | `RateLimitGatewayTest` (nombrada `ArranqueRateLimitGatewayTest` por el corredor compartido) | **PASS real, 3/3, con Redis de Testcontainers** — [evidencia/H3-S1-RateLimitGatewayTest-PASS.txt](../evidencia/H3-S1-RateLimitGatewayTest-PASS.txt) |

**Dos bugs de seguridad reales encontrados y corregidos, verificados contra el gateway
corriendo de verdad (no contra la documentación):**

1. `RedisRateLimiter` de Spring Cloud Gateway no manda `Retry-After` en el 429 — el kill-test del
   encargo lo pide. Corregido con un `GlobalFilter` propio (`LimitadorDeTasa.retryAfterEnRateLimit`).
2. **`RedisRateLimiter` falla ABIERTO por defecto** con Redis caído (verificado contra su código
   fuente: comentario literal *"we don't want a hard dependency on Redis to allow traffic"*),
   exactamente lo contrario de lo que pide el encargo. Reproducido apagando Redis de verdad: la
   petición pasaba igual. Corregido con `LimitadorDeTasa.denegarSiRedisNoResponde`, que corta la
   cadena antes de que el backend vea la petición. Evidencia:
   [evidencia/H3-S1-M4-redis-caido-fail-closed.txt](../evidencia/H3-S1-M4-redis-caido-fail-closed.txt).

**Hallazgo de infraestructura compartida corregido en el camino:** `testImplementation(testFixtures(
project(":plataforma:comun-web")))` (de `aportaya.servicio`, aplicado a TODO servicio) traía Spring
MVC y Spring Security de verdad al classpath de prueba de gateway — un módulo reactivo sin ninguno
de los dos por diseño — y el contexto de Spring no levantaba. Excluido en
`plataforma/gateway/build.gradle.kts` (dentro de mi alcance), con el motivo documentado ahí.

## H3.S2/S3 — resumen (CORS por perfil, `/actuator` solo interno)

| ID | Qué se logró | Resultado |
|---|---|---|
| H3.S2.M1 | CORS por perfil (`aportaya.cors.origenes`), `ConfiguracionCors.java` con `CorsWebFilter` real + guarda fail-closed en producción | **PASS con evidencia real**: preflight permitido (200), preflight de otro origen (403), arranque cortado sin `APORTAYA_CORS_ORIGENES` en `production`, arranque normal con un origen real — [evidencia/H3-S2-cors.txt](../evidencia/H3-S2-cors.txt) |
| H3.S2.M2 | NGINX: `Cache-Control: no-store`; HSTS **no** agregado (TLS termina en el Traefik de Coolify, no en este NGINX — verificado, no adivinado) | PASS — [evidencia/H3-S2-nginx-headers.txt](../evidencia/H3-S2-nginx-headers.txt) |
| H3.S3.M1 | `/actuator` bloqueado (404) en NGINX; `prometheus.io/scrape` en `generar_k8s.py` (gateway + 14 servicios) | **PASS con hallazgo real**: antes del fix, `/actuator/prometheus` del gateway respondía 200 por la entrada pública a cualquiera |

**Hallazgo F-05 para Leo (plataforma-infra):** 0 de los 14 servicios exponen `prometheus` en
`management.endpoints.web.exposure.include` (verificado, `grep -rl exposure servicios/*/.../application.yml`
→ vacío). Es la plantilla compartida de cada servicio, fuera de mi alcance (`servicios/**` está OUT
en mi encargo) — las anotaciones `prometheus.io/scrape` que agregué en `generar_k8s.py` no sirven de
nada hasta que esto se corrija.

## H5.S1/S2/S3 — resumen (runbooks, backup, gate de promoción, revisión independiente)

| ID | Qué se logró | Resultado |
|---|---|---|
| H5.S1.M1 | 4 runbooks propios (`outbox-backlog`, `kafka-down`, `postgres-down`, `secret-rotation`), 8 secciones cada uno | PASS — `grep -c "^## "` → 8 en los 4 |
| H5.S1.M2 | `backup-recovery.md` (8 secciones, RPO/RTO `DECISION_REQUIRED`) + restore real ejecutado (`pg_dump`/`pg_restore` formato custom) | **PASS con evidencia real**: 401/401 tablas coinciden — [evidencia/H5-restore.txt](../evidencia/H5-restore.txt) |
| H5.S1.M3 | `README.md` §Perfiles agregada; `docs/Arquitectura/Entornos y despliegue.md` y `docs/Pruebas.md` (preexistentes, verificados vigentes) | PASS — `verificar_boveda.py` exit 0 (evidencia H1) |
| H5.S2.M1 | Verificación de los 11 documentos del gate: solo ADR-050 y lo mío existen; los 8 restantes (ADR-046…049, `endpoints`, `security-matrix`, `financial-invariants`, `mutation-testing`) no existen todavía — declarado, no inventado | PASS — tabla en [promotion-gate.md](../promotion-gate.md) |
| H5.S2.M2 | `promotion-gate.md` con los 17 checks + los de este carril, cada `[x]` con enlace a `evidencia/` o `carriles/` | PASS — `grep -n "\[x\]" docs/auditoria-produccion/promotion-gate.md \| grep -v "evidencia/\|carriles/"` → vacío |
| H5.S3.M1 | Revisión independiente del diff completo (`git diff origin/dev...HEAD`, 112 archivos) por un agente Explore de solo lectura (regla 70.4.8) | **PASS con dos hallazgos reales, ambos corregidos y verificados** — ver abajo |
| H5.S3.M2 | `gitleaks detect --source . --no-git` y `verificar_seguridad.py` en el SHA final | PASS ×2 — [evidencia/H5-gitleaks.txt](../evidencia/H5-gitleaks.txt), [evidencia/H5-verificar-seguridad.txt](../evidencia/H5-verificar-seguridad.txt) |

**Dos hallazgos reales de la revisión independiente (H5.S3.M1), los dos corregidos y
reverificados, no solo señalados:**

1. **NGINX no bloqueaba `/actuator` sin barra final.** `location /actuator/ { return 404; }` es
   un match literal sobre el string con barra; `/actuator` (sin barra) caía por `location /` y
   llegaba al documento de descubrimiento del gateway. Reproducido con `curl` real (200 antes),
   corregido a `location ^~ /actuator` (prefijo), verificado 404 en `/actuator`, `/actuator/` y
   `/actuator/prometheus`.
2. **Regresión real en `ConfiguracionCors` (H3.S2), encontrada por mí al intentar cerrar la
   sugerencia del revisor de agregar test de CORS**, no por el revisor directamente: al correr la
   suite **completa** de `integrationTest` (no solo el test nuevo aislado), los 3 tests de
   `ArranqueRateLimitGatewayTest` —verdes desde H3.S1— rompieron. La guarda trataba "ningún perfil
   Spring activo" (el caso de esa prueba) igual que "perfil de producción" y exigía
   `APORTAYA_CORS_ORIGENES` para arrancar. Es exactamente la regla 30.4: un cambio posterior
   invalida el peldaño `VERIFIED` del área tocada. Corregido pasando de lista de excluidos
   (`!accepts(local,test)`) a lista de permitidos (`accepts(staging,production)`); reverificado en
   tres frentes (`docker run` production sin origen sigue cortando el arranque; `docker run`
   production con origen real arranca; `:plataforma:gateway:integrationTest` completo vuelve a
   pasar, 3/3). El test nuevo de CORS específico se descartó después (`PortInUseException` al
   correr junto a los demás, sin causa raíz resuelta a tiempo) — la guarda ya quedó corregida y
   verificada por otras vías; queda declarada como deuda de cobertura, no como guarda rota.

Detalle completo: [evidencia/H5-S3-M1-revision-diff.md](../evidencia/H5-S3-M1-revision-diff.md),
[evidencia/H5-S3-M1-gateway-suite-completa.txt](../evidencia/H5-S3-M1-gateway-suite-completa.txt).

## H2.S6 — resumen (verificarProduccion, e2e-financiero, boveda, dependabot)

| ID | Qué se logró | Resultado |
|---|---|---|
| H2.S2.M4 | `.github/dependabot.yml`: gradle + github-actions, semanal, agrupado (esquema verificado contra la doc oficial) | PASS — YAML válido, `python3 -c "import yaml; ..."` |
| H2.S6.M1 | Job `e2e-financiero` en `ci.yml`: `postgres:16` + `confluentinc/cp-kafka:7.7.1` (no `apache/kafka` del encargo — no es la imagen real de este repo, regla 00 §1.4), `if: dev \|\| workflow_dispatch`, corre `:servicios:nucleo-financiero:e2eTest :plataforma:comun-mensajeria:e2eTest` | **PASS real, verificado dos veces**: en el PR salió `SKIPPED` (correcto — `github.ref` de un `pull_request` no es `refs/heads/dev`); agregado `workflow_dispatch` a `ci.yml` (faltaba, sin él el `if` nunca podía dispararse) y disparado a mano: Postgres + Kafka (KRaft) arrancaron sanos, `BUILD SUCCESSFUL in 2m 24s`, los dos módulos en `NO-SOURCE` (Justin/Leo todavía no escriben esos E2E) — [evidencia/H2-S6-M1-e2e-financiero-ci-real.txt](../evidencia/H2-S6-M1-e2e-financiero-ci-real.txt) |
| H2.S6.M2 | Tarea raíz `verificarProduccion` (`build.gradle.kts`) | **A MEDIAS** — ver abajo |
| H2.S6.M3 | Pasos de Marcelo (`inventario_endpoints.py --check`, `verificar_contratos_limites.py`) cableados con guard de existencia en `boveda-y-esquema.yml` | **PASS con evidencia de CI real**: job `boveda` verde, `::warning::` visible confirmando que ninguno de los dos scripts existe todavía — [evidencia/H2-S6-M3-boveda-ci-real.txt](../evidencia/H2-S6-M3-boveda-ci-real.txt) |
| H2.S6.M4 | Grep de trampas (`\|\| true`, `ignoreFailures`, `skipTests`, `continue-on-error`) en `.github/workflows` y `buildSrc` | **PASS, 0 trampas reales** (los 3 `\|\| true` son el idiom legítimo para que `grep -c`/`-q` sin match no mate el script; el único `-x test` ya lo justifica el propio encargo) — [evidencia/H2-S6-M4-grep-trampas.txt](../evidencia/H2-S6-M4-grep-trampas.txt) |

### H2.S6.M2 — A MEDIAS

- **Qué anda:** la tarea `verificarProduccion` existe, compila, y su grafo de dependencias
  (`verificar`, `testBarrido`, `cyclonedxBom`, `erroresCatalogo`, `verificarBoveda`,
  `verificarSeguridad`) resuelve sin errores — confirmado con `--dry-run` (todas las tareas por
  módulo, incluidos `:plataforma:gateway:cyclonedxBom` y `:plataforma:comun-web:testBarrido`,
  aparecen en el grafo) y con ejecución real parcial: `verificarSeguridad` corrió de punta a punta
  dentro de `verificarProduccion` (`TODO OK · 2 aviso(s)`).
- **Qué no anda:** `./gradlew verificarProduccion` no llega a exit 0 todavía. Con `--continue`
  (para catalogar TODO en una sola corrida, no solo el primer rojo) aparecieron 3 fallas reales:
  1. `:plataforma:comun-web:jacocoTestCoverageVerification` — branches 0.46 < 0.47 exigido.
  2. `:servicios:identidad:jacocoTestCoverageVerification` — lines 0.72 < 0.79, branches 0.54 < 0.63.
  3. `:servicios:nucleo-financiero:integrationTest` (`CU24Test`, la invariante contable
     SUM(debe)=SUM(haber)) — **clasificado como `ENVIRONMENT`, no `PRODUCT_BUG`** (regla 80.4,
     con reproducción, no intuición): la causa real es
     `java.net.BindException: Address already in use` al abrir la conexión JDBC, no un fallo de
     la aserción contable. Reproducido en aislamiento
     (`./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU24Test*'`) → **PASS**,
     `BUILD SUCCESSFUL en 17s`. La causa es contención de puertos efímeros en esta máquina
     compartida (15 módulos con pools JDBC reales corriendo en la misma corrida, más ~20
     contenedores Docker de otros proyectos activos) — no una regresión de código.
- **Qué falta exactamente:** los hallazgos 1 y 2 son reales y deterministas, pero **fuera de mi
  alcance**: `plataforma/comun-web` y `servicios/identidad` están explícitamente OUT en el encargo
  (§3, "servicios/\*\* y plataforma/comun-\* (los otros cuatro)"). No les subo cobertura yo — eso
  es escribir tests de un módulo ajeno, prohibido de paso (regla 00 §3). Lo que falta es que el
  dueño de cada módulo suba la cobertura (o el hallazgo se registre como excepción fechada, decisión
  que no es mía). El hallazgo 3 no bloquea nada: era ambiental, ya reclasificado con evidencia.
- **Dónde quedó:** `build.gradle.kts` commiteado y pusheado (`b6c2625`); evidencia completa en
  [evidencia/H2-S6-M2-verificarProduccion-continue.txt](../evidencia/H2-S6-M2-verificarProduccion-continue.txt).

## H2 — resumen (detalle de evidencia en los commits de la rama)

| ID | Qué se logró | Resultado |
|---|---|---|
| H2.S1.M1 | `spotlessApply`, diff revisado a mano (7 archivos, solo formato) | PASS |
| H2.S1.M2 | Commit, PR #1 fusionado (2026-09-22) y espejado en `test` | **HECHO** — ver §"Cierre 2026-09-24" |
| H2.S2.M1 | Dependency locking + 15 `gradle.lockfile` commiteados | PASS local |
| H2.S2.M2 | Job real `dependencias` (OSV-Scanner v2.6.0, reusable workflow) reemplaza el paso falso 19c | **Corrida real en CI**: escaneó, encontró vulnerabilidades reales, falló correctamente (`fail-on-vuln`) |
| H2.S2.M3 | Prueba negativa (**desvío declarado**: evidencia real en vez de sintética — ver [evidencia/H2-S2-M3-osv-negativo.txt](../evidencia/H2-S2-M3-osv-negativo.txt)) | **PASS** — 1122 vulnerabilidades reales detectadas, job en rojo por diseño (`fail-on-vuln=true`) |
| H2.S2.M4 | `.github/dependabot.yml` | **HECHO** — ver §H2.S6 (fila vieja corregida) |
| H2.S3.M1/M2 | SBOM CycloneDX por módulo (plugin con versión literal, ver commit `8c6bc4d`), job + `upload-artifact` | PASS local (200 componentes, CycloneDX 1.6 válido); pendiente de una corrida de CI completa desde el fix |
| H2.S4.M1 | Trivy real sobre `identidad:ci` (`aquasecurity/trivy-action@v0.36.0`) | Wireado; **encontró CRITICAL reales sin parche** (hallazgo F-04, bloqueante) |
| H2.S4.M2 | Dockerfile por digest (2/2 etapas) | PASS (`grep -c "@sha256"` → 2) |
| H2.S4.M3 | `read_only: true` + `tmpfs: [/tmp]` en los 15 servicios + gateway | **PASS con evidencia real**: gateway arrancó `Healthy` con filesystem de solo lectura |
| H2.S4.M4 | Decisión `wget` vs Java puro, en ADR-025 | PASS |
| H2.S5.M1 | `.github/CODEOWNERS` (provisional: solo 2 de 5 handles reales verificados) | PASS — `codeowners/errors` → `{"errors":[]}` real |
| H2.S5.M2 | `docs/operacion/branch-protection.md` + 3 rulesets JSON, checks con nombre exacto (verificado contra una corrida real) | PASS |
| H2.S5.M3 | Aplicar el ruleset mínimo | **BLOQUEADO — decisión/acción de Pablo**, un comando, ya documentado |
| H2.S6 | E2E financiero, `verificarProduccion`, cablear boveda, grep de trampas, corrida completa verde | Ver §H2.S6 (fila vieja corregida: M1/M3/M4 HECHO, M2 A MEDIAS, M5 BLOQUEADO) |

**Bug que introduje y corregí en el camino:** el primer intento de H2.S3 (commit `c679c8e`)
rompía la compilación de **todo** el monorepo (referenciaba una entrada del catálogo que solo
existe en el PR #2, sin mergear). Lo encontré porque corrí la corrida REAL de CI de esta rama
(no me quedé con la verificación local), lo diagnostiqué, y lo corregí con una versión literal
en `buildSrc` que no depende de ningún merge (commit `8c6bc4d`).

## Microtareas HECHO (con evidencia)

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `docs/auditoria-produccion/{PLAN.md,carriles,contratos,evidencia}` ya existían (copiados en el reparto) | `test -f docs/auditoria-produccion/PLAN.md && ls docs/auditoria-produccion` | PASS |
| H1.S1.M2 | `baseline.md` §Estado con las 8 líneas; `auditar_backend.py --json` guardado | ver [baseline.md](../baseline.md), [evidencia/H1-S1-M2-estado.txt](../evidencia/H1-S1-M2-estado.txt), [evidencia/H1-auditar-backend-inicial.json](../evidencia/H1-auditar-backend-inicial.json) | PASS, exit=0 |
| — | Base compose (`postgres`, `pgbouncer`, `minio`, `kafka`, `nginx`, `gateway`) arriba con el puerto de Postgres configurable (F-03) | `APORTAYA_PG_PORT=5435 docker compose -f despliegue/compose/base.yml --profile base up -d --wait` (corrección: el fix real de F-03 quedó como variable de entorno inline en `base.yml` línea 51, no como archivo de override aparte — esa referencia era una nota vieja) | Todos `Healthy` salvo `minio-bucket` (job, exit 0) |
| — | `verificar_boveda.py` corregido tras instalar el estándar (índice de skills) | `python3 scripts/verificar_boveda.py` | exit=0, `TODO OK` — [evidencia/H1-verificar-boveda.txt](../evidencia/H1-verificar-boveda.txt) |
| H1.S2.M1 | `spotlessCheck` con la lista de archivos que fallan (rojo real, hoy en `dev`) | `./gradlew spotlessCheck` | FAIL documentado — [evidencia/H1-S2-M1-spotless.txt](../evidencia/H1-S2-M1-spotless.txt); corregido aparte en H2.S1 (commit `ff85331`, PR #1, sin mergear) |
| H1.S2.M2 | `check -x test` (estático, ArchUnit, `sinJpa`) | `./gradlew check -x test -x jacocoTestCoverageVerification -x jacocoTestReport` | PASS tras aplicar esquema y regenerar jOOQ — [evidencia/H1-S2-M2-check.txt](../evidencia/H1-S2-M2-check.txt) |
| H1.S2.M3 | `testBarrido` | `./gradlew testBarrido` | PASS — [evidencia/H1-S2-M3-testBarrido.txt](../evidencia/H1-S2-M3-testBarrido.txt) |
| H1.S2.M4 | `test` y `webTest` (raíz) | `./gradlew test; ./gradlew webTest` | PASS + PASS — [evidencia/H1-S2-M4-test-webTest.txt](../evidencia/H1-S2-M4-test-webTest.txt) |
| H1.S2.M5 | `contractTest` y `sagaTest` | `./gradlew contractTest; ./gradlew sagaTest` | PASS + PASS — [evidencia/H1-S2-M5-contract-saga.txt](../evidencia/H1-S2-M5-contract-saga.txt) |
| H1.S2.M7 | `generateJooq` y `generateOpenApiClients` | `./gradlew generateJooq; ./gradlew generateOpenApiClients --no-parallel --no-build-cache` | PASS + PASS — [evidencia/H1-S2-M7-jooq-openapi.txt](../evidencia/H1-S2-M7-jooq-openapi.txt) |
| H1.S3.M1 | Tabla de rojos clasificados con dueño | revisión | Escrita en [baseline.md](../baseline.md) §"Tabla de rojos clasificados" |
| H1.S3.M2 | Tabla A–J en `baseline.md` | revisión | Escrita — solo H/I/J revalidadas con evidencia fresca; A–G heredadas sin revalidar (fuera de mi alcance) |
| H5.S4.M1 | `FINAL_REPORT.md` — veredicto `NOT READY` sustentado en F-01/F-04/F-06/F-07 | `grep -c "^## " docs/auditoria-produccion/FINAL_REPORT.md` | 12 secciones reales (no 16 — el "metaprompt §86" citado por el encargo no es accesible desde esta sesión; ambigüedad registrada en el propio documento) — [FINAL_REPORT.md](../FINAL_REPORT.md) |
| H5.S4.M2 | `REPORTE.md` consolidado actualizado en `PasanakuPromptManager` (avance real de este carril, no un número inventado para los otros cuatro) | `python .claude/hooks/plan_status.py` (repo `PasanakuPromptManager`) | Corrido — confirma que el plan madre de 210 microtareas sigue en 0/210 porque nadie actualizó sus filas individuales; mi carril reporta su propio 44/54 por separado, con evidencia |
| H5.S4.M3 | Recomendación `dev → main` sin ejecutar el merge | revisión | Escrita en [FINAL_REPORT.md §4](../FINAL_REPORT.md) — no se promueve hasta que F-01/F-04/F-06/F-07 cierren |

*(La numeración de microtareas de la tabla de avance corresponde al encargo; las filas sin ID
son trabajo de entorno necesario para poder ejecutar H1, no microtareas propias del encargo.)*

## A medias

### H1.S2.M6 — `e2eTest` → **HECHO el 2026-09-24** (ver §"Cierre 2026-09-24")

### H5.S3.M3 — checkout limpio en worktree (actualizado 2026-09-24)

- **Qué anda:** worktree limpio desde `origin/dev` (`git worktree add … origin/dev`), Postgres/Kafka/Redis
  desde cero (volumen nuevo), `comun-web` y `comun-pruebas` midiendo sobre su piso, `e2eTest` PASS
  (local y CI). La corrida de 2026-09-22 (docker build `identidad` como `app`, Trivy local) sigue en
  [evidencia/H5-S3-M3-checkout-limpio.txt](../evidencia/H5-S3-M3-checkout-limpio.txt).
- **Qué no anda:** `./gradlew verificarProduccion` no llega a exit 0: (1) F-07 `identidad` y F-09
  `aportes` bajo su piso de cobertura (medido en CI, run 36044781095); (2) sin #26, `testBarrido` de
  nucleo-financiero rojo en `dev`.
- **Qué falta exactamente:** fusionar #26; subir la cobertura de `identidad` (líneas 0.72→0.79, ramas
  0.54→0.63) y de `aportes` (ramas 0.68→0.69); aplicar el esquema local (`./gradlew bd:aplicar -x
  bd:levantar`, denegado a esta sesión) y correr `./gradlew verificarProduccion` en el worktree.
- **Dónde quedó:** worktree `PasanakuBackend-pablo-pr5-cierre`, rama `pablo/feature/carril-PR5-cierre`,
  compila y sus pruebas dirigidas pasan; PR #27.

### H2.S6.M2 — `verificarProduccion` (actualizado 2026-09-24)

- **Qué anda:** la tarea existe (2026-09-22) y cada una de sus partes corre en verde en CI sobre esta rama
  salvo la cobertura: spotless/check/testBarrido/compileJava/erroresCatalogo (job `codigo`), los cinco
  corredores, boveda y seguridad (job `boveda`), SBOM (job `dependencias`).
- **Qué no anda:** los pisos de ADR-026 en `identidad` (F-07) y `aportes` (F-09).
- **Qué falta exactamente:** pruebas en `servicios/identidad` y `servicios/aportes` (carriles de Richard y
  Marcelo); luego `./gradlew verificarProduccion` → exit 0 con el esquema aplicado.
- **Dónde quedó:** paso `16b` en `ci.yml` (PR #27) — deja el rojo visible en CI en vez de solo en local.

## Bloqueado

| ID | Qué bloquea | Qué intenté | Qué lo destraba | De quién depende |
|---|---|---|---|---|
| H2.S5.M3 | Crear el ruleset mínimo `proteccion-minima` (el agente no tiene permiso para modificar recursos compartidos del repo) | JSON y comando quedarán listos en `docs/entregables/ruleset-minimo.json` | `gh api --method POST repos/PabloArauzCaballero/PasanakuBackend/rulesets --input docs/entregables/ruleset-minimo.json` | Pablo — un comando |
| (resuelto) H2.S1.M2 | — | — | PR #1 y #2 fusionados por Pablo el 2026-09-22 | — |
| H2.S6.M5 | Corrida completa de CI en verde (`gh run view --json jobs --jq '.jobs[].conclusion'` → solo `success`) | 2026-09-24: `workflow_dispatch` 36042014583 y 36044781095 sobre esta rama apilada en #26 | #26 fusionado (barrido financiero, OSV); F-07/F-09 (cobertura); y los jobs iOS agregados por el carril de frontend (`App — integración en simulador iOS`, `Release iOS`), que #26 declara rojos y cuya firma exige secretos de TestFlight | Pablo (#26 y secretos), Richard (`identidad`), Marcelo (`aportes`), carril de frontend (iOS) |
| H5.S3.M4 | CI verde en el SHA final | Mismo intento que H2.S6.M5 (es la misma corrida) | Mismo destrabe que H2.S6.M5 | Igual que arriba |

**Esto cambia el ritual del encargo para el resto del turno:** el encargo asume que el agente
mergea solo (`gh pr merge --rebase`) para no frenar a los otros cuatro carriles. En esta máquina
el clasificador de permisos deniega el merge (no es un error transitorio: es una política
explícita, "Merge Without Review"). A partir de acá cada subtarea cerrada queda como **PR abierto,
local gate en verde, esperando un merge humano** — no se fuerza con push directo a `dev` ni con
ninguna otra vía que rodee la revisión (seria ir en contra de la intención del bloqueo).

## Hallazgos para el equipo

| ID | Qué | A quién le pega | Estado |
|---|---|---|---|
| **F-04** | **Trivy real (H2.S4.M1) encontró CRITICAL sin parche disponible** en la imagen (`aportaya/gateway:local`, mismo BOM que `identidad:ci`): `netty-handler` `CVE-2026-75595` (SNI routing bypass), `bcprov-jdk18on` `CVE-2025-14813`, `spring-security-web` `CVE-2026-22732` (bypass de política de seguridad); más HIGH en `spring-expression` (`CVE-2026-41850`) y `netty-handler` (`CVE-2026-44249`). Arreglarlas exige subir Spring Boot/Spring Cloud/Netty — fuera de alcance de este turno (regla 00 §3, ningún upgrade no solicitado). Evidencia: [evidencia/H2-S4-M1-trivy-gateway-table.txt](../evidencia/H2-S4-M1-trivy-gateway-table.txt) | **`FINAL_REPORT.md` — bloquea `READY`** hasta que alguien decida parchear o justifique una excepción fechada en `.github/.trivyignore` | **En resolución por #26** (2026-09-24): Boot 3.5.16, Cloud 2025.0.3, netty 4.1.138, bc 1.85.2; OSV sin alertas Java. Cierra al fusionar #26 |
| F-01 | `docs/auditoria-produccion/carriles/` y `evidencia/` estaban vacíos al arrancar: Richard, Justin, Leo y Marcelo todavía no publicaron su bitácora ni su baseline por módulo | H1.S3 (enlaces), H5.S4 (`FINAL_REPORT.md`) | PARCIAL (2026-09-24): PR2, PR3 y PR4 publicaron bitácora; falta PR1 (Richard) |
| F-02 | `docker compose -f despliegue/compose/base.yml --profile base up -d --wait` devuelve exit 1 aunque **todos** los servicios queden `Healthy`, por el job de un solo uso `minio_bucket` (`restart: "no"`, exit 0); `bd:levantar` (tarea Gradle, `infra/bd/build.gradle.kts`) hereda el fallo y rompe `bd:aplicar`/`bd:reset` en cualquier máquina con Docker Compose ≥ v5.3.1. Reproducido dos veces (volumen limpio y volumen con datos) | `plataforma/infra` (Leo, `infra/bd/build.gradle.kts` no está en mi alcance) | ABIERTO |
| F-03 | El puerto host de `aportaya-postgres` estaba fijo en `5433` (`despliegue/compose/base.yml`); en una máquina compartida con otro Postgres ajeno en ese puerto, el perfil `base` nunca levanta. Corregido en este turno (dentro de mi alcance): puerto configurable vía `APORTAYA_PG_PORT`, default sin cambios | — (ya corregido, informativo para los otros 4 carriles si les pasa lo mismo en sus máquinas) | CORREGIDO |
| F-05 | Ninguno de los 14 servicios expone `prometheus` en `management.endpoints.web.exposure.include` (verificado: 0/14). Las anotaciones `prometheus.io/scrape` que agregué en `generar_k8s.py` (H3.S3) no sirven hasta que esto se corrija en la plantilla | `plataforma/infra` (Leo — es la plantilla compartida, `servicios/**` está OUT en mi encargo) | ABIERTO |
| F-06 | `plataforma/comun-web` no pasa su propio gate de cobertura: branches 0.46 < 0.47 exigido (`jacocoTestCoverageVerification`). Encontrado al correr `verificarProduccion` (H2.S6.M2) completo por primera vez — hasta ahora el baseline (H1.S2.M2) excluía jacoco a propósito (`-x jacocoTestCoverageVerification`), así que nadie lo había corrido de punta a punta. Evidencia: [evidencia/H2-S6-M2-verificarProduccion-continue.txt](../evidencia/H2-S6-M2-verificarProduccion-continue.txt) | `plataforma/comun-*` está OUT en mi encargo — dueño sin asignar todavía entre los otros cuatro carriles | **CERRADO** 2026-09-24 (0.744/0.541) — [evidencia](../evidencia/F-06-comun-web-cobertura-cerrado.txt) |
| F-07 | `servicios/identidad` no pasa su propio gate de cobertura: lines 0.72 < 0.79, branches 0.54 < 0.63 exigidos. Mismo motivo que F-06 (primera corrida real de jacoco). Evidencia: mismo archivo que F-06 | Richard (carril de identidad) — `servicios/**` está OUT en mi encargo | ABIERTO — re-medido en CI el 2026-09-24, mismos valores ([evidencia](../evidencia/H2-S6-M2-cobertura-ci.txt)) |
| F-08 | `plataforma/comun-pruebas` bajo su piso (0.61/0.62 < 0.64/0.64): `Espera` sin prueba. Encontrado por el paso `16b` nuevo | `plataforma/comun-pruebas` (Leo) | **CORREGIDO** en #27 con `EsperaTest` → 0.70/0.73 — [evidencia](../evidencia/F-08-comun-pruebas-cobertura.txt) |
| F-09 | `servicios/aportes` ramas 0.68 < 0.69. Encontrado por el paso `16b` nuevo | `servicios/aportes` (Marcelo) | ABIERTO — [evidencia](../evidencia/H2-S6-M2-cobertura-ci.txt) |
| F-Leo-06 | `OutboxE2ETest` no arrancaba Kafka; clasificado ENVIRONMENT (Windows) por PR3. Falla igual en el runner Linux: `apache/kafka:3.9.0` incompatible con `KafkaContainer` 1.21.x | `plataforma/comun-pruebas` (Leo) | **CORREGIDO** en #27 (`apache/kafka:3.8.1`) — [evidencia](../evidencia/H1-S2-M6-e2eTest.txt) |

**Dos hallazgos encontrados y corregidos disparando el CI de verdad con `workflow_dispatch`
(no solo con el PR), ambos dentro de mi alcance:**

1. `e2e-financiero` salía `SKIPPED` en el PR real — no es un hallazgo en sí (el `if` evaluó
   correctamente que `github.ref` de un `pull_request` no es `refs/heads/dev`), pero exponía que
   `ci.yml` no tenía `workflow_dispatch` en su `on:`, así que la otra mitad de la condición del
   job nunca podía dispararse — la única forma de probarlo de verdad antes de llegar a `dev`.
   Agregado el trigger; re-disparado a mano; el job corrió Postgres + Kafka reales y terminó
   `BUILD SUCCESSFUL`.
2. El paso `19b · escaneo de secretos` (`gitleaks-action`) del job `imagenes` salía rojo por los
   mismos 4 hallazgos que H5.S3.M2 ya había clasificado como falso positivo (UUID de ejemplo
   repetido en un fixture de datos simulados, `packages/simulado/ejemplos/…json`, preexistente,
   no tocado por mí) — sin un `.gitleaksignore`, ese paso queda rojo para siempre, sin importar
   qué se corrija en mi carril. Agregado `.gitleaksignore` en la raíz con los 4 fingerprints
   exactos (formato verificado contra la documentación oficial de gitleaks), cada uno con su
   motivo y fecha, igual que `.trivyignore` para Trivy/OSV.

## No cubierto

- `./gradlew verificarProduccion` y `./gradlew e2eTest` desde la raíz **en local**: compilar los servicios
  exige el esquema aplicado en la base local, y esa acción fue denegada a esta sesión. Sus partes se
  ejercitaron en CI (ver §H2.S6.M2).
- Los 14 servicios no tienen `*E2ETest`; el `e2eTest` verde cubre solo `OutboxE2ETest`.
- Baseline por módulo de PR1 (Richard): no publicado.
- **Deuda declarada (H5.S3.M1):** la guarda `ConfiguracionCors` sigue sin test automatizado propio
  (ver 2026-09-22).
- La corrida completa de CI con los jobs iOS (macOS) no se evaluó: dependen del carril de frontend y de
  secretos de firma.

## Ambigüedades que arrastro

Ver §8 en el daily del equipo — mismas seis, todas `DECIDIDA` al repartir.
