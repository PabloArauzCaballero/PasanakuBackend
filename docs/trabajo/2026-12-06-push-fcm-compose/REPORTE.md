> **AVANCE: 5 / 5 — 100,0 %.**

# Reporte — el compose pasa las variables de FCM a `notificaciones`

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/push-fcm-compose`
- Peldaño de evidencia alcanzado: `TESTED` para el generador y el compose (test del generador, `docker compose config` y verificadores en verde); el arranque de `notificaciones` se ejercitó en runtime (jar real y `ArranqueConPushTest`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `docker-compose.coolify.yml` declara las 5 variables en `notificaciones`: `HABILITADO:-false`, `PROVEEDOR:-simulado`, `FCM_PROYECTO/CUENTA/CLAVEPRIVADA:-` vacías | `docker compose -f docker-compose.coolify.yml config \| grep PUSH` | PASS: `HABILITADO: "false"`, `PROVEEDOR: simulado`, tres credenciales `""`, sin avisos de variable sin definir |
| H1.S1.M2 | Test del generador de las 5 variables | `python3 -I scripts/test_generar_compose.py` | PASS: 9 tests OK (`evidencia/test-generar-compose.txt`) |
| H1.S1.M3 | `notificaciones` arranca con `habilitado=false` y credenciales FCM vacías (proveedor simulado); con `habilitado=true` sin credenciales NO arranca (regla 90.3.4) | `./gradlew :servicios:notificaciones:integrationTest --tests '*ArranqueConPushTest'` + jar real con las variables de entorno | PASS: 4 tests/0 fallos; jar: apagado → «Started Aplicacion», Tomcat arriba (cortado a los 40 s por timeout, exit 124); encendido y credenciales vacías → «Application run failed», exit 1; encendido y variables ausentes → `Required key 'aportaya.notificaciones.push.fcm.proyecto' not found`, exit 1. Sin secretos en la salida: [evidencia](./evidencia/arranque-real-push.txt) |
| H1.S2.M1 | Generadores sin diff ajeno y verificadores | `generar_ddl generar_semillas generar_catalogo_operaciones generar_postman generar_gateway inyectar_metadata`, `catalogo_de_datos --escribir`, `verificar_seguridad.py`, `verificar_boveda.py`, `docker compose -f docker-compose.coolify.yml config -q` | PASS: exit 0; `git status` solo con los archivos del alcance; seguridad y bóveda «TODO OK»; config exit 0 |
| H1.S3.M1 | `despliegue/TEST.md` documenta las 5 variables, la ruta de la cuenta de servicio (modo 600), la extracción con `jq` sin imprimir y iOS por FCM | `git diff despliegue/TEST.md` | PASS |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Cargar las 5 variables en Coolify | TODO | Pablo, desde `/opt/aportaya/firebase-cuenta-servicio.json` en el VPS de TEST |
| Encender el push real y enviar uno | TODO | Lo anterior y un token de dispositivo real |

## Evidencia
```text
python3 -I scripts/test_generar_compose.py
Ran 9 tests ... OK
docker compose -f docker-compose.coolify.yml config -q  -> exit 0
```

## No cubierto
- Envío real por FCM; arranque con credenciales REALES (el caso encendido con cuenta de servicio válida); arranque desde el contenedor del compose (se probó el jar con las mismas variables); CI del PR.
- El compose de desarrollo (`despliegue/compose/servicios.yml`) está en `.gitignore`: se regenera local, no entra al PR; sus líneas se vieron en la salida del generador (`HABILITADO: "false"`, `PROVEEDOR: "simulado"`, credenciales sin valor).

## Desvíos del plan
- `variables_de` solo declara lo que el `application.yml` nombra con `${VAR}`; estas variables se enlazan por enlace relajado y no figuran, así que se agregó `VARIABLES_SIN_PLACEHOLDER` en el generador (sin tocar `application.yml`).
- Trabajado en un worktree aparte porque el árbol principal tiene un cambio local ajeno en `gradlew.bat` que no se tocó.

## Riesgos residuales
- Con el interruptor encendido y credenciales vacías el servicio SÍ falla al arrancar (verificado), pero por PEM inválido de la clave, no por un mensaje de «falta credencial»; con las variables ausentes sale `Required key … not found`. Ambos tumban el arranque y no imprimen valores (`[PROTEGIDO]`). Corrección del texto previo: antes se creía que fallaría recién al firmar.
- (superado: ver el primer punto de esta sección)

## Decisiones y ambigüedades
- Credenciales con `:-` vacío y no `${VAR}` a secas, siguiendo las cuentas de servicio vecinas (con `${VAR}` Coolify las pediría siempre). Sin ambigüedades abiertas.
