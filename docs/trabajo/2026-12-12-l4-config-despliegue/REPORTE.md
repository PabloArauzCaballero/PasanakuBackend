# Reporte — L4 · Configuración de despliegue: correo real, URL del backoffice y observabilidad en Coolify

> **AVANCE: 16 / 16 — 100 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l4-config-despliegue-20261212` · PR: #947 (base `dev`)
- Peldaño de evidencia alcanzado: **TESTED** en notificaciones e identidad (pruebas dirigidas y regresión de los dos
  módulos en verde). En observabilidad se llegó a **VERIFIED en un ensayo local** con las mismas imágenes y configuraciones.
  El correo quedó **verificado contra un doble de Gmail**, no contra Google. Nada se desplegó en Coolify: el despliegue
  y el correo real quedan para TEST (ver «No cubierto»).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `CorreoPorGmail`: refresh token → access token (caché hasta 1 min antes de vencer) → `messages.send` con `raw` = base64url del RFC 2822 (texto plano UTF-8, `Message-ID` fijo por clave). Mapea 401/403 de cuota/429/400/5xx/sin respuesta a códigos estables. Nunca lanza excepción ni registra destinatario, asunto o cuerpo en el log | `./gradlew :servicios:notificaciones:test --tests '*CorreoPorGmailTest*'` | PASS 11/11 · `evidencia/H1-correo-pruebas.txt` |
| H1.S1.M2 | `ContenidoDelEnvio` lee asunto de la plantilla + `contenido_enviado`; `EnrutadorDeCorreo` manda CORREO de `CORREO_GMAIL_API` por Gmail y el resto al adaptador anterior | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU83CorreoPorGmailTest*'` (PostgreSQL real + CU-83 real + doble HTTP de Gmail) | PASS 4/4 · ídem |
| H1.S1.M3 | `NOTIFICACIONES_CORREO_PROVEEDOR` (`simulado`\|`gmail_api`), con las cuatro `GMAIL_*` obligatorias. Si falta una, el servicio no arranca y el error nombra la variable sin mostrar su valor. Un valor desconocido también impide el arranque | `integrationTest --tests '*ArranqueConCorreoTest*'` (arranque real del contexto) | PASS 6/6 · ídem |
| H1.S1.M4 | La fila `CORREO_GMAIL_API` enruta **solo** con `gmail_api`; con `simulado` el CORREO va a cola muerta (`SIN_PROVEEDOR_PARA_CANAL`) y Gmail no recibe nada | `*CU83CorreoPorGmailTest*` (correcto + límite) | PASS · ídem |
| H1.S1.M5 | Semilla: `CORREO_GMAIL_API` inactiva, prioridad 4, 1 msg/s, costo 0, procedencia de la cuota en el comentario; SQL regenerado desde el JSON | `psql -f sembrar.sql` + segunda corrida del archivo | PASS: 7 filas, `INSERT 0 0` en la 2.ª · `evidencia/H1.S1.M5-semilla.txt` |
| H1.S1.M6 | `aportaya.envios.despacho.habilitado: ${NOTIFICACIONES_DESPACHO_HABILITADO:false}`: sin la variable no hay `DespachoDeLaCola`; con `true`, sí | `*ArranqueConCorreoTest*` | PASS · `evidencia/H1-correo-pruebas.txt` |
| H2.S1.M1 | `url-backoffice: ${URL_BACKOFFICE:}` sin valor por defecto; `http://localhost:4200` solo en el perfil `local` | `*UrlDelBackofficeTest*` (lee el yml) | PASS · `evidencia/H2-url-backoffice.txt` |
| H2.S1.M2 | `EmisorDeInvitaciones` falla al construirse si la URL está vacía, no es http(s) o apunta a localhost/127.x/[::1]/*.localhost fuera de `local` | `./gradlew :servicios:identidad:test --tests '*UrlDelBackofficeTest*'` | PASS 6/6 · ídem |
| H2.S1.M3 | `URL_BACKOFFICE: "${URL_BACKOFFICE}"` (sin omisión) en identidad, generado | `generar_compose.py --coolify` + `docker compose config` | PASS · `evidencia/H3-compose.txt` |
| H3.S1.M1 | `otel-collector.coolify.yml` (solo métricas, misma redacción de atributos) arranca | `docker run otel/opentelemetry-collector-contrib:0.115.1 --config=…` | PASS «Everything is ready» · `evidencia/H3-metricas-outbox.txt` |
| H3.S1.M2 | El compose de Coolify suma `otel-collector` y `prometheus` (red interna, sin puertos, límites, volumen TSDB). Las variables quedan `PROMETHEUS_URL=${…:-http://prometheus:9090}` y `METRICAS_OTLP_HABILITADAS=${…:-true}` | `docker compose -f docker-compose.coolify.yml --project-directory . config -q` | PASS exit 0 (21 servicios) · `evidencia/H3-compose.txt` |
| H3.S1.M3 | Las 4 métricas que lee `OutboxPorServicio` **existen con esos nombres** y con `service_name`: `aportaya_outbox_pendientes`, `_fallidos`, `_edad_mas_viejo_segundos`, `_publicaciones_total` | El jar real de notificaciones envía por OTLP → Collector → Prometheus; se ejecutaron las 4 consultas PromQL literales | PASS · `evidencia/H3-metricas-outbox.txt` |
| H4.S1.M1 | `TEST.md`: sección «Correo real, URL del backoffice y métricas» con cada variable, si es secreta, su valor en TEST y qué pasa si falta | `grep -c` por variable | PASS · `evidencia/H4-documentacion.txt` |
| H4.S1.M2 | `PRODUCCION-BETA.md` §A.1 con lo mismo para producción beta | ídem | PASS · ídem |
| H5.S1.M2 | El generador es idempotente: una segunda corrida no produce diferencias. Frente a `dev` cambian solo lo planeado: 2 archivos, +144/−23 | `python3 scripts/generar_compose.py --coolify && python3 scripts/generar_compose.py` | PASS · `evidencia/H5.S1.M2-generar-compose.txt` |
| H5.S1.M1 | Regresión de los dos módulos en verde: `test` y también `integrationTest`, porque se tocaron `ProveedorRepositorio`, `ConfiguracionDePush` y el constructor de `EmisorDeInvitaciones` | `./gradlew :servicios:notificaciones:test :servicios:identidad:test` + `integrationTest` de ambos | PASS: 104 + 241 + 196 + 439 pruebas, 0 fallos · `evidencia/H5.S1.M1-regresion.txt` |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Correo contra Gmail real | BLOQUEADO (no es de ejecución: faltan las credenciales en esta sesión) | Cargar `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api` en TEST (las `GMAIL_*` ya existen para identidad), redesplegar y seguir el paso 2 de TEST.md. Lo hace quien despliega |
| Despliegue en Coolify (Collector + Prometheus montando la config desde el clon) | TODO fuera de esta sesión | Redesplegar `aportaya-api`. Verificar que `prometheus` está healthy y que el indicador de outbox de auditoría deja de decir «fuente no disponible» |
| Decisiones A1/A2 (ver abajo) | DECISION_REQUIRED | Pablo, dueño de CU-83 |
| WhatsApp | Fuera de alcance (decisión del dueño: «queda para después») | — |

## Evidencia

Todo en `evidencia/` (texto; sin capturas: no hay cambio visual).

```text
$ ./gradlew :servicios:notificaciones:test :servicios:identidad:test
BUILD SUCCESSFUL in 27s
notificaciones:test  clases=13 tests=104 skipped=0 failures=0 errors=0
identidad:test  clases=34 tests=241 skipped=0 failures=0 errors=0
```

```text
$ ./gradlew :servicios:notificaciones:integrationTest --tests '*CU83CorreoPorGmailTest*'   → tests=4 failures=0 errors=0
$ ./gradlew :servicios:notificaciones:integrationTest --tests '*ArranqueConCorreoTest*'    → tests=6 failures=0 errors=0
$ ./gradlew :servicios:notificaciones:test --tests '*CorreoPorGmailTest*'                 → tests=11 failures=0 errors=0
$ ./gradlew :servicios:identidad:test --tests '*UrlDelBackofficeTest*'                    → tests=6 failures=0 errors=0
```

```text
$ curl /api/v1/query 'sum by (service_name) (aportaya_outbox_pendientes)'           → status=success series=1 {service_name: notificaciones} 0
$ curl /api/v1/query 'sum by (service_name) (aportaya_outbox_fallidos)'             → status=success series=1
$ curl /api/v1/query 'max by (service_name) (aportaya_outbox_edad_mas_viejo_segundos)' → status=success series=1
$ curl /api/v1/query 'sum by (service_name, resultado) (increase(aportaya_outbox_publicaciones_total[24h]))' → series=2 (ok, error)
```

```text
$ ./gradlew :servicios:notificaciones:integrationTest
BUILD SUCCESSFUL in 1m 24s
notificaciones:integrationTest clases=37 tests=196 skipped=0 failures=0 errors=0
$ ./gradlew :servicios:identidad:integrationTest
BUILD SUCCESSFUL in 2m 15s
identidad:integrationTest clases=90 tests=439 skipped=0 failures=0 errors=0
```

- Artifact de capturas: ninguno (sin cambio visual).

### Seguridad (regla 90.6) — notificaciones por correo, credenciales OAuth, URL de invitación

1. **Amenazas consideradas:** inyección de cabeceras SMTP por el destinatario o el remitente; fuga de PII o del token
   en logs; arranque silencioso con credenciales faltantes; enlace de invitación a `localhost` (enlace roto o
   apuntando a lo que escuche en la máquina de quien lo abre); doble envío por reintento.
2. **Controles:** `CorreoPorGmail.esDireccionSegura` rechaza destinatarios con espacios, CR/LF o `<>,;:` (no se
   llama a Gmail) y valida `GMAIL_FROM_EMAIL` al arrancar. El asunto va codificado RFC 2047 (base64) y el cuerpo en
   base64. Los logs solo llevan códigos HTTP y tipos de excepción. `ConfiguracionDeCorreo.exigir` nombra la variable
   sin mostrar el valor. `EmisorDeInvitaciones.validarUrlDelBackoffice` aplica fail-closed. El `Message-ID` va
   derivado por SHA-256: la clave de idempotencia no viaja en una cabecera.
3. **Pruebas:** `destinatarioConSaltoDeLinea`, `remitenteInvalidoNoArranca`, `gmailSinUnaCredencialNoArranca`
   (afirma que el valor no aparece en el stack), `localhostFueraDeLocal` y `vacia`.
4. **Resultado:** todas PASS (salidas arriba).
5. **Riesgo residual:** el duplicado posible por la falta de idempotencia de Gmail (A1); el tope diario de envío de
   la cuenta de Gmail.

### Dinero (regla 91)

No aplica: ningún importe se calcula ni se mueve. La fila del catálogo lleva `costo_por_mensaje = 0`, que viene de la
documentación oficial de la API (no factura por mensaje).

### Esquema y datos (regla 97)

- No hubo cambio de esquema: no se tocó DDL. La deriva no aplica.
- Hubo cambio de semilla. En la fuente (`infra/seeders/minimos/14-proveedores-externos.json`) se agregó una fila y se
  extendió el comentario del bloque con la procedencia de la cuota (URL oficial, fecha 2026-12-12). El SQL se
  regeneró con `python3 scripts/generar_semillas.py`.
- Primera corrida: 7 filas en `proveedor_mensajeria`, 7 códigos distintos. Segunda corrida: `INSERT 0 0`, idempotente
  (`evidencia/H1.S1.M5-semilla.txt`).

## No cubierto

- **Gmail real**: el adaptador se probó contra un doble HTTP que sigue el contrato documentado (regla 65). No se
  ejercitaron Google OAuth ni `messages.send` reales, ni el tope diario de la cuenta.
- **Coolify real**: el compose se validó con `docker compose config` y el Collector y Prometheus se ensayaron en
  local con las mismas imágenes y configs. No se comprobó que Coolify monte `./despliegue/observabilidad/*.yml` desde
  el clon; la cabecera del compose dice que usa `--project-directory` en la raíz, pero no se vio en un despliegue.
- Las métricas HTTP que también consulta auditoría (`ConsultasDeTrafico`, p95/4xx/5xx por ruta) no se verificaron:
  fuera del pedido (solo `aportaya_outbox_*`).
- No se midió el caso del 403 `insufficientPermissions` por un refresh token sin el alcance `gmail.send`: se clasifica
  `MENSAJE_RECHAZADO` y se reintenta hasta la cola muerta.
- Regresión de los demás módulos: no se corrió. Solo se tocaron notificaciones e identidad, y del generador del
  compose y de la semilla no dependen pruebas de otros módulos.

## Desvíos del plan

- H1.S1.M2: en vez de una prueba de unidad del enrutador, se hizo una de punta a punta con CU-83, base real y el doble
  de Gmail (`CU83CorreoPorGmailTest`). Cubre más con la misma cantidad de código.
- Archivos fuera de la lista del carril, necesarios y declarados en el PLAN: la fuente JSON de la semilla (el SQL es
  generado), `servicios/identidad/src/test/resources/config/application.yml` (los contextos de prueba corren sin
  perfil) y pruebas nuevas en `servicios/*/src/test`.
- Para compilar y probar en esta sesión hubo que encender `dockerd` y el Postgres de `despliegue/compose/base.yml`
  (jOOQ introspecciona la base viva en 5433).

## Riesgos residuales

- **Duplicado de correo** si Gmail aceptó pero no contestó dentro de `tiempo-maximo-del-proveedor` (PT2S). El
  `Message-ID` fijo mitiga solo en buzones que deduplican por él.
- **El tope diario de envío de Gmail** puede dejar avisos en `CUOTA_AGOTADA` y, tras 5 intentos, en cola muerta.
- **La lógica de «es localhost» quedó duplicada** entre `EmisorDeInvitaciones` y `UrlDelPortalDeSocios` (que es de
  otro carril). Deuda: extraer a una utilidad común.
- **Encender el despacho en Coolify** (`:-true`) hace que CU-83 procese la cola que estaba quieta. Lo que estaba
  pendiente sale ahora por los proveedores activos (en Coolify: `BANDEJA_INTERNA`; `PUSH_APP` sigue con el simulador).
  Mensajes viejos pueden llegar tarde.
- **Coolify crea `${VAR}` vacías** para las `GMAIL_*` en notificaciones. Con `simulado` no importa; con `gmail_api`
  sin cargarlas, notificaciones no arranca (deseado).

## Decisiones y ambigüedades

- **A1 (confirmar con Pablo, dueño de CU-83):** Gmail no tiene clave de idempotencia y R9-11 dice que sin
  idempotencia no se conecta un proveedor. Se conectó igual porque el dueño decidió «primero CORREO por la API de
  Gmail». La mitigación es el `Message-ID` fijo, y el riesgo queda declarado.
- **A2 (confirmar con Pablo):** la fila `CORREO_GMAIL_API` se habilita solo por variable y su columna `activo` se
  ignora. Motivo: la semilla es `ON CONFLICT DO NOTHING` y no cambia una base ya sembrada.
- **A3:** 1 mensaje por segundo, derivado de la cuota oficial (6.000 unidades/min por usuario ÷ 100 por envío = 60/min).
- El despacho nace **encendido** en el compose desplegado (`:-true`) y **apagado** en `application.yml` y en el
  compose de desarrollo. Es la lectura de «el despachador encendido por variable en el compose».
- `NOTIFICACIONES_CORREO_PROVEEDOR` nace en `simulado` en el compose. Encender el correo real exige una acción
  explícita en Coolify: es la «activación por variable».
