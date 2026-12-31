# Guiones del host de TEST

Los guiones que orquestan TEST viven en `/opt/aportaya/bin/` del VPS Contabo
(`161.97.85.216`) y **no estaban versionados en ningun lado**. El 2026-09-21 las tres
fallas del dia estaban en uno de ellos y nadie podia verlas en una revision: el arreglo
del guard del esquema llevaba cuatro dias escrito en `TEST.md` sin que nadie notara que
jamas se habia aplicado al archivo real.

Aca se versiona lo que se pudo auditar linea por linea. Los demas (`construir.sh`,
`construir-todo.sh`, `construir-fronts.sh`, `construir-movil-web.sh`,
`desplegar-una.sh`, `generar-clientes.sh`) siguen solo en el
host: pasan credenciales de base por `--build-arg` y no entran a un repositorio sin
separarlas antes. **Eso queda pendiente.**

`disparar-despliegue.sh` esta versionado desde 2026-12-30. Se escribio a partir de lo que hace el del host, sin leerlo:
antes de instalarlo, compararlos. `install -m 700 despliegue/host/disparar-despliegue.sh /opt/aportaya/bin/`.

## Avisa cuando la copia del host quedo vieja (desde 2026-10-28)

`reconstruir-si-cambio.sh` **no se instala solo**: corre como root y `test` no exige
revision, asi que instalarse desde la rama seria una consola root para cualquiera que
empuje ahi. Al final de cada corrida compara su copia con la del repo y, si difieren,
deja `AVISO: el guion del host difiere…` en `/opt/aportaya/logs/autodespliegue.log`.
Ademas etiqueta las imagenes de backoffice y web con `aportaya.commit=<sha>` y no despliega
si la etiqueta no es la del commit.

Ver que esta al dia:

```bash
ssh root@161.97.85.216 'grep -c actualizar_guion /opt/aportaya/bin/reconstruir-si-cambio.sh; \
  docker image inspect -f "{{index .Config.Labels \"aportaya.commit\"}}" aportaya/backoffice:test aportaya/web:test'
```

## Instalar

```bash
scp despliegue/host/reconstruir-si-cambio.sh root@161.97.85.216:/tmp/
ssh root@161.97.85.216 'install -m 755 /tmp/reconstruir-si-cambio.sh /opt/aportaya/bin/'
```

Necesita ademas `imagenes.sh` y `volver-a.sh` (ver abajo). No hace falta reiniciar nada: `aportaya-autodespliegue.timer` lo invoca cada dos minutos
y toma la version nueva en la corrida siguiente.

## Que cambia respecto de lo que corre hoy en el host

| # | Antes | Ahora |
| --- | --- | --- |
| 1 | El esquema se reconstruia solo si el commit tocaba `sql/` | Tambien si la imagen no esta en el host (`docker image inspect`) |
| 1b | Solo el esquema se reponia si faltaba (2026-10-29) | Cualquier imagen faltante (gateway, los quince servicios, backoffice, web, movil-web) se reconstruye, y antes de desplegar se verifica que esten las veinte |
| 2 | El movil se construia con `docker build` pelado | Va por `construir-movil-web.sh`, que regenera `clientes/dart` primero |
| 3 | Una falla marcaba el log y **desplegaba igual** | Con una falla no se despliega, y el log dice cuales fueron |
| 4 | Los fronts no conocian `packages/tutoriales` | Entra en el disparador, junto con `ui` y `tokens` |
| 5 | Un cambio de contrato no tocaba el movil | Un cambio en `servicios/*/openapi/` lo reconstruye |
| 6 | La app web de TEST salia sin «Simular carga» y nadie se enteraba | Se le pasa `PAGOS_DE_PRUEBA=true` a `construir-movil-web.sh` y, si la imagen sale sin el boton, el log lo avisa. **Paso a mano:** ese guion no esta en el repositorio; a su `docker build` hay que agregarle `--build-arg PAGOS_DE_PRUEBA=true` |

Los cinco primeros salen de fallas medidas, no de prolijidad. El detalle de cada una esta en
`despliegue/TEST.md` y en los comentarios del propio guion.

## Lo que sigue sin estar cubierto

- Los otros nueve guiones del host, por lo de las credenciales.
- `clientes/dart` y `clientes/angular` no se versionan (ADR-016) y se generan en el host:
  si el VPS se pierde, se regeneran, pero nada avisa cuando quedan viejos salvo que el
  build falle.
- Nada vigila que la imagen desplegada corresponda al commit desplegado. Hoy se compara
  a mano: `docker images --filter reference=aportaya/*:test` contra la hora del despliegue.

## Vigía, retención de imágenes e infraestructura versionada (desde 2026-12-24)

Instalación y vuelta atrás, paso a paso: `docs/trabajo/2026-12-24-vigia-host/INSTALAR.md`.

| Archivo | Qué hace |
| --- | --- |
| `vigia.sh` + `aportaya-vigia.{service,timer}` | Cada minuto: arranca lo apagado, reinicia lo unhealthy de a uno, repone la política de reinicio, mira Kafka y outbox. `--inventario` no toca nada |
| `kafka_estado.py` | Grupos sin consumidor y atraso creciente, sin JVM |
| `imagenes.sh`, `volver-a.sh` | Etiqueta por sha, retención y vuelta atrás |
| `infra-compose.yml` | PostgreSQL, PgBouncer, MinIO, Redis y Kafka del host, sin secretos |
| `verificar_infra.py` | Falla si un servicio queda sin reinicio o sin healthcheck |

### Comparar la infraestructura antes de instalarla

El archivo del repo **no se leyó del host**: se reconstruyó desde `despliegue/compose/base.yml` y
`despliegue/TEST.md`. Antes de instalarlo:

```bash
comparar-infra.sh /opt/aportaya/infra/docker-compose.yml infra-compose.yml --env-file /opt/aportaya/infra/.env
```

Muestra el diff de `docker compose config` de los dos, con claves y usuarios tapados. Un volumen con otro nombre
levanta una base vacía.

### Pruebas (Docker de una máquina descartable, nunca el host)

```bash
despliegue/host/pruebas/medir_kafka.sh <dir>          # costo del healthcheck y broker colgado
despliegue/host/pruebas/probar_kafka_estado.sh <dir>  # el mismo <dir>
despliegue/host/pruebas/probar_vigia.sh <dir-nuevo>
despliegue/host/pruebas/probar_reconstruir.sh <dir-nuevo>
```
