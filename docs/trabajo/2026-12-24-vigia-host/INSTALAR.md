# Instalar el vigía, el autodespliegue nuevo y la infraestructura versionada en el host de TEST

Nada de esto se aplicó al host. Se hace **después de fusionar**, desde una copia local del commit fusionado.
Cada bloque tiene su vuelta atrás. `H=root@161.97.85.216`.

## 0 · Antes de tocar nada (solo lectura)

```bash
H=root@161.97.85.216
# Nombres, carpeta del compose y política de la infraestructura real
ssh $H 'for c in aportaya-postgres aportaya-pgbouncer aportaya-minio aportaya-redis aportaya-kafka; do
  docker inspect -f "{{.Name}} restart={{.HostConfig.RestartPolicy.Name}} dir={{index .Config.Labels \"com.docker.compose.project.working_dir\"}} proyecto={{index .Config.Labels \"com.docker.compose.project\"}} volumenes={{range .Mounts}}{{.Name}}:{{.Destination}} {{end}}" $c; done'
# La consulta de la cola de Coolify que usa el vigía (debe imprimir COLA=0 sin despliegues)
ssh $H "docker exec coolify php artisan tinker --execute=\"echo 'COLA='.\\\\App\\\\Models\\\\ApplicationDeploymentQueue::whereIn('application_id',\\\\App\\\\Models\\\\Application::where('name','like','aportaya%')->pluck('id')->push(13)->map(fn(\\\$i)=>(string)\\\$i))->whereIn('status',['in_progress','queued'])->where('updated_at','>',now()->subHours(2))->count();\""
ssh $H 'nproc; cat /proc/loadavg; df -h /var/lib/docker; python3 --version; command -v flock'
```

Si la carpeta no es `/opt/aportaya/infra` o los nombres difieren: ajustar `VIGIA_INFRA_DIR` / `VIGIA_INFRA` en
`/opt/aportaya/vigia.env` (paso 2). `VIGIA_INFRA_DIR` admite varias carpetas separadas por espacio; en TEST la base y
Redis viven en otras dos. **`VIGIA_CARGA_MAX=18` no sirve en TEST**: la carga normal es 20-80 y el vigía nunca actuaría;
quedó en 100. Si la consulta de Coolify no imprime `COLA=…`, el vigía **solo actuará sobre
la infraestructura** y lo avisará.

## 1 · Autodespliegue con retención y reintento

> Al instalarlo, un sha que hoy esté marcado como fallido **se reintenta enseguida**.

```bash
ssh $H 'systemctl stop aportaya-autodespliegue.timer && mkdir -p /opt/aportaya/respaldos/pre-n2 &&
  cp -a /opt/aportaya/bin/. /opt/aportaya/respaldos/pre-n2/'
ssh $H 'systemctl is-active aportaya-autodespliegue.service || true'   # esperar a que no diga «activating»
scp despliegue/host/{imagenes.sh,volver-a.sh,reconstruir-si-cambio.sh,registrar-operacion.sh} $H:/tmp/
ssh $H 'cd /tmp && install -m 644 imagenes.sh /opt/aportaya/bin/ &&
  install -m 755 volver-a.sh reconstruir-si-cambio.sh registrar-operacion.sh /opt/aportaya/bin/ &&
  systemctl start aportaya-autodespliegue.timer'
ssh $H 'tail -n 30 /opt/aportaya/logs/autodespliegue.log'
```

Variables opcionales (en la unidad del autodespliegue, `systemctl edit`): `APORTAYA_CONSERVAR` (3),
`APORTAYA_TOPE_CONSTRUCCION` (3), `APORTAYA_ESQUEMA_PRIMERO=1` (orden anterior; usarlo si
`generar-clientes.sh` falla por falta del esquema nuevo).

**Vuelta atrás del guion:**
```bash
ssh $H 'cp /opt/aportaya/respaldos/pre-n2/reconstruir-si-cambio.sh /opt/aportaya/bin/'
```

**Vuelta atrás de una versión desplegada** (disponible desde el primer despliegue con el guion nuevo):
```bash
ssh $H '/opt/aportaya/bin/volver-a.sh --listar'
ssh $H '/opt/aportaya/bin/volver-a.sh --anterior'        # o: volver-a.sh <sha>
```

## 2 · Vigía

```bash
scp despliegue/host/{vigia.sh,kafka_estado.py} $H:/tmp/
scp despliegue/host/aportaya-vigia.{service,timer} $H:/tmp/
ssh $H 'cd /tmp && install -m 755 vigia.sh kafka_estado.py /opt/aportaya/bin/ &&
  install -m 644 aportaya-vigia.service aportaya-vigia.timer /etc/systemd/system/ && systemctl daemon-reload'
ssh $H '/opt/aportaya/bin/vigia.sh --inventario'
```

El inventario debe listar los 5 de infraestructura en `fase 1`, identidad en `fase 2`, el resto en `fase 3` y el
gateway en `fase 4`, **y nada de otro proyecto**. Recién entonces:

```bash
ssh $H 'systemctl enable --now aportaya-vigia.timer'
ssh $H 'journalctl -u aportaya-vigia.service -n 50; tail -n 50 /opt/aportaya/logs/vigia.log'
```

Ajustes en `/opt/aportaya/vigia.env` (600, root): `VIGIA_CARGA_MAX` (18), `VIGIA_MAX_POR_HORA` (3),
`VIGIA_UNHEALTHY_SEG` (180), `VIGIA_OUTBOX_MINUTOS` (10), `VIGIA_ATRASO_UMBRAL` (100),
`VIGIA_AVISAR_REGISTRO=0` para no escribir en el historial de despliegues.

**Apagar algo a propósito** (si no, el vigía lo vuelve a levantar):
```bash
ssh $H 'touch /opt/aportaya/vigia/mantenimiento'                          # todo
ssh $H 'touch /opt/aportaya/vigia/mantenimiento.d/aportaya-kafka'          # un servicio
ssh $H 'mv /opt/aportaya/vigia/mantenimiento /opt/aportaya/vigia/mantenimiento.off'   # reanudar
```

**Vuelta atrás:**
```bash
ssh $H 'systemctl disable --now aportaya-vigia.timer'
```

## 3 · Infraestructura versionada (recrea contenedores: hay corte)

```bash
ssh $H 'cp -a /opt/aportaya/infra /opt/aportaya/respaldos/pre-n2/infra'
scp despliegue/host/infra-compose.yml despliegue/host/comparar-infra.sh $H:/tmp/
# .env junto al compose, con los valores REALES del paso 0 (nunca al repositorio):
#   INFRA_PROYECTO  VOLUMEN_PG  VOLUMEN_MINIO  VOLUMEN_KAFKA  KAFKA_CLUSTER_ID
#   BD_USUARIO_ADMIN  BD_CLAVE_ADMIN  ARCHIVOS_USUARIO  ARCHIVOS_CLAVE
#   y si difieren: IMAGEN_PG IMAGEN_PGBOUNCER IMAGEN_MINIO KAFKA_LOG_DIRS KAFKA_MEMORIA KAFKA_HEAP_OPTS
ssh $H 'chmod 600 /opt/aportaya/infra/.env &&
  bash /tmp/comparar-infra.sh /opt/aportaya/infra/docker-compose.yml /tmp/infra-compose.yml --env-file /opt/aportaya/infra/.env'
```

**No seguir** si el diff muestra distinto: nombre de volumen o ruta montada, `CLUSTER_ID`, `KAFKA_LOG_DIRS`,
imagen/versión, red, un puerto publicado o una variable que el host tiene y el repo no. Primero se corrige el
archivo del repo o el `.env`. Con el respaldo de PostgreSQL al día:

```bash
ssh $H 'cp /tmp/infra-compose.yml /opt/aportaya/infra/docker-compose.yml &&
  cd /opt/aportaya/infra && touch /opt/aportaya/vigia/mantenimiento && docker compose up -d --wait &&
  mv /opt/aportaya/vigia/mantenimiento /opt/aportaya/vigia/mantenimiento.off'
```

**Vuelta atrás:**
```bash
ssh $H 'cp /opt/aportaya/respaldos/pre-n2/infra/docker-compose.yml /opt/aportaya/infra/ &&
  cd /opt/aportaya/infra && docker compose up -d'
```

## 4 · Limpieza de Coolify

Las imágenes llevan `coolify.managed=true` y las anclas (`aportaya-ancla-*`, contenedores creados y nunca
arrancados) `coolify.managed=false`. Un `docker container prune` **sin filtro** borraría las anclas: revisar qué
corre la limpieza programada del servidor. No borrarlas a mano.
