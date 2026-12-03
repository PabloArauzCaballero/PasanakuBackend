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
