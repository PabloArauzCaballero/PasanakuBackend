# Servidor simulado, para revisar los guiones sin tocar TEST

Monta en `/opt/aportaya` una máquina con PostgreSQL real, los datos sintéticos de desarrollo y el esquema real de las dos versiones. Docker, Coolify, Kafka, systemd, GitHub y el despliegue son dobles: no se construyen imágenes ni se levantan servicios.

`bash todo.sh a2d579fdc6 <código del pase> <commit de los guiones> <carpeta de salidas>` corre todo, en unos 20 minutos. Hace falta Docker y Python. `desarmar.sh` lo borra.

`paralelo.sh <versión vieja> <código del pase> <commit de los guiones> <carpeta de salidas> <carpeta de trabajo>` hace lo mismo en seis servidores simulados a la vez, **cada uno sin red** (`unshare -n`), con su Docker, sus procesos y su `/opt`. Tarda unos 12 minutos. Las líneas empiezan con `bien` o `MAL`. **Se niega a correr si ya existe un `/opt/aportaya` que no es suyo.**

| Archivo | Qué prueba |
|---|---|
| `fallas.sh` | Correo, Coolify, Kafka, consultas y respaldos rotos |
| `serie-de-cortes.sh` | `kill -9` en cada comando que cambia algo, y repetir la etapa |
| `frenos.sh` | Una falla por vez, y que la etapa diga `PARAR` |
| `volumen.sh` | El paso 4-B: la base con otro volumen, protegida o no, y el archivo de un pase anterior. Lo llama `frenos.sh` |
| `revision.sh` | Lo que pidió la revisión del 27/12: Kafka caído, un cargo cambiado, la hora, reabrir con `comprobar`, reinicios y listas simuladas. Con los guiones `7cbbb9e93` da `MAL` donde estaba la falla |

Sin red, `preparar` suma un `PARAR`: el ensayo sobre una copia (3-B) no puede construir su imagen. Para ese, usar `todo.sh`. En `preparar` hay cuatro `PARAR` propios del simulador, y ninguno es del guion:

| Bloque | Por qué para acá y no en TEST |
|---|---|
| Corrida completa del CI | El simulador contesta siempre que no hay ninguna, para no depender de lo que haya en GitHub ese día |
| Un token por cada cuenta | No hay servicio de identidad: el doble no entrega tokens |
| Administradores sin ficha de personal | Los datos de demostración traen dos administradores sin ficha; TEST tiene además los dos nuevos con ficha (`6\|4`) |
| Fondos de garantía | Los datos de demostración traen un fondo; en TEST no hay ninguno |

`Coolify` simulado tiene las variables que hay hoy en TEST (sin `APORTAYA_RETENCION_VENCIMIENTO_CRON`). El `prometheus.yml` de la carpeta de la aplicación arranca atrasado a propósito, para que `desplegar` tenga que copiarlo. `caido.sh`, `borrado.sh` y `paralelo.sh` no los corre `todo.sh`.
