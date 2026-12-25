# Ensayo de caos

`bash despliegue/ensayos/caos/correr.sh dev 30`

| Archivo | Qué hace |
|---|---|
| `correr.sh` | Todo, de cero |
| `construir_imagenes_rapido.sh` | Jar una vez en el host + etapa `runtime` de `despliegue/Dockerfile` |
| `arriba.sh` / `reanudar.sh` | Stack completo vía `arranque_completo.sh` con 0,5 CPU y 512 MB, como TEST |
| `entorno.sh`, `limites-test.yml`, `infra-caos.yml`, `sin-minio.yml` | Lo único que se le cambia al compose desplegado |
| `caos.py` | Los casos, la carga sostenida y la tabla |
| `rafaga.py` | Ingresos simultáneos contra `identidad` (memoria) |

Casos: `kafka-5min kafka-ausente postgres pgbouncer redis identidad consumidor todo`, y `carga <min>`.
Se pueden correr sueltos con el stack arriba: `D3_DIR=... CAOS_ETIQUETA=dev python3 caos.py redis`.

«Recuperó solo» = el guion no hizo nada más que devolver la dependencia que había quitado, y en menos de 10 minutos
quedaron todos sanos, el outbox sin `PENDIENTE`/`TOMADO`, sin atraso ni grupos sin consumidor.

No cubre: MinIO real (si la imagen no está, relleno), Kafka con réplicas, el proxy de Coolify, ni caídas del host.
