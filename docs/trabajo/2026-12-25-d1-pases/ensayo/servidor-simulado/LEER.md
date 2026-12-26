# Servidor simulado, para revisar los guiones sin tocar TEST

Monta en `/opt/aportaya` una máquina con PostgreSQL real, los datos sintéticos de desarrollo y el esquema real de las dos versiones. Docker, Coolify, Kafka, systemd, GitHub y el despliegue son dobles: no se construyen imágenes ni se levantan servicios.

`bash todo.sh 2cb096d08 <código del pase> <commit de los guiones> <carpeta de salidas>` corre todo, en unos 20 minutos. Hace falta Docker y Python. `desarmar.sh` lo borra. **Se niega a correr si ya existe un `/opt/aportaya` que no es suyo.**

| Archivo | Qué prueba |
|---|---|
| `fallas.sh` | Correo, Coolify, Kafka, consultas y respaldos rotos |
| `serie-de-cortes.sh` | `kill -9` en cada comando que cambia algo, y repetir la etapa |
| `frenos.sh` | Una falla por vez, y que la etapa diga `PARAR` |

En `preparar` hay cuatro `PARAR` propios del simulador: la corrida del CI, los tokens de las cuentas y dos de los datos de demostración.
