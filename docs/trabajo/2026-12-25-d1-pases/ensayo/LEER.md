# Levantar el ensayo del pase

Base con el esquema y las semillas de `test`, y encima el código de `dev`: 17 servicios, Kong, PgBouncer, Kafka, Redis, MinIO y
Prometheus en Docker. Necesita 16 GB de memoria, JDK 21 y Python 3. **Solo en un contenedor descartable, nunca en un servidor.**

```bash
bash docs/trabajo/2026-12-25-d1-pases/ensayo/todo.sh <carpeta-fuera-del-repo> [commit-viejo] [commit-nuevo]
```

Por omisión compara `origin/test` con `origin/dev`. La primera vez tarda unos 25 minutos: compila las dos versiones. Al terminar
deja arriba el código **nuevo**, con el gateway en `http://127.0.0.1:18080`. Con otro par de commits, usar otra carpeta.

| Quiero | Comando |
|---|---|
| Solo comprobar los datos (80 segundos, sin compilar) | `bash ensayo/datos.sh origin/test origin/dev <salida>` |
| Crear una persona sintética y probar el ingreso | `D3_DIR=<carpeta>/d3 <carpeta>/venv/bin/python ensayo/ejercicio.py <carpeta>/w-nuevo prueba` |
| Alta de cliente completa y un rol a personal | primero `ensayo/cuenta-kyc.py` y recrear `kyc`; después `ensayo/alta.py`, los dos como `ejercicio.py` |
| Ensayar la vuelta atrás | `bash ensayo/todo.sh <carpeta> --solo vuelta` |
| Actualizar Kafka con todo arriba, ida y vuelta | `bash ensayo/kafka.sh <carpeta> <infra.yml nuevo>`; después, `bash ensayo/kafka-trafico.sh` |
| Bajar todo | `bash ensayo/todo.sh <carpeta> --solo bajar` |

Los secretos son sintéticos y quedan en `<carpeta>/d3/entorno.env`, fuera del repositorio.
