# Reporte — Vigía del host, Kafka liviano y retención de imágenes (N2)

> **AVANCE: 6 / 6 — 100 %.**

- Fecha: 2026-12-24 · Plan: [PLAN.md](./PLAN.md) · Instalación: [INSTALAR.md](./INSTALAR.md) · Rama: `claude/n2-vigia-host-20261224`
- Peldaño: `VERIFIED` contra Docker en una máquina descartable, con dobles declarados. **Nada se ejercitó en el host de TEST ni contra Coolify.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Healthcheck de Kafka sin JVM: 1528 → 50 ms de CPU por revisión; broker con SIGSTOP unhealthy a los 76 s | `pruebas/medir_kafka.sh` | PASS · `evidencia/kafka-healthcheck.txt` |
| H1.S2.M1 | Infraestructura versionada sin secretos; control de reinicio y healthcheck | `python3 -I scripts/test_generar_compose.py` | 16 OK · `evidencia/controles.txt` |
| H1.S3.M1 | Grupos sin consumidor y atraso creciente, 45 ms de CPU; atraso igual al de `kafka-consumer-groups` | `pruebas/probar_kafka_estado.sh` | 0 fallos · `evidencia/kafka-estado.txt` |
| H1.S3.M2 | Vigía: apagado, colgado, política cambiada, tope, ajeno intacto, mantenimiento, despliegue, carga, outbox, aviso firmado | `pruebas/probar_vigia.sh` | 48 PASS, 0 FAIL · `evidencia/vigia.txt` |
| H2.S1.M1 | Etiquetas por sha, retención, vuelta atrás, reintento con tope, esquema al final | `pruebas/probar_reconstruir.sh` | 33 PASS, 0 FAIL · `evidencia/reconstruir.txt` |
| H3.S1.M1 | README, INSTALAR.md, este reporte, PR contra `dev` | — | en disco |

## A medias
ninguna

## Pendiente
| Qué | Estado | Qué lo destraba |
|---|---|---|
| Instalar en el host | fuera de alcance (no se entra a servidores) | Pablo, con INSTALAR.md |

## Evidencia
`evidencia/`: `kafka-healthcheck.txt`, `kafka-estado.txt`, `vigia.txt`, `reconstruir.txt`, `controles.txt` (shellcheck sin avisos, tests, compose sin deriva, límites).

## No cubierto
- **El host real**: nombres, etiquetas, volúmenes, `CLUSTER_ID` e imágenes de la infraestructura. `infra-compose.yml` se reconstruyó desde el repo: comparar antes de instalar.
- **Coolify real**: la consulta de la cola (solo se comprobó su sintaxis PHP), sus etiquetas de compose y qué borra su limpieza.
- **Guiones no versionados** (`construir.sh`, `generar-clientes.sh`, `construir-movil-web.sh`, `disparar-despliegue.sh`): se probaron con dobles.
- **systemd**: la unidad y el timer no se arrancaron.
- **MinIO**: doble (quay.io está bloqueado en la sesión); su healthcheck `mc ready local` no se ejercitó.
- **Límite de 1536 MiB y heap de 768 MiB** de Kafka: no se midió con carga.
- **Caché `sharing=locked`**: pasa `docker build --check`; no se provocó el lock con dos construcciones.
- Receptor de avisos: doble HTTP que comprueba firma y campos, no el servicio `auditoria`.

## Desvíos del plan
- El vigía vigila también los tres fronts, que resultaron ser aplicaciones de Coolify aparte.
- El volcado de hilos solo se pide a procesos JVM: SIGQUIT apaga PostgreSQL y NGINX.
- `docker-compose.coolify.yml` y el generador no cambiaron (ya declaraban `unless-stopped`); solo se sumaron pruebas.
- Se integró `origin/dev` (#969, #974) a mitad de camino.

## Riesgos residuales
- **No hay canal que llegue al teléfono.** El aviso queda en `journal`, `vigia.log` y el historial de despliegues del backoffice (FALLIDO, `desplegadoPor: vigia: …`), que así mezcla incidentes con despliegues. Si el gateway o `auditoria` están caídos, el aviso al backoffice se pierde.
- Durante un despliegue (puede durar horas) el vigía no actúa, como se pidió: un broker apagado espera.
- Si un servicio falla después de aplicar el esquema, queda esquema nuevo con código viejo hasta el reintento o un commit nuevo; se avisa a los 30 min. Evitarlo del todo pide generar jOOQ contra una base desechable (`construir.sh`, no versionado).
- `kafka_estado.py` usa versiones del protocolo que Kafka 4.x retira: revisar antes de subir de versión.
- Un grupo que nunca confirmó offsets no aparece en la revisión.
- La retención solo garantiza vuelta atrás a despliegues hechos con el guion nuevo.
- Al fusionar a `test`, el cambio en `despliegue/Dockerfile` reconstruye los 17 servicios.

## Decisiones y ambigüedades
| Decisión | Supuesto | Confirmar con |
|---|---|---|
| Aviso por registro de despliegues (activado) | es el único canal existente; `VIGIA_AVISAR_REGISTRO=0` lo apaga | Pablo |
| Orden esquema/clientes | `generar-clientes.sh` no necesita el esquema nuevo (`APORTAYA_ESQUEMA_PRIMERO=1` si sí) | Pablo |
| Reintentos | 3 si el fallo es pasajero, 2 si no | Pablo |

Las pruebas dejan contenedores detenidos y temporales en el scratchpad de la sesión: no se borran.
