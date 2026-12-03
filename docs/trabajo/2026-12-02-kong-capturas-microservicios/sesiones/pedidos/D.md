# Pedidos del lote D a otros dueños

## PED-D1 — Enlace traza → logs en Grafana (dueño: plataforma/comun-web, fuera del lote D)
- Hecho: los logs llegan a Loki con `trazaId` (= `X-Request-Id`, `comun-web/traza/Traza.java`) y las trazas a Tempo
  con el trace id de OTel. Son dos ids distintos y hoy ninguno aparece en el otro lado: desde una traza no se salta a
  sus logs ni al revés (evidencia `evidencia/H5.S2.M1.txt`, `H5.S2.M2.txt`).
- Pedido: que `logback-spring.xml` de `comun-web` imprima también `traceId=%X{traceId:-}` (Micrometer Tracing lo pone
  en el MDC), o que el filtro de traza agregue `trazaId` como atributo del span. Cualquiera de las dos cierra el CA de
  H5 ("se busca el correlationId en Grafana y se ve la traza y sus logs").
- Microtarea propuesta para el PLAN: `H5.S2.M4 — trace id de OTel en el log (o trazaId en el span)` · CA: dado un
  pedido con `X-Request-Id`, cuando se busca en Loki, entonces la línea trae el trace id y Tempo lo devuelve ·
  DoD: consulta Loki + `curl tempo/api/v2/traces/<id>`.

## PED-D2 — `%n` literal en el patrón CONSOLA de logback (dueño: plataforma/comun-web)
- Hecho: con el perfil `local`, cada evento sale seguido de un `%n` LITERAL y sin salto de línea; Docker ve todo el
  arranque de un servicio como unas pocas líneas gigantes (`docker logs prueba-identidad | wc -l` = 37 para cientos de
  eventos). Logback avisa además `[converterClass] attribute is deprecated` en `<conversionRule>` (línea 4).
  Evidencia: `evidencia/H5.S2.M3.txt`.
- Efecto: en Loki varias entradas quedan en una sola línea; la búsqueda por `trazaId` funciona con filtro de línea
  (`|= "<trazaId>"`) pero la etiqueta extraída es solo la del primer evento de la línea.
- Pedido: microtarea en el carril de comun-web para corregir el patrón (y `class=` en vez de `converterClass=`).

## PED-D3 — Plugin `opentelemetry` de Kong al Collector (dueño: lote B)
- Para cerrar H5.S2.M2 hace falta que Kong envíe sus spans a `http://otel-collector:4318/v1/traces` (misma red
  `aportaya-interna`) con `service.name=kong` y propagación W3C. Cuando B mergee, el comando de repetición está en
  `evidencia/H5.S2.M2.txt`.

## PED-D4 — El gateway actual no exporta trazas (dueño: lote B / plataforma/gateway)
- `plataforma/gateway` no toma `DefaultsDeObservabilidad` (es de comun-web): sin endpoint OTLP y con muestreo 0.1. El
  traceparent sale `sampled=0` y los servicios (parent-based) tampoco exportan esa traza: el 90 % de los pedidos que
  entran por el borde quedan sin traza. Medido en `evidencia/H5.S2.M2.txt`. Si Kong reemplaza al gateway, alcanza con
  que Kong muestree y propague; si el gateway se queda, necesita las mismas propiedades.

## PED-D5 — garantia → cumplimiento con cuenta de servicio (dueño: servicios/garantia; decisión de seguridad)
- Hecho: `EfectoDeReclamosPorHttp.java` llama a `cumplimiento` (`/reclamos/usuarios/{id}/efecto`) con el token de la
  persona; su javadoc lo declara «decisión abierta de seguridad». Sin `RECLAMO_VER`, cumplimiento responde 403 y
  garantia frena (falla cerrado). Medido en `evidencia/H5.S3.M3.txt`: un token de PARTICIPANTE recibe 403 AP-SEG-01.
- No es un fallo del CA de H5.S3.M3 (sin credencial → 401 en todos los endpoints probados), pero la regla 98.6.3 pide
  «token de servicio con alcance acotado» para llamadas que no actúan en nombre de una persona.
- Microtarea propuesta (DECISION_REQUIRED: Pablo / seguridad): `garantia usa su cuenta de servicio para consultar el
  efecto de reclamos` · CA: dado un participante sin RECLAMO_VER, cuando garantia evalúa una cobertura, entonces
  cumplimiento responde con el permiso de SERVICIO_GARANTIA y no con el de la persona · DoD: test de adaptador +
  matriz de autorización negativa.

## Reserva de números de ADR
- El lote D usó ADR-061, ADR-062 y ADR-063 (ADR-059 ya existe en otra rama; ADR-060 queda libre para el ADR de Kong del lote B).
