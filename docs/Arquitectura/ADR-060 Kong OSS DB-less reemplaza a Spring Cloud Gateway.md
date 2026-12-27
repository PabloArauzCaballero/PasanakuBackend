---
tags:
  - arquitectura
  - adr
  - infraestructura
  - seguridad
titulo: "ADR-060 — Kong Gateway OSS DB-less reemplaza a Spring Cloud Gateway"
estado: aceptada
fecha: 2026-12-03
reemplaza_parcialmente: "ADR-050 (el mecanismo; la decisión de cortar por tasa con Redis se mantiene)"
---

# ADR-060 — Kong Gateway OSS DB-less reemplaza a Spring Cloud Gateway

> La entrada pública deja de ser una aplicación Spring (`plataforma/gateway`) más un NGINX
> delante: pasa a ser **Kong Gateway OSS 3.9.1 en modo DB-less**, con la configuración
> declarativa **generada** por `scripts/generar_gateway.py` y balanceo por `upstreams`/`targets`
> con healthchecks activos y pasivos.

## Contexto

- `plataforma/gateway` (Spring Cloud Gateway) enruta por prefijo (`rutas.yml`, generado desde
  `scripts/modelo.py` → `PREFIJOS` y `RUTAS_SENSIBLES`), corta por tasa con Redis (ADR-050),
  aplica CORS y responde `GET /api/v1/version`. Una sola URL por servicio (`http://<svc>:8080`):
  **no balancea** entre réplicas ni saca de rotación a la que cae.
- `despliegue/nginx/aportaya.conf` está delante del gateway **solo en la máquina de desarrollo**
  (perfil `base`). En TEST no existe: el gateway está en la red `coolify` y Traefik termina TLS
  (`docker-compose.coolify.yml`, servicio `gateway`, `networks: [interna, publica]`).
- Pablo decidió (PLAN 2026-12-02): Kong **OSS**, **DB-less**, `kong.yml` generado y validado,
  balanceo por upstreams/targets con healthchecks.

## Motivo

Spring Cloud Gateway enruta pero no balancea: cada servicio es una sola URL y una réplica caída
recibe tráfico hasta que el cliente ve un 5xx. Kong trae el balanceo (upstreams, targets,
healthchecks activos y pasivos) como configuración declarativa que se genera, igual que las rutas,
sin código propio que mantener ni base que respaldar. Pablo lo decidió el 2026-12-02 (PLAN del
trabajo `2026-12-02-kong-capturas-microservicios`, tabla «Decisiones de Pablo»).

## Decisión

1. **Versión fijada: `kong:3.9.1`** (imagen oficial `library/kong`, digest en
   `evidencia/H3.fuentes-kong-3.9.1.txt`). Toda opción usada se verificó contra el código del tag
   `3.9.1` (los `schema.lua` con que Kong valida la configuración, extraídos de la imagen y
   publicados en `https://raw.githubusercontent.com/Kong/kong/3.9.1/...`). La doc web
   (`https://docs.konghq.com/hub/kong-inc/<plugin>/configuration/`) **no resolvía desde la sesión
   que escribió esto**: queda para que el revisor la confronte.
2. **DB-less** (`KONG_DATABASE=off`, `KONG_DECLARATIVE_CONFIG`), `_format_version: "3.0"`.
   Sin base de Kong que respaldar, migrar ni proteger.
3. **Nombre y puerto de red conservados**: el contenedor de Kong se llama `gateway` en la red
   interna y escucha el proxy en `8080` (`KONG_PROXY_LISTEN`). Así los fronts
   (`APORTAYA_GATEWAY_INTERNO=http://gateway:8080`), Traefik y las apps no cambian.
4. **Ruteo**: un `service` por servicio de `PREFIJOS` (host = su `upstream`) y **una `route` por
   prefijo real**, con path regex `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` y `strip_path: false`.
   Un `request-transformer` **global** con `replace.uri: "$(uri_captures.camino)"` reescribe el
   camino: equivale a `StripPrefix=2` y conserva la semántica `/**` de Spring (`/api/v1/aportesX`
   no matchea). El *lookahead* `(?=/|$)` se probó y **Kong 3.9 lo rechaza al arrancar**
   (`look-around ... is not supported`, router ATC): por eso la captura.
5. **Autenticación en el borde**: plugin `jwt` (OIDC es Enterprise). Un consumer
   `aportaya-identidad` con un `jwt_secret` por clave del JWKS de `identidad`
   (`key` = `kid`, `algorithm: RS256`, `rsa_public_key` en PEM). Config del plugin:
   `key_claim_name: kid`, `claims_to_verify: [exp]`, `header_names: [authorization]`,
   **`uri_param_names: []`** (un JWT en la query queda en logs: regla 90.2.2), `cookie_names: []`,
   `run_on_preflight: false`. La clave pública **no se versiona** ni se escribe a mano: la imagen
   `aportaya/kong` la toma de `JWKS_URI` al arrancar y la re-sincroniza periódicamente
   (`POST /config` contra el admin **local** `127.0.0.1:8001`), así una rotación con
   `JWT_CLAVE_FIRMA_ANTERIOR` sigue validando las dos claves. Sin JWKS alcanzable, Kong arranca
   **sin credencial: toda ruta protegida da 401** (fail closed).
   Las rutas **públicas** salen del código, no de una lista: los métodos anotados `@Publico` de
   cada servicio, resueltos contra el `operationId` de su OpenAPI → `route` propia (método +
   camino exacto, `regex_priority` mayor) **sin** `jwt`. **Cada servicio vuelve a validar el JWT**
   (98.6.1): Kong es un filtro más, no la autorización.
6. **Rate limit** (ADR-050 se mantiene en el qué): plugin `rate-limiting`, `policy: redis`
   (`redis.host: aportaya-redis`), `limit_by: ip`, `second: 10`, `fault_tolerant: false`
   (Redis caído → **500**, no pasa: fail closed), `hide_client_headers: false` (manda
   `RateLimit-*` y `Retry-After`). En toda route cuyo camino cae bajo `RUTAS_SENSIBLES`
   (incluidas las públicas, p. ej. `POST /sesiones`). Global: `rate-limiting` `second: 100`,
   `policy: local`, `limit_by: ip` (equivale al `limit_req 100r/s` de NGINX; una route con su propio
   `rate-limiting` reemplaza al global, regla de precedencia de Kong). `KONG_TRUSTED_IPS` con las
   redes privadas y `KONG_REAL_IP_HEADER=X-Forwarded-For` para ver la IP real detrás de Traefik.
7. **Correlación y trazas**: `correlation-id` global con `header_name: X-Request-Id`,
   `generator: uuid`, `echo_downstream: true` (el formato que `Traza` de `comun-web` usa tal cual).
   **Antes** corre un `pre-function` global (OSS, fase access, prioridad 1000000 > 100001) que
   conserva el `X-Request-Id` del cliente **solo si es UUID o 32 hex** y en cualquier otro caso (vacío,
   largo, otros caracteres, cabecera repetida) lo borra: `correlation-id` genera entonces uno propio y
   lo manda al upstream y a la respuesta. Es el control M-03 S2 de la tanda 2 del MVP, que vivía en
   `despliegue/nginx/aportaya.conf` (`map $http_x_request_id $traza_entrante`), trasladado al borde
   nuevo (decisión del orquestador, 2026-12-03; evidencia `H3.S4.M5-x-request-id.txt`).
   `opentelemetry` global con `traces_endpoint: http://otel-collector:4318/v1/traces`,
   `KONG_TRACING_INSTRUMENTATIONS=request` y muestreo por variable.
8. **CORS**: plugin `cors` global con los orígenes por entorno (`APORTAYA_CORS_ORIGENES` en el
   generador), métodos `GET,POST,PUT,PATCH,DELETE` (+`OPTIONS`), cabeceras
   `Authorization, Content-Type, X-Request-Id`, `credentials: false`. El generador **rechaza** `*`
   o lista vacía fuera de `local`/`test` (la misma guarda que `ConfiguracionCors`).
9. **Balanceo**: un `upstream` por servicio, algoritmo **`round-robin`**. La primera versión de
   este ADR eligió `least-connections` (los servicios son JVM con latencias desparejas), pero el
   revisor del lote B lo hizo fallar en runtime: con carga concurrente y `docker stop`/`kill` real
   de una réplica, el balanceador `least-connections` de Kong 3.9.1 revienta en la fase balancer
   (`binaryheap.lua:119: attempt to compare nil with number`) y el cliente recibe **500** (5 de 8
   corridas; `evidencia/REV-B2-revisor.txt` §6.3). Con `round-robin`, la misma prueba dio 0 × 5xx
   (§6.4) y se re-verificó con la configuración versionada (`evidencia/H3.S3.M3.txt`, ronda 3).
   No se encontró un issue ni una entrada de CHANGELOG de Kong que describa el defecto (búsqueda
   del 2026-12-03 en los issues y PRs de github.com/Kong/kong y en el `CHANGELOG.md` de master,
   secciones 3.9.2 a 3.9.5; docs.konghq.com no resuelve desde la sesión de nube): el respaldo es
   la reproducción propia. Costo aceptado: `round-robin` le sigue mandando a una réplica lenta
   pero sana; los healthchecks la sacan solo si falla. Volver a `least-connections` exige repetir
   la prueba de failover con la versión de Kong nueva. `consistent-hashing` no aplica (JWT
   stateless, sin afinidad de sesión). `targets` = una por
   réplica (`<svc>:8080`, `<svc>-2:8080`…; réplicas declaradas en `modelo.py → REPLICAS_GATEWAY`).
   `healthchecks.active` `GET /actuator/health/readiness` (healthy cada 5 s / 2 éxitos;
   unhealthy cada 2 s / 2 fallos http, 2 tcp, 2 timeouts) y `healthchecks.passive`
   (unhealthy con **1** fallo tcp —medido: con 3, tras un `docker stop` un cliente vio un 500—, 3 timeouts o 3 respuestas 500/502/503/504).
   `retries: 2` en el service (equivale a `proxy_next_upstream` de NGINX).
   **Corrección (2026-12-25): el balanceador es solo para los servicios con más de una réplica**, hoy `aportes` en
   desarrollo. Con una sola (TEST, producción y el resto) el service apunta directo al contenedor, con `retries: 0` y sin
   healthchecks: no hay otra a la que mandar el pedido, y al volver de un reinicio se la ve en segundos. Con réplicas, un 5xx que contesta el servicio ya no
   cuenta (`http_failures: 0`): lo saca no poder conectar, colgarse o fallar su control de salud. Lo que protege de un
   servicio colgado es el tiempo límite: 3 s para conectar y 15 para contestar.
10. **`GET /api/v1/version`**: route propia con `request-termination` (200, el mismo cuerpo).
11. **AMB-3 — NGINX de borde**: se **retira**. Verificado leyendo `aportaya.conf`: no termina TLS
    (escucha 80 sin `ssl_*`; el TLS lo termina Traefik en TEST) ni sirve estáticos. Todo lo que
    hace tiene equivalente en Kong (tabla N-xx) salvo `limit_conn`, que se descarta (ver tabla).
    Localmente Kong publica `80:8080`.
12. **Una config por perfil** (H3.S2.M6): `kong.yml` (máquina de desarrollo), `kong.test.yml`
    (TEST, `aportaya/kong:test`) y `kong.desplegado.yml` (producción). La pasarela simulada de
    aportes (`/qr/simulador/**`, CU-100, solo perfiles `local`/`test`) tiene routes propias en las dos
    primeras; en producción **ninguna route la reenvía** y una route sin service con
    `request-termination` 404 y prioridad 400 la corta en el borde, porque el prefijo `/qr` la
    alcanzaría y el router no admite look-around. El test del generador falla si producción reenvía
    algún camino del simulador.
    - **Bloqueo endurecido** (ronda 5): la route de bloqueo es insensible a mayúsculas (`(?i)`, puesto
      después de `~/` porque Kong exige que el regex empiece así) y admite `%2F`/`%2f` en lugar de cada
      `/` y cualquier carácter no alfanumérico después del nombre (`simulador%2F…`, `simulador;x`,
      `simulador.json`). `%73` y demás no reservados los decodifica Kong antes de rutear; un segundo
      path corta la doble codificación (`%25` en el segmento siguiente a `/qr`). Probado contra Kong
      3.9.1 real: 23 de 23 variantes → 404 sin llegar a ningún upstream, y `/qr/ordenes` sigue en aportes.
    - **Ronda 6 (REV-B5)**: (a) cada route que corta con 404 lleva su propio `request-transformer` **vacío**,
      que reemplaza al global para esa route: el global reescribe el URI a `camino` antes que
      `request-termination`, y con `%2f` pegado a `/api/v1` `camino` no empieza con `/` → Kong daba **500**.
      (b) En producción, una route de prioridad 410 corta con 404 todo path bajo `/api/v1` que traiga
      `%2F`, `%5C`, `\`, `;` o `%3B`: Kong no resuelve `..;` ni `..%2F`, así que un bloqueo anclado a
      `qr/simulador` no veía `/qr/x%2F..%2Fsimulador` (llegaba a aportes). `%5C` lo decodifica Kong a `\`
      antes de rutear (observado), por eso van los dos. Spring los rechaza igual (`StrictHttpFirewall`):
      ninguna petición legítima los usa. Probado contra Kong 3.9.1 real: 38 de 38 variantes → 404 y 0 × 5xx
      en los tres artefactos.
    - **Cumplimiento por intención**: el texto `/qr/simulador` aparece en `kong.desplegado.yml` **solo**
      en esa route de bloqueo, que no tiene service y nunca reenvía. Se acepta así (decisión del
      orquestador, ronda 5): el criterio «producción sin rutas del simulador» se lee como «ninguna route
      de producción reenvía el simulador», no como ausencia literal del texto. Eliminar el texto exigiría
      cortar el prefijo `/qr` entero o un mecanismo fuera del router.
    - **Falla cerrado**: el `ARG CONFIG` por defecto del `Dockerfile` de Kong es `kong.desplegado.yml`.
      TEST y la máquina de desarrollo construyen con el suyo de forma explícita (`compose/base.yml`,
      `construir_imagenes.sh`, `reconstruir-si-cambio.sh`, el compose de Coolify). La imagen de
      producción (`aportaya/kong:<versión>`, la que nombra el manifiesto de `generar_k8s.py`) la construye
      `despliegue/kong/construir_produccion.sh`, que además compara la config de adentro con
      `kong.desplegado.yml` y borra la etiqueta si no coincide; la CI lo corre en el paso 6k.
      `test_ningun_despliegue_de_produccion_construye_kong_con_el_simulador` falla si algún
      `docker build` del repo arma una etiqueta que no sea `:test`/`:local` con otro artefacto, o si
      TEST/local construyen sin su `CONFIG` explícita.
    - **Guardia de arranque (H3.S2.M6, ronda 8)**: lo de arriba es estático y siempre queda otra forma de
      construir (un `Makefile`, un compose con `build.args`, `bake`, `-f -`, una variable). Por eso la
      guardia que decide vive en el **arranque** de la imagen: `inyectar.lua`, antes de todo, se niega a
      seguir (exit 4, `arrancar.sh` sale y Kong nunca escucha) si `APORTAYA_ENTORNO` no es exactamente
      `local` o `test` y la config que va a servir **alcanza** la pasarela simulada. «Alcanza» es: (a) fuera
      de las routes terminadoras (`request-termination` activo, sin `trigger`, estado ≥ 400, solo paths
      regex y sin otros atributos) alguna cadena de la config contiene `simul`; o (b) alguna route no
      terminadora calza una sonda `/api/v1/qr/simulador/…` (10 sondas, incluidas mayúsculas, `//` y `%2F`)
      sin que la tape una terminadora con `regex_priority` estrictamente mayor, o la calza siendo de prefijo
      plano o con `methods`/`hosts`/`headers` (que en Kong le ganan a la terminadora). **Sin la variable, o
      vacía, el entorno es `produccion`**. Todo lo que levanta Kong declara `APORTAYA_ENTORNO` explícito
      (`compose/base.yml` → `local`, Coolify → `${PERFIL_SPRING}`, los bancos de evidencia). La prueba de
      tres niveles es `despliegue/kong/probar_guardia.sh <imagen>`, y `construir_produccion.sh` la corre
      sobre la imagen que construye (CI, paso 6k).
13. **Error del borde con el contrato de la casa** (H3.S2.M8; decisión de Pablo, 2026-12-04: «contrato de la
    casa»). Los 502, 503 y 504 que **genera Kong** (upstream que responde inválido, sin réplicas sanas o apagado,
    colgado más allá de `read_timeout` × `retries`) salen con la forma de `ErrorApi` de `comun-web`
    (`{codigo, mensaje, trazaId}`, `Content-Type: application/json; charset=utf-8`, sin `detalle` ni texto de Kong).
    El `trazaId` es el `X-Request-Id` de la respuesta (el del cliente si pasó el `pre-function` de la decisión 7, o el
    UUID de `correlation-id`). Códigos **estables**, transversales como `AP-SES-01`/`AP-LIM-01` (no son de un CU):

    | HTTP | Código | Cuándo | Mensaje |
    |---|---|---|---|
    | 502 | `AP-BOR-01` | El upstream respondió algo que no es HTTP válido | «No pudimos completar tu pedido por un problema de comunicación. Volvé a intentar en unos minutos.» |
    | 503 | `AP-BOR-02` | Sin réplicas sanas (`failure to get a peer from the ring-balancer`) o upstream apagado | «Este servicio no está disponible en este momento. Volvé a intentar en unos minutos.» |
    | 504 | `AP-BOR-03` | El upstream no respondió a tiempo | «El servicio tardó demasiado en responder. Antes de repetir la operación, revisá si ya quedó registrada.» |

    - **Mecanismo**: `post-function` global (OSS, `PRIORITY -1000`, corre después de `correlation-id`) en
      `header_filter` y `body_filter`; actúa solo si `kong.response.get_source()` no es `service`. Un 5xx que manda el
      **propio servicio** (p. ej. `503 AP-BD-06`) pasa intacto. El código sale de `scripts/generar_gateway.py`
      (`ERRORES_DEL_BORDE`) y la guardia de `inyectar.lua` admite ese `post-function` **solo global, solo en esas dos
      fases y con la huella md5 del código del generador** (cualquier otro `post-function` sigue sin arrancar fuera de
      `local`/`test`; casos `m8-*` de `probar_guardia.sh`).
    - **Descartado `error_template_json`** (`KONG_ERROR_TEMPLATE_JSON`): en 3.9.1 es **una** plantilla para todo error
      de Kong (400, 404, 500, 502…) con hasta dos `%s`, el mensaje de Kong y **su** request ID, no el `X-Request-Id`
      (`kong.conf.default` l. 237-244 y `kong/tools/http.lua` `get_error_template`, `kong/error_handlers.lua`,
      `https://raw.githubusercontent.com/Kong/kong/3.9.1/...`, iguales byte a byte a la imagen). No puede dar un código
      por estado ni el `trazaId` de la casa. `exit-transformer` es Enterprise.
    - **Fuera de alcance**: los demás errores propios de Kong (404 `no Route matched`, 500 de `rate-limiting` con Redis
      caído, 401 del `jwt`, 429) siguen con el cuerpo de Kong. Evidencia: `evidencia/H3.S2.M8.txt`.

## Tabla de equivalencias (sin huecos)

### Rutas de `plataforma/gateway/src/main/resources/rutas.yml`

| ID | Route SCG | Predicado | Filtros | Equivalente en Kong |
|---|---|---|---|---|
| R-01 | `identidad-sensible-cuenta` | `/api/v1/cuenta/**` | StripPrefix=2, RequestRateLimiter | service `identidad` → upstream `identidad.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` con `rate-limiting` (redis) |
| R-02 | `identidad-sensible-sesiones` | `/api/v1/sesiones/**` | StripPrefix=2, RequestRateLimiter | service `identidad` → upstream `identidad.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` con `rate-limiting` (redis) |
| R-03 | `identidad-sensible-usuarios` | `/api/v1/usuarios/**` | StripPrefix=2, RequestRateLimiter | service `identidad` → upstream `identidad.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` con `rate-limiting` (redis) |
| R-04 | `nucleo_financiero-sensible-billetera-retiros` | `/api/v1/billetera/retiros/**` | StripPrefix=2, RequestRateLimiter | service `nucleo-financiero` → upstream `nucleo-financiero.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` con `rate-limiting` (redis) |
| R-05 | `nucleo_financiero-sensible-billetera-transferencias` | `/api/v1/billetera/transferencias/**` | StripPrefix=2, RequestRateLimiter | service `nucleo-financiero` → upstream `nucleo-financiero.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` con `rate-limiting` (redis) |
| R-06 | `aportes` | `/api/v1/aportes/**, /api/v1/conciliacion/**, /api/v1/pagos/**, /api/v1/qr/**` | StripPrefix=2 | service `aportes` → upstream `aportes.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-07 | `auditoria` | `/api/v1/auditoria/**, /api/v1/indicadores/**, /api/v1/reportes/**` | StripPrefix=2 | service `auditoria` → upstream `auditoria.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-08 | `cumplimiento` | `/api/v1/cumplimiento/**, /api/v1/licencia/**, /api/v1/reclamos/**, /api/v1/uif/**` | StripPrefix=2 | service `cumplimiento` → upstream `cumplimiento.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-09 | `entregas` | `/api/v1/cuentas-bancarias/**, /api/v1/desembolsos/**, /api/v1/entregas/**` | StripPrefix=2 | service `entregas` → upstream `entregas.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-10 | `erp` | `/api/v1/erp/**` | StripPrefix=2 | service `erp` → upstream `erp.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-11 | `garantia` | `/api/v1/cobranza/**, /api/v1/garantia/**, /api/v1/incumplimientos/**` | StripPrefix=2 | service `garantia` → upstream `garantia.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-12 | `grupos` | `/api/v1/acuerdos/**, /api/v1/grupos/**, /api/v1/turnos/**` | StripPrefix=2 | service `grupos` → upstream `grupos.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-13 | `identidad` | `/api/v1/cuenta/**, /api/v1/cuentas-servicio/**, /api/v1/identidad/**, /api/v1/permisos/**, /api/v1/roles/**, /api/v1/sesion/**, /api/v1/sesiones/**, /api/v1/usuarios/**, /api/v1/usuarios-internos/**` | StripPrefix=2 | service `identidad` → upstream `identidad.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-14 | `inversiones` | `/api/v1/inversiones/**` | StripPrefix=2 | service `inversiones` → upstream `inversiones.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-15 | `notificaciones` | `/api/v1/notificaciones/**` | StripPrefix=2 | service `notificaciones` → upstream `notificaciones.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-16 | `nucleo_financiero` | `/api/v1/billetera/**, /api/v1/contabilidad/**, /api/v1/custodia/**, /api/v1/puntos-atencion/**, /api/v1/recargas-de-prueba/**` | StripPrefix=2 | service `nucleo-financiero` → upstream `nucleo-financiero.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-17 | `organizador` | `/api/v1/automatizacion/**, /api/v1/organizadores/**` | StripPrefix=2 | service `organizador` → upstream `organizador.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-18 | `publicidad` | `/api/v1/anunciantes/**, /api/v1/campanas/**, /api/v1/publicidad/**` | StripPrefix=2 | service `publicidad` → upstream `publicidad.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-19 | `tarifas` | `/api/v1/comisiones/**, /api/v1/facturas/**, /api/v1/tarifas/**` | StripPrefix=2 | service `tarifas` → upstream `tarifas.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |
| R-20 | `transparencia` | `/api/v1/publico/**, /api/v1/reputacion/**, /api/v1/verificar/**` | StripPrefix=2 | service `transparencia` → upstream `transparencia.upstream`; una route por prefijo `~/api/v1(?<camino>/<prefijo>(?:/.*)?)$` |

### Claves de `application*.yml`

| ID | Clave | Valor | Equivalente en Kong / decisión |
|---|---|---|---|
| A-01 | `spring.application.name` | gateway | Nombre de red `gateway` (decisión 3) |
| A-02 | `spring.autoconfigure.exclude` | 2 clases de Spring Security | No aplica: Kong no tiene usuarios ni imprime claves al arrancar. Admin API solo en `127.0.0.1` |
| A-03 | `spring.config.import` | `classpath:rutas.yml` | `KONG_DECLARATIVE_CONFIG` → `kong.yml` generado |
| A-04 | `spring.cloud.gateway.httpclient.connect-timeout` | 3000 | `service.connect_timeout: 3000` |
| A-05 | `spring.cloud.gateway.httpclient.response-timeout` | 15s | `service.read_timeout: 15000` y `write_timeout: 15000` |
| A-06 | `spring.cloud.gateway.httpclient.pool.type` | ELASTIC | Pool de keepalive de NGINX de Kong (`upstream_keepalive_pool_size` por defecto) |
| A-07 | `spring.cloud.gateway.httpclient.pool.max-idle-time` | 15s | `KONG_UPSTREAM_KEEPALIVE_IDLE_TIMEOUT=15` |
| A-08 | `spring.cloud.gateway.httpclient.pool.max-life-time` | 60s | `KONG_UPSTREAM_KEEPALIVE_MAX_REQUESTS` por defecto; sin equivalente por tiempo — **descartado**: el recambio de conexiones lo hace el healthcheck y el reinicio del target |
| A-09 | `…server.webflux.httpclient.connect-timeout` | 3000 | igual que A-04 |
| A-10 | `…server.webflux.httpclient.response-timeout` | 15s | igual que A-05 |
| A-11 | `…server.webflux.default-filters` | `DedupeResponseHeader=Access-Control-Allow-Origin` | El plugin `cors` es la única fuente de `Access-Control-*`; los servicios no emiten CORS. Verificado en H3.S2.M5 |
| A-12 | `spring.data.redis.timeout` | 1s | `rate-limiting.redis.timeout: 1000` |
| A-13 | `spring.data.redis.connect-timeout` | 1s | incluido en `redis.timeout` (Kong usa un único timeout para connect/send/read) |
| A-14 | `server.port` | 8080 | `KONG_PROXY_LISTEN=0.0.0.0:8080` (decisión 3) |
| A-15 | `server.forward-headers-strategy` | framework | `KONG_TRUSTED_IPS` + `KONG_REAL_IP_HEADER=X-Forwarded-For` |
| A-16 | `server.shutdown` | graceful | Kong termina con `SIGQUIT` (graceful) — `stop_signal: SIGQUIT` en compose |
| A-17 | `management.endpoint.health.probes.enabled` | true | `KONG_STATUS_LISTEN=0.0.0.0:8100` + `kong health` en el healthcheck del contenedor |
| A-18 | `management.endpoints.web.exposure.include` | health,info | Status API solo en red interna; Admin API solo `127.0.0.1:8001` |
| A-19 | `aportaya.cors.origenes` (local) | `http://localhost:4200` | `cors.origins` del entorno `local` |
| A-20 | `aportaya.cors.origenes` (test) | `http://localhost:4200` | `cors.origins` del entorno `test` |
| A-21 | `aportaya.cors.origenes` (staging) | `${APORTAYA_CORS_ORIGENES:}` | `--cors-origenes` del generador; vacío o `*` → el generador falla (decisión 8) |
| A-22 | `aportaya.cors.origenes` (production) | `${APORTAYA_CORS_ORIGENES:}` | igual que A-21 |

### Código Java de `plataforma/gateway`

| ID | Pieza | Qué hace | Equivalente en Kong / decisión |
|---|---|---|---|
| J-01 | `Aplicacion` | Arranca el gateway | Imagen `aportaya/kong` (FROM `kong:3.9.1`) |
| J-02 | `ConfiguracionCors.corsWebFilter` | Orígenes, métodos y cabeceras | plugin `cors` (decisión 8) |
| J-03 | `ConfiguracionCors` guarda de producción | Sin orígenes o `*` en staging/production → no arranca | El generador aborta (decisión 8) |
| J-04 | `LimitadorDeTasa.ipYUsuarioKeyResolver` | Clave IP + hash de `Authorization` | `limit_by: ip`. **Cambio declarado**: dos usuarios detrás del mismo NAT comparten balde. Las rutas sensibles son login/registro (sin token) y retiro/transferencia (con 10/s alcanza a un NAT) |
| J-05 | `LimitadorDeTasa.FiltroDeReintento` | `Retry-After` en 429 | Nativo de `rate-limiting` (`handler.lua`, `Retry-After`) |
| J-06 | `LimitadorDeTasa.FiltroDeCierreFalloDeRedis` | Redis caído → 503 | `fault_tolerant: false` → **500** (cambio de código declarado; sigue siendo fail closed) |
| J-07 | `Version.rutaDeVersion` | `GET /api/v1/version` | route + `request-termination` (decisión 10) |

### NGINX de borde (`despliegue/nginx/aportaya.conf`) — AMB-3

| ID | Directiva | Equivalente en Kong / decisión |
|---|---|---|
| N-01 | `listen 80` | `ports: "80:8080"` del contenedor `gateway` (Kong) en local |
| N-02 | `server_tokens off` | `KONG_HEADERS=off` (sin `Server`/`Via`/`X-Kong-*` hacia el cliente) |
| N-03 | `X-Content-Type-Options nosniff` | `response-transformer` global `add.headers` |
| N-04 | `X-Frame-Options DENY` | `response-transformer` global `add.headers` |
| N-05 | `Referrer-Policy no-referrer` | `response-transformer` global `add.headers` |
| N-06 | `Cache-Control no-store` | `response-transformer` global `add.headers` |
| N-07 | `client_max_body_size 12m` | `KONG_NGINX_HTTP_CLIENT_MAX_BODY_SIZE=12m` (`kong.conf.default` l. 1113) |
| N-08 | `location = /nginx-vivo` | Status API `GET /status` en `8100` (no sale por el proxy) |
| N-09 | `location ^~ /actuator → 404` | Sin route fuera de `/api/v1/**`: Kong devuelve 404 |
| N-10 | `limit_req 100r/s burst=50` | `rate-limiting` global `second: 100` (decisión 6) |
| N-11 | `limit_conn 50` | **Descartado**: Kong OSS no trae límite de conexiones concurrentes por IP; queda el límite por tasa y el de Traefik |
| N-12 | `X-Request-Id $traza_entrante` (tanda 2: el del cliente solo si es UUID o 32 hex, si no `$request_id`) | `pre-function` + `correlation-id` (decisión 7): misma semántica, probada contra Kong real en tres niveles |
| N-13 | `X-Real-IP`, `X-Forwarded-*` | Nativos de Kong (`X-Real-IP`, `X-Forwarded-For/Proto/Host/Port/Path`) |
| N-14 | buffers `proxy_buffer*` | Defaults de Kong (`proxy_buffering on`) |
| N-15 | `proxy_connect/send/read_timeout` 3s/30s/30s | `connect_timeout: 3000`, `write_timeout`/`read_timeout: 15000` del service (más estrictos, los del gateway) |
| N-16 | `proxy_next_upstream … tries 3` | `service.retries: 2` + healthchecks pasivos |
| N-17 | `resolver 127.0.0.11 valid=5s` | `KONG_DNS_RESOLVER=127.0.0.11`, `KONG_DNS_VALID_TTL=5` y `KONG_DNS_NOT_FOUND_TTL=5` (una réplica nueva o con otra IP entra en segundos) |

## Consecuencias

- Se borra `plataforma/gateway` y su test (`ArranqueRateLimitGatewayTest`); las pruebas del
  comportamiento pasan a ser de punta a punta contra Kong (evidencia H3.S2.* y la colección
  Postman de smoke).
- **Rotación de clave JWT**: Kong toma el JWKS cada `KONG_JWKS_INTERVALO` segundos; durante ese
  intervalo, un token firmado con una clave nueva da 401 en el borde. La rotación ensayada ya
  publica primero la nueva como anterior (`docs/operacion/rotacion-de-secretos-ensayada.md`).
- `X-Request-Id` del cliente: resuelto en el borde (decisión 7, `pre-function`). Queda el riesgo de
  un cliente que llegue a un servicio sin pasar por Kong (red interna); el pedido a `comun-web`
  (`sesiones/pedidos/B.md`) sigue siendo la defensa en profundidad.

- Riesgo, **solo con más de una réplica** (corrección del 2026-12-25): una que vuelve tras un `docker stop` tarda ~60 s en
  recibir tráfico, y si justo se va la otra, ese rato es corte total: al desplegar con réplicas, esperar un minuto entre
  una y otra. Con una sola vuelve en menos de 5 s (medido en
  H3.S3.M4: JVM ~12 s + re-intento de DNS del balanceador, `REQUERY_INTERVAL = 30` fijo en
  `kong/runloop/balancer/balancers.lua:27`, no configurable). Sacarla es inmediato (H3.S3.M3).
- El error log de NGINX/Kong incluye la IP del cliente en cada línea de error (formato fijo de
  NGINX, no del `log_format`). Es la IP de Traefik o del puente Docker, no un dato de la persona,
  pero se anota por la regla 90.2.1.

## Cómo se verifica

- `python3 -I scripts/test_generar_gateway.py` y `python3 scripts/generar_gateway.py --verificar`
  (lo versionado coincide con el generador).
- `docker run --rm -v $PWD/despliegue/kong:/k:ro -e KONG_DATABASE=off kong:3.9.1 kong config parse /k/kong.yml`.
- `bash despliegue/kong/probar_caida.sh`: 503 de negocio, caída y vuelta, servicio colgado; con `kong.yml`, dos réplicas.
- De punta a punta: la colección `postman/kong/humo-kong.postman_collection.json` y las pruebas de
  `docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H3.*.txt` (401/429/200, CORS,
  correlación, reparto, failover con `docker stop` real y recuperación).

## Alternativas descartadas

- **Mantener Spring Cloud Gateway y agregar Spring Cloud LoadBalancer**: no hay discovery
  (Eureka/Consul); habría que mantener la lista de instancias a mano y sumar un healthcheck propio.
- **Kong con base (Postgres)**: una base más que respaldar para una config que ya es generada.
- **Plugin OIDC**: Enterprise.
- **NGINX + Kong**: dos saltos de proxy sin función propia del primero (AMB-3).
