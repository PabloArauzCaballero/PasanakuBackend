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

## PED-D3 — Plugin `opentelemetry` de Kong al Collector (dueño: lote B) — ATENDIDO por B (52d6154e)
- B cambió `service.name` a `kong` y el plugin envía a `http://otel-collector:4318/v1/traces`. Verificado por D en la
  ronda 2 contra `origin/claude/kong-b-gateway` @50279262d (Kong 3.9.1 real + identidad real): traza con raíz `kong`
  que incluye identidad, en `evidencia/H5.S2.M2.txt`. Nada más que pedir acá.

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

## PED-D6 — Un cliente externo apaga la traza con `sampled=00` (dueño: lote B, `despliegue/kong/`)
- Hecho (ronda 2, `evidencia/H5.S2.M2.txt`, nivel límite; antes lo vio el revisor en `REVISOR-D.txt`): con
  `propagation.extract: [w3c]` + `inject: [preserve]`, un pedido que entra por el borde PÚBLICO con
  `traceparent: 00-<id>-<span>-00` no deja ningún span ni en Kong ni en identidad. Cualquiera puede ocultar sus pedidos
  de Tempo, y un cliente mal configurado borra la observabilidad de su tráfico sin que nadie lo note.
- Pedido: decidir y aplicar en el borde una de estas: (a) no confiar el contexto del cliente: `propagation.extract: []`
  (la doc 3.9.1 dice: «If left empty, Kong will not extract any tracing context … and generate a trace with no parent
  and a new trace ID») con `inject: [w3c]` en vez de `preserve`, porque con `extract` vacío no hay formato que
  preservar —a verificar por B corriendo la sonda—; (b) dejarlo así y registrarlo como riesgo aceptado en el ADR-059.
  No es una corrección del lote D: el kong.yml es de B. Costo de (a): se pierde la continuidad de la traza de un
  cliente propio (app/web) que ya mande traceparent.
- Microtarea propuesta: `Kong no acepta sampled=00 de clientes externos` · CA: dado un pedido público con
  `traceparent …-00`, cuando entra por Kong, entonces Tempo tiene su traza con raíz `kong` · DoD: la sonda
  de `evidencia/H5.S2.M2.txt` (nivel límite sampled=00) devuelve la traza.
- Verificado contra la doc de la versión fijada:
  https://raw.githubusercontent.com/Kong/kong/3.9.1/kong/observability/tracing/propagation/schema.lua (`extract`, `clear`, `inject`, `default_format`).

## Reserva de números de ADR
- El lote D usa ADR-061, ADR-062 y ADR-063. El lote B tiene el ADR-059. Por decisión del orquestador (lote-D.md,
  «Ampliación … tras REV-D»), el contador de `planes/00 Plan maestro.md` queda en **60** con los dos lotes mergeados.
  Cada rama sola debe decir lo que tiene (el gate `verificar_boveda.py:274` cuenta los ADR del mismo árbol): D dice 59,
  B dice 57. **Al mergear el segundo, el conflicto de esa línea se resuelve a 60** y `_Arquitectura.md` conserva las
  cuatro filas. Simulado con el gate en verde: `evidencia/H5.S3.ADR-contador.txt`.
