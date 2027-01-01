# Servidor simulado, para revisar los guiones sin tocar TEST

Monta en `/opt/aportaya` una máquina con PostgreSQL real, los datos sintéticos de desarrollo y el esquema real de las dos versiones. Docker, Coolify, Kafka, systemd, GitHub y el despliegue son dobles: no se construyen imágenes ni se levantan servicios.

`bash todo.sh a2d579fdc6 <código del pase> <commit de los guiones> <carpeta de salidas>` corre todo, en unos 20 minutos. Hace falta Docker y Python. `desarmar.sh` lo borra.

`paralelo.sh <versión vieja> <código del pase> <commit de los guiones> <carpeta de salidas> <carpeta de trabajo>` hace lo mismo en seis servidores simulados a la vez, **cada uno sin red** (`unshare -n`), con su Docker, sus procesos y su `/opt`. Tarda unos 12 minutos. Las líneas empiezan con `bien` o `MAL`. **Se niega a correr si ya existe un `/opt/aportaya` que no es suyo.**

| Archivo | Qué prueba |
|---|---|
| `fallas.sh` | Correo, Coolify, Kafka, consultas y respaldos rotos |
| `serie-de-cortes.sh` | `kill -9` en cada comando que cambia algo, y repetir la etapa |
| `frenos.sh` | Una falla por vez, y que la etapa diga `PARAR` |
| `revision.sh` | Lo que pidió la revisión del 27/12: Kafka caído, un cargo cambiado, la hora, reabrir con `comprobar`, reinicios y listas simuladas. Con los guiones `7cbbb9e93` da `MAL` donde estaba la falla |

Sin red, `preparar` suma un `PARAR`: el ensayo sobre una copia (3-B) no puede construir su imagen. Para ese, usar `todo.sh`. En `preparar` hay cuatro `PARAR` propios del simulador: la corrida del CI, los tokens de las cuentas y dos de los datos de demostración.
