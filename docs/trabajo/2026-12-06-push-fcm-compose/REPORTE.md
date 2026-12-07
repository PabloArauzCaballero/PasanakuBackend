> **AVANCE: 4 / 5 — 80,0 %.**

# Reporte — el compose pasa las variables de FCM a `notificaciones`

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/push-fcm-compose`
- Peldaño de evidencia alcanzado: `TESTED` para el generador y el compose (test del generador, `docker compose config` y verificadores en verde); el arranque de `notificaciones` no se ejercitó en runtime.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `docker-compose.coolify.yml` declara las 5 variables en `notificaciones`: `HABILITADO:-false`, `PROVEEDOR:-simulado`, `FCM_PROYECTO/CUENTA/CLAVEPRIVADA:-` vacías | `docker compose -f docker-compose.coolify.yml config \| grep PUSH` | PASS: `HABILITADO: "false"`, `PROVEEDOR: simulado`, tres credenciales `""`, sin avisos de variable sin definir |
| H1.S1.M2 | Test del generador de las 5 variables | `python3 -I scripts/test_generar_compose.py` | PASS: 9 tests OK (`evidencia/test-generar-compose.txt`) |
| H1.S2.M1 | Generadores sin diff ajeno y verificadores | `generar_ddl generar_semillas generar_catalogo_operaciones generar_postman generar_gateway inyectar_metadata`, `catalogo_de_datos --escribir`, `verificar_seguridad.py`, `verificar_boveda.py`, `docker compose -f docker-compose.coolify.yml config -q` | PASS: exit 0; `git status` solo con los archivos del alcance; seguridad y bóveda «TODO OK»; config exit 0 |
| H1.S3.M1 | `despliegue/TEST.md` documenta las 5 variables, la ruta de la cuenta de servicio (modo 600), la extracción con `jq` sin imprimir y iOS por FCM | `git diff despliegue/TEST.md` | PASS |

## A medias
### H1.S1.M3 — Arranque con interruptor apagado y credenciales vacías
- Qué anda: por lectura de `ConfiguracionDePush.java`, con `habilitado=false` se devuelve `ProveedorDePushSimulado` antes de leer cualquier credencial; el compose entrega `false` y vacías.
- Qué no anda: nada conocido; no se ejecutó el contexto de Spring ni el contenedor.
- Qué falta exactamente: arrancar `notificaciones` con este compose (interruptor apagado) y mirar el log, y luego con el interruptor encendido y las tres credenciales cargadas en Coolify.
- Dónde quedó: sin código pendiente; rama pusheada.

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
- Arranque real del servicio y envío real por FCM; CI del PR.
- El compose de desarrollo (`despliegue/compose/servicios.yml`) está en `.gitignore`: se regenera local, no entra al PR; sus líneas se vieron en la salida del generador (`HABILITADO: "false"`, `PROVEEDOR: "simulado"`, credenciales sin valor).

## Desvíos del plan
- `variables_de` solo declara lo que el `application.yml` nombra con `${VAR}`; estas variables se enlazan por enlace relajado y no figuran, así que se agregó `VARIABLES_SIN_PLACEHOLDER` en el generador (sin tocar `application.yml`).
- Trabajado en un worktree aparte porque el árbol principal tiene un cambio local ajeno en `gradlew.bat` que no se tocó.

## Riesgos residuales
- Credenciales con `${VAR:-}` vacío: encendido con credenciales vacías, `getRequiredProperty` no falla por ausencia; el error aparecería al firmar. Mitigado por la documentación del orden de carga.

## Decisiones y ambigüedades
- Credenciales con `:-` vacío y no `${VAR}` a secas, siguiendo las cuentas de servicio vecinas (con `${VAR}` Coolify las pediría siempre). Sin ambigüedades abiertas.
