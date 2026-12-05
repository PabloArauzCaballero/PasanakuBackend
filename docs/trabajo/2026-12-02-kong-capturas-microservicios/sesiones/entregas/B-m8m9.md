# Entrega B-m8m9 — error del borde con el contrato de la casa y comillas en compose

- Ejecutor: EJEC-B13 (nube) · Rama: `claude/kong-b-error-borde` (desde `origin/claude/kong-b-segunda-defensa`, PR #602)
- PR: #606 (draft) con base `claude/kong-b-segunda-defensa`
- **AVANCE: 2 / 2 — 100 %** de las microtareas de esta entrega. Peldaño del trabajo: TESTED/VERIFIED por área (ver tabla); no `REGRESSION_VERIFIED`: falta la CI del PR y TEST/VPS.

| ID | Microtarea | Estado | Comando del DoD | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H3.S2.M8 | Error del borde (502/503/504) con el contrato `{codigo, mensaje, trazaId}` | HECHO | `bash evidencia/H3.S2.M8-guiones/banco.sh aportaya/kong:m8` → `BANCO OK` (14 PASS); `construir_produccion.sh m8` exit 0 (85 PASS, 0 FALLA); `generar_gateway.py --verificar` exit 0; `test_generar_gateway.py` 30 OK | `evidencia/H3.S2.M8.txt` | VERIFIED (Kong 3.9.1 real + eco; sin TEST/VPS) |
| H3.S2.M9 | Comillas en los valores de entorno de `generar_compose.py` (P-F6-1) | HECHO | `python3 -I scripts/test_generar_compose.py` 7 OK; paso 6h (`generar_compose.py --coolify` + `verificar_limites_compose.py` + `git diff --exit-code`) exit 0; `docker compose config` → `IDENTIDAD_STEP_UP_V1_HASTA = "2026-12-15T00:00:00Z"` (antes `2026-12-15 00:00:00 +0000 UTC`) | `evidencia/H3.S2.M9.txt` | TESTED + `docker compose config` (sin arrancar identidad) |

## H3.S2.M8 — qué quedó

- **Códigos** (ADR-060 §13 y `.claude/skills/errores-api`): 502 `AP-BOR-01`, 503 `AP-BOR-02`, 504 `AP-BOR-03`, cuerpo
  `{codigo, mensaje, trazaId}`; `trazaId` = `X-Request-Id` de la respuesta.
- **Mecanismo**: `post-function` global generado (`ERRORES_DEL_BORDE`, `ERROR_DEL_BORDE_ENCABEZADO`/`_CUERPO` en
  `scripts/generar_gateway.py`), solo si `kong.response.get_source() ~= "service"`. `error_template_json` descartado
  (una plantilla para todo error de Kong, con el request ID de Kong): fuente en la evidencia §0.
- **Guardia de #602**: `inyectar.lua` admite ese `post-function` solo global, solo `header_filter`/`body_filter` y con
  la huella md5 del generador; 5 variantes nuevas `m8-*` en `probar_guardia.sh` → exit 4. Completa en verde.
- **Kill-test**: el mismo banco con la config de la base da 7 FALLA (cuerpos de Kong, HTML con `Accept: text/html`).
- **Archivos**: `scripts/generar_gateway.py`, `scripts/test_generar_gateway.py`, `despliegue/kong/{inyectar.lua,
  probar_guardia.sh,kong.yml,kong.test.yml,kong.desplegado.yml}`, ADR-060, `.claude/skills/errores-api/SKILL.md`,
  `evidencia/H3.S2.M8*`.

## H3.S2.M9 — qué quedó

- `scripts/generar_compose.py`: `valor_de_entorno()` emite todo valor no vacío como escalar YAML con comillas dobles
  (`json.dumps`). Los **vacíos siguen sin valor** a propósito: `CLAVE:` es «del host o sin definir» para Compose y `""`
  pisaría el default del `application.yml`. `SOLO_LOCAL` pasa de `"\"true\""` a `"true"` (misma salida).
- `scripts/test_generar_compose.py` (nuevo): tres niveles + los dos compose generados (todo valor es texto o nulo).
  Kill-test con el generador de la base: falla (datetime, True/False, números).
- `docker-compose.coolify.yml` regenerado (247 líneas, solo comillas). `despliegue/coolify/*.yml` sin cambios.

## No cubierto

- M8: Kong en TEST/VPS y la prueba de F (`H4.S3.M7-caida.py`, kyc real) no se corrieron acá; el banco es Kong 3.9.1
  real con un eco. Los demás errores propios de Kong (404 `no Route matched`, 500 de `rate-limiting` con Redis caído,
  401 del `jwt`, 429) siguen con el cuerpo de Kong (fuera del CA). Una respuesta del upstream sin línea de estado HTTP
  la reenvía nginx como HTTP/0.9: es contenido del upstream, no error del borde. La colección de humo no tiene caso 5xx.
- M9: no se arrancó identidad con el compose regenerado; la prueba es `docker compose config`.
- CI del PR #606: corrió «Bóveda, esquema, semillas y despliegue» → success. `ci.yml` (pasos 6h y 6k) **no corre** en este PR
  porque su base no es `main`/`dev`/`test`; los pasos 6h y 6k se corrieron a mano acá (evidencias M8 §1-3 y M9 §4).
  Van a correr cuando #602 se mergee o se cambie la base.

## Desvíos

- Archivos fuera de la lista de `lote-B.md`, pedidos por el orquestador para estas dos microtareas:
  `scripts/generar_compose.py` y su test nuevo, `.claude/skills/errores-api/SKILL.md` (el contrato de errores: una
  fila), y `.github/workflows/ci.yml` paso 6h (corre `test_generar_compose.py`; dos líneas).
- El contrato de errores también vive en `ErrorApi`/`ManejadorGlobalDeErrores` (`plataforma/comun-web`, no es de este
  lote): no se tocó. Los OpenAPI por servicio no declaran los `AP-BOR-*` porque no son de ningún servicio.

## Decisiones y ambigüedades

- Códigos `AP-BOR-01/02/03` (prefijo nuevo «borde»), con el patrón transversal de `AP-SES-01`/`AP-LIM-01`. A confirmar
  por Pablo / dueño de ADR-060 junto con los textos de `mensaje`.
- El 504 dice «revisá si ya quedó registrada» porque un POST colgado pudo aplicarse (los reintentos siguen siendo
  responsabilidad de la `clave_idempotencia`, regla 91.1.4).

## Al orquestador: `blocker_gate.py` frena el cierre por una microtarea AJENA (mismo caso que P-F6-4)

- El candado `Stop` señala `H9.S1.M5 [BLOQUEADO]` de `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md`. Ese archivo llegó con la
  base (`origin/claude/kong-b-segunda-defensa`); esta rama no lo toca (`git diff` vacío contra la base).
- La fila ya dice «El contrato está simulado en tres niveles (`refresco_sin_respuesta_test.dart`)», pero en un formato que el
  candado no reconoce. No es de este lote: no se editó ese plan ni se usó `PASANAKU_BLOCKER_GATE_OFF`. H3.S2.M8 y H3.S2.M9
  no tienen nada en `BLOQUEADO` ni en `EN CURSO`.
- Destraba: el dueño de `2026-12-04-corr-b-alta` declara la simulación con el formato que el candado reconoce, o el candado
  se limita a los planes que tocó la sesión.
- Causa exacta (`.claude/hooks/blocker_gate.py` l. 64-75 y 127-155): el candado busca las palabras `aceptado`, `limite` e
  `invalido`, o la marca `SIMULACION-65`. La fila de H9.S1.M5 dice «simulado en tres niveles», pero no nombra los niveles.
  Lo arregla el dueño de `2026-12-04-corr-b-alta` en su `PLAN.md` con una línea: `SIMULACION-65: aceptado|limite|invalido`.

## Integración con origin/dev (EJEC-B15, 2026-12-04)

- Merge `013eaf8b7` de `origin/dev` (#602 ronda 4 y #604). Conflictos resueltos por el orquestador: `probar_guardia.sh`
  (unión `m8-*` + `z*`/`r10-*`/`e-*`/`a-*`), `veredictos/B.md` (unión) y `docker-compose.coolify.yml` (regenerado).
- Ajuste de la guardia (commit aparte): la ronda 4 admite solo los plugins globales del generador por huella; se agregó
  `["post-function"] = "32cd91356130f01a68c5e3cb1083cd6d"` a `HUELLAS_GLOBALES` de `despliegue/kong/inyectar.lua`.
  `plugin_admitido` sigue exigiendo el código del generador por fase; nada de la ronda 4 se debilitó.
- Evidencia (`evidencia/H3.S2.M8.txt` §integración): `test_generar_gateway.py` 31 OK · `generar_gateway.py --verificar`
  exit 0 · `test_generar_compose.py` OK · `construir_produccion.sh ejecb15` exit 0, 132 PASS / 0 FALLA (incluye `m8-*`, `z*`,
  `r10-*`) · banco M8 `BANCO OK` (503 AP-BOR-02, 504 AP-BOR-03, 502 AP-BOR-01) · `generar_ddl.py`/`generar_semillas.py` sin
  diff · mutante (sin la huella) rojo en el test y en el caso `correcto` de `probar_guardia`, restaurado.
- CI de #606 sobre `1cd44ae3e`: `gh pr checks 606 --watch` exit 0; 12 pass (incluye «Bóveda, seguridad, carriles y despliegue coherentes» y «Frontend — Flutter y Angular»), 0 fail, el resto skipping por filtro de impacto/rama.
