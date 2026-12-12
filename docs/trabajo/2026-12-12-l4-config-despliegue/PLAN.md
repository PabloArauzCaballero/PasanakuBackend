# Plan — L4 · Configuración de despliegue: correo real, URL del backoffice y observabilidad en Coolify

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l4-config-despliegue-20261212` · Base: `dev`
- Predecesor: ninguno en este carril (no había rama ni PR L4 de hoy en GitHub al arrancar).
- Resultado observable: en el stack de Coolify (TEST / producción beta), un aviso por CORREO encolado por CU-80 sale
  de verdad por la API de Gmail cuando la persona operadora carga las credenciales y enciende el despacho por variable;
  el enlace de invitación del operador apunta al backoffice real (o identidad no arranca); y el tablero de sistemas
  de auditoría lee las métricas `aportaya_outbox_*` de un Prometheus que existe en el mismo stack.
- Kill-test: (a) `DespachoDeLaCola` no tiene bean en notificaciones con el compose generado → no salió nada;
  (b) identidad arranca con `URL_BACKOFFICE` vacía en perfil no local; (c) `aportaya_outbox_pendientes` no existe
  en un Prometheus alimentado por el Collector real.

## Alcance
- IN: `docker-compose.coolify.yml`, `scripts/generar_compose.py`, `despliegue/observabilidad/*`, `despliegue/*.md`,
  `servicios/notificaciones/*` (adaptador, despacho, configuración, pruebas), `servicios/identidad/src/main/resources/application.yml`,
  `EmisorDeInvitaciones.java`, `sql/60_semillas/14-proveedores-externos.sql` **y su fuente** `infra/seeders/minimos/14-proveedores-externos.json`
  (el SQL es GENERADO por `scripts/generar_semillas.py`: no se edita a mano, regla 97.1.5).
- Agregados por necesidad (declarados): `servicios/identidad/src/test/resources/config/application.yml` (los contextos
  completos de prueba corren sin perfil y, con la URL fail-closed, necesitan un valor `.invalid`) y una prueba nueva de
  `EmisorDeInvitaciones` en `servicios/identidad/src/test`.
- OUT: `servicios/auditoria/*` (L6/L7; solo se LEEN los nombres que consulta), `apps/*`, WhatsApp/SMS/voz, push real,
  `despliegue/aplicar-esquema.sh`, `sql/61_dev/*`, `plataforma/*`.
- Ambigüedades registradas:
  - A1 · **Gmail no ofrece clave de idempotencia** en `users.messages.send` (verificado en la guía oficial
    `developers.google.com/gmail/api/guides/sending`: no la menciona). `CU83DespacharLote.AdaptadorMensajeria` (R9-11)
    exige que el proveedor deduplique. El dueño decidió «primero CORREO por la API de Gmail». Supuesto: se manda un
    `Message-ID` determinístico derivado de la clave del envío (los buzones que deduplican por Message-ID descartan el
    duplicado; no es una garantía del proveedor) y el riesgo residual de duplicado ante `TIEMPO_AGOTADO` se declara.
    Confirmar con Pablo (dueño de CU-83).
  - A2 · Activación «por variable»: el catálogo siembra todo INACTIVO y la semilla usa `ON CONFLICT DO NOTHING`
    (una base ya sembrada no cambia). Supuesto: fila nueva `CORREO_GMAIL_API` inactiva en el catálogo, y la variable
    `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api` la habilita en el enrutamiento SOLO junto con el adaptador real y sus
    credenciales (sin credenciales, notificaciones no arranca). Confirmar con Pablo.
  - A3 · `limite_mensajes_por_segundo` y costo de la fila Gmail: cuota oficial 100 unidades por `messages.send` y
    6.000 unidades/min por usuario (`developers.google.com/gmail/api/reference/quota`) ⇒ 60 envíos/min = **1** por
    segundo (redondeo hacia abajo). Costo 0 (la API no factura por mensaje). Procedencia en la semilla.

## H1 — Correo real por la API de Gmail en notificaciones
**CA:** Dado un envío CORREO en `cola_envio` y `NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api` con credenciales, cuando
corre el despacho, entonces se pide un access token, se llama `POST /gmail/v1/users/me/messages/send` con el asunto
de la plantilla y el `contenido_enviado`, y el envío queda aceptado con el id de Gmail; ante 401/403/429/5xx o sin
respuesta, queda no aceptado con un código estable y CU-83 lo reintenta.
**DoD:** `./gradlew :servicios:notificaciones:test` en verde con las pruebas nuevas · ninguna PII en logs.
**Estado:** HECHO contra doble de Gmail (la verificación contra Google real queda para TEST, ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `CorreoPorGmail` (cliente HTTP Gmail: token por refresh con caché, MIME RFC 2822 en base64url, Message-ID determinístico, mapeo de errores) | Contra un servidor HTTP doble real (JDK HttpServer): correcto (200 → id), límite (token reusado; misma clave → mismo Message-ID; asunto/cuerpo UTF-8), inválido (401 token, 403/429 cuota, 500, sin respuesta) | `./gradlew :servicios:notificaciones:test --tests '*CorreoPorGmail*'` verde | HECHO (evidencia/H1-correo-pruebas.txt) |
| H1.S1.M2 | `ContenidoDelEnvio` lee asunto + contenido del envío (jOOQ) y `EnrutadorDeCorreo` (CORREO+`CORREO_GMAIL_API` → Gmail; el resto → adaptador anterior) | Prueba con base real (Testcontainers): lee el contenido sembrado; otro canal no toca Gmail | `integrationTest --tests '*CU83CorreoPorGmailTest*'` verde (desvío: la prueba de punta a punta reemplaza a una de unidad del enrutador) | HECHO (evidencia/H1-correo-pruebas.txt) |
| H1.S1.M3 | Configuración: `aportaya.notificaciones.correo.proveedor` (simulado\|gmail_api) con credenciales obligatorias fail-closed y cadena de adaptadores push → correo → simulado | Con gmail_api y sin una credencial el contexto no levanta y nombra la variable; con simulado nada sale | `integrationTest --tests '*ArranqueConCorreoTest*'` verde | HECHO (evidencia/H1-correo-pruebas.txt) |
| H1.S1.M4 | Habilitación del proveedor por variable: `ProveedorRepositorio.activos` marca activo `CORREO_GMAIL_API` solo con gmail_api | Con simulado la fila sigue inactiva; con gmail_api aparece activa | `*CU83CorreoPorGmailTest*` (correcto y límite «sin la variable») verde | HECHO (evidencia/H1-correo-pruebas.txt) |
| H1.S1.M5 | Semilla: fila `CORREO_GMAIL_API` inactiva en `14-proveedores-externos.json` + SQL regenerado | `python3 scripts/generar_semillas.py` regenera sin diff extra; la prueba con base la encuentra | salida del generador + `git diff --stat` | HECHO (evidencia/H1.S1.M5-semilla.txt) |
| H1.S1.M6 | Despacho encendido por variable: `habilitado: ${NOTIFICACIONES_DESPACHO_HABILITADO:false}` | Por omisión no hay bean; con la variable en true, sí | `*ArranqueConCorreoTest*` verde (el compose se verifica en H5.S1.M2) | HECHO (evidencia/H1-correo-pruebas.txt) |

## H2 — `URL_BACKOFFICE` fail-closed en identidad
**CA:** Dado identidad fuera del perfil local, cuando `URL_BACKOFFICE` está vacía, no es http(s) o apunta a localhost,
entonces no arranca y el mensaje nombra la variable; en local sin valor usa `http://localhost:4200`.
**DoD:** `./gradlew :servicios:identidad:test` verde con la prueba nueva.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `application.yml`: `url-backoffice: ${URL_BACKOFFICE:}` y valor de desarrollo solo en el perfil `local` | grep del yml | `grep -n url-backoffice` | HECHO (evidencia/H2-url-backoffice.txt) |
| H2.S1.M2 | `EmisorDeInvitaciones` valida al construir (vacía / no http(s) / localhost fuera de local) | Prueba unitaria: 3 inválidos fallan, válida pasa, local admite localhost | `--tests '*UrlDelBackoffice*'` verde | HECHO (evidencia/H2-url-backoffice.txt) |
| H2.S1.M3 | Compose: `URL_BACKOFFICE: "${URL_BACKOFFICE}"` (sin omisión) en identidad | El generador la declara en identidad | `grep URL_BACKOFFICE docker-compose.coolify.yml` | HECHO (evidencia/H3-compose.txt) |

## H3 — Prometheus + Collector OTel en el stack de Coolify
**CA:** Dado el compose de Coolify, cuando se despliega, entonces existen `otel-collector` y `prometheus` en la red
interna, los servicios exportan métricas por OTLP (`METRICAS_OTLP_HABILITADAS=true`) y `PROMETHEUS_URL` apunta a
`http://prometheus:9090`; y las cuatro métricas `aportaya_outbox_*` que lee `OutboxPorServicio` existen con esos
nombres en ese Prometheus.
**DoD:** `docker compose config` válido · ensayo real Collector 0.115.1 + Prometheus v3.1.0 con métricas empujadas por
Micrometer OTLP real → consulta `/api/v1/query` de las cuatro series con salida pegada.
**Estado:** HECHO (ensayo local con las mismas imágenes y configs; el despliegue en Coolify no se ejecutó)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `otel-collector.coolify.yml` (solo métricas, con la misma redacción) | El Collector arranca con esa config | `docker run ... --config` + log "Everything is ready" | HECHO (evidencia/H3-metricas-outbox.txt) |
| H3.S1.M2 | Generador: servicios `otel-collector` y `prometheus` en el compose Coolify; `PROMETHEUS_URL` y `METRICAS_OTLP_HABILITADAS` por omisión `http://prometheus:9090` / `true` | `docker compose -f docker-compose.coolify.yml config -q` sale 0 | salida | HECHO (evidencia/H3-compose.txt) |
| H3.S1.M3 | Verificar nombres `aportaya_outbox_*` de punta a punta | Las 4 series responden en Prometheus | salida de las consultas en `evidencia/` | HECHO (evidencia/H3-metricas-outbox.txt) |

## H4 — Documentación de variables para Coolify
**CA:** Quien despliega encuentra en `despliegue/TEST.md` y `despliegue/PRODUCCION-BETA.md` cada variable nueva con
qué hace, si es secreta, valor de TEST y qué pasa si falta.
**DoD:** grep de cada variable nueva en ambos archivos.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | TEST.md: tabla de variables L4 | Las 8+ variables nuevas aparecen | `grep -c` | HECHO (evidencia/H4-documentacion.txt) |
| H4.S1.M2 | PRODUCCION-BETA.md: misma tabla con valores de producción | ídem | `grep -c` | HECHO (evidencia/H4-documentacion.txt) |

## H5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Regresión `./gradlew :servicios:notificaciones:test :servicios:identidad:test` | verde | salida pegada | HECHO (evidencia/H5.S1.M1-regresion.txt) |
| H5.S1.M2 | `python3 scripts/generar_compose.py` y `--coolify` sin diferencias inesperadas | diff solo lo planeado | `git diff --stat` | HECHO (evidencia/H5.S1.M2-generar-compose.txt) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gmail sin idempotencia (A1) | Un `TIEMPO_AGOTADO` puede duplicar un correo | Message-ID determinístico; tiempo máximo del proveedor; declarado |
| No hay credenciales reales de Gmail en esta sesión | No se ejercita contra Google | Doble HTTP real en tres niveles (regla 65); verificación real queda pendiente para TEST |
| Coolify y montajes relativos de config | El Collector no encuentra su config | Ruta desde la raíz del clon (Coolify usa `--project-directory` en la raíz); se documenta |
| Otros carriles tocan `generar_compose.py` | Conflicto de merge | Cambios acotados y localizados |
