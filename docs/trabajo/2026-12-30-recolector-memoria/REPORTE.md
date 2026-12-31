> **AVANCE: 4 / 5 — 80 %.**

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-recolector-memoria-20261230`
- Peldaño: TESTED con carga sintética en Docker local. Sin verificar en TEST.

## Causa
El exportador de Prometheus del recolector retiene en memoria cada serie que recibe, incluidas las que Prometheus descarta
al leer (`metric_relabel_configs`). En el envío real de un servicio, la mayoría son del cliente de Kafka. Con 17 servicios y
256 MiB el recolector responde 503 y termina muerto por memoria.

No es el destino de exportación: es un exportador que Prometheus lee, sin colas ni reintentos. El lote es el de fábrica.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| M1 | Envío real capturado | recolector con exportador a archivo | 1871 puntos, ~2185 series, 643 KB |
| M2 | Falla reproducida | `medir.sh antes antes.yml 160MiB 17 240` | 25 respuestas 503, 58 envíos sin respuesta, `oom=true`, 249 MiB |
| M3 | `filter/sin_uso` descarta en el recolector lo que Prometheus ya descarta; misma memoria | `medir.sh filtro filtro.yml 160MiB 17 240` | 135 envíos bien, 0 503, 0 otros, sin OOM, máximo 154,7 MiB, 17.680 series |
| M4 | Prueba que ata las dos listas; verificadores | `test_generar_compose.py`, `verificar_*.py` | 33 OK; sin fallas; 117 nombres guardados antes y después |

Salidas: [carga-antes-despues.txt](./evidencia/carga-antes-despues.txt) · [resultados.txt](./evidencia/resultados.txt).

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| M5 | TODO | Un turno del candado de trabajo pesado (≈5 min). Se pidió, esperó más de una hora en la fila y se retiró |

## Evidencia
Ver `evidencia/`. `carga.py` y `medir.sh` repiten la medición.

## No cubierto
- **Margen:** la prueba llegó a 17.680 series; en `despliegue/TEST.md` hay una medición anterior de 21.645 en Prometheus. No está
  probado que 256 MiB alcancen con esa cantidad o más.
- La carga son copias de `nucleo-financiero` en JSON (los servicios mandan protobuf) y sin tráfico variado.
- TEST: no se entró al servidor. No se sabe si el reinicio de las 22:58 fue por memoria.

## Desvíos del plan
El cambio va en `despliegue/observabilidad/otel-collector.coolify.yml`, que se monta tal cual; `scripts/generar_compose.py`
no cambia (ni memoria ni `GOMEMLIMIT`).

## Riesgos residuales
- Tras el despliegue, el recolector tiene que recrearse para leer el archivo montado.
- Si el margen no alcanza: primero recortar tramos de `http_server_requests` o `kafka_consumer_node_*` (Prometheus los guarda
  hoy y ningún tablero ni alarma versionados los nombra), antes que subir memoria.

## Decisiones y ambigüedades
- Para el coordinador, cifras de TEST: `scrape_samples_scraped{job="otel-collector"}` y `OOMKilled` / `RestartCount` del recolector.
