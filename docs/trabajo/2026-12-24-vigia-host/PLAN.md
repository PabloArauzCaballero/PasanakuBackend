# Plan — Vigía del host, Kafka liviano y retención de imágenes (N2)

- Fecha: 2026-12-24 · Repo: PasanakuBackend · Rama: `claude/n2-vigia-host-20261224` (desde `origin/dev` a1839f59) · Predecesor: L6 (2026-12-12)
- Resultado observable: en el host de TEST, un servicio de AportaYa apagado o colgado vuelve solo y queda dicho; un despliegue fallido se reintenta, se avisa y se puede volver atrás.
- Kill-test: apagar a mano el broker y ver que el vigía lo levanta sin tocar un contenedor ajeno.

## Alcance
- IN: `despliegue/`, `scripts/test_generar_compose.py`, `docs/trabajo/2026-12-24-vigia-host/`.
- OUT: `plataforma/`, `servicios/`, `.github/`, el host real (no se entra), fusionar, desplegar.
- No chocan los PR abiertos: solo #974 toca `despliegue/Dockerfile` (parche de paquetes, otra zona que la línea de caché).

## Hallazgos
- `construir.sh`, `construir-movil-web.sh`, `generar-clientes.sh`, `disparar-despliegue.sh` y el compose de infra del host NO están versionados: no se pueden leer.
- `registrar-operacion.sh` solo acepta `despliegues|respaldos`; incidentes exige sesión de operador.
- `aportaya-postgres`, `aportaya-redis`, `aportaya-kafka` son nombres citados por el repo y el encargo; las etiquetas reales del host no están verificadas.
- `Relevo` devuelve FALLIDO a PENDIENTE a los 5 min: la edad se mide por `ocurrido_en`.
- SIGQUIT apaga PostgreSQL y NGINX: el volcado de hilos solo vale para contenedores JVM.

## Ambigüedades
| Pregunta | Supuesto | Confirma |
|---|---|---|
| ¿Proyecto compose y nombres reales de la infra en el host? | nombres `aportaya-{postgres,pgbouncer,minio,redis,kafka}` + etiqueta `working_dir=/opt/aportaya/infra` (configurable; `vigia.sh --inventario` lo muestra) | Pablo, al instalar |
| ¿Canal de aviso? | registro de `despliegues` (FALLIDO, `desplegadoPor=vigia: …`) + journal; no hay canal que llegue al teléfono | Pablo |
| ¿`generar-clientes.sh` necesita el esquema nuevo? | no (genera desde OpenAPI) | Pablo, mirando el guion del host |

## H1 — El host se vigila solo
**CA:** Dado un servicio de AportaYa apagado o unhealthy sostenido, cuando corre el vigía, entonces lo recupera con freno y no toca nada ajeno.
**DoD:** `despliegue/host/pruebas/probar_vigia.sh` en verde + shellcheck. **Estado:** HECHO

### H1.S1 — Healthcheck liviano de Kafka
**CA:** detecta un broker colgado y cuesta menos CPU. **DoD:** medición antes/después y SIGSTOP. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Healthcheck ApiVersions por /dev/tcp, límite y heap en `base.yml` e `infra.yml` | sano→healthy, SIGSTOP→unhealthy | `pruebas/medir_kafka.sh` | HECHO |

### H1.S2 — Infraestructura versionada
**CA:** el compose del host está en el repo sin secretos. **DoD:** control en verde y en rojo ante falta. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `infra-compose.yml`, `verificar_infra.py`, `comparar-infra.sh`, tests | falla si falta restart o healthcheck | `python3 -I scripts/test_generar_compose.py` | HECHO |

### H1.S3 — Vigía
**CA:** ver H1. **DoD:** pruebas reales con Docker. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `kafka_estado.py`: grupos y atraso sin JVM | ve grupo sin consumidor y atraso contra un broker real | `pruebas/probar_kafka_estado.sh` | HECHO |
| H1.S3.M2 | `vigia.sh`, unidad y timer | apagado, SIGSTOP, política, tope, ajeno, mantenimiento, despliegue, carga, outbox | `pruebas/probar_vigia.sh` | HECHO |

## H2 — Un despliegue fallido no queda clavado
**CA:** Dado un fallo pasajero, se reintenta con tope; dado un sha desplegado, se puede volver al anterior con un comando.
**DoD:** `pruebas/probar_reconstruir.sh` en verde. **Estado:** HECHO

### H2.S1 — Retención, reintento y orden
**CA:** ver H2. **DoD:** prueba del guion real contra un repo de juguete. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `imagenes.sh`, `volver-a.sh`, reintento, orden del esquema, caché Gradle `sharing=locked` | etiquetas sha, retención, vuelta atrás, reintento, sin esquema si falla un front | `pruebas/probar_reconstruir.sh` | HECHO |

## H3 — Entrega
**CA:** quien no vio la sesión instala y revierte. **DoD:** INSTALAR.md, REPORTE.md, PR contra dev. **Estado:** HECHO
### H3.S1 — Documentos
**CA:** comandos exactos. **DoD:** archivos en disco y PR abierto. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | README del host, INSTALAR.md, REPORTE.md, PR | instalación y vuelta atrás escritas | `gh api …/pulls` | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Volúmenes con otro nombre en el host → base vacía | nombres obligatorios sin default; comparar antes de instalar |
| Vigía reinicia algo ajeno | lista blanca por nombre + etiqueta; `--inventario` en seco |
