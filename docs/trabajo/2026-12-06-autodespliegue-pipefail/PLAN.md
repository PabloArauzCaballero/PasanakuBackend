# Plan — El autodespliegue de TEST salteaba Kong y los fronts en commits grandes

- Fecha: 2026-12-06 · Repos afectados: PasanakuBackend (rama de sincronización dev → test, PR #694) · Predecesor: PR #684
- Resultado observable: tras un push a `test` que toca `despliegue/kong/` o los fronts, el host de TEST reconstruye esas imágenes aunque el commit cambie miles de archivos.
- Kill-test: en el host, con la lista de cambios ade64a955 → 69fa42bb1 (1735 archivos), `TODO_O '^despliegue/kong/'` responde que no.

## Hallazgos (2026-12-06, TEST 69fa42b)
- `despliegue/host/reconstruir-si-cambio.sh:16` corre con `set -uo pipefail`.
- `:118` `TODO_O() { … || echo "$CAMBIOS" | grep -qE "$1"; }` y `:175` (troncal) usan `echo | grep -q`. `grep -q` termina en la primera coincidencia, `echo` recibe SIGPIPE y con `pipefail` la tubería falla: falso negativo.
- Reproducido en el host: tres corridas `NO` con la coincidencia en la línea 333 de la lista (`evidencia/reproduccion.txt`).
- Efecto adicional medido con el guion corregido: la condición troncal también daba falso negativo (10 coincidencias), así que 8 de los 15 servicios quedaron con `plataforma/` vieja.
- Efecto: el despliegue de 69fa42b (#684) reconstruyó 7 servicios, pero no Kong (imagen del 2026-12-05 10:00, sin la ruta `/api/v1/conversaciones` → 404 «no Route matched») ni los clientes, los fronts ni el móvil.

## Alcance
- IN: las dos tuberías `echo "$CAMBIOS" | grep -q…` del guion; instalar el guion en el host desde `origin/test`; forzar la reconstrucción de lo salteado.
- OUT: cualquier otro cambio del guion; las colas muertas faltantes (se crean con `crear-topicos.sh`, sin código).
- Ambigüedades: ninguna.

## H1 — El autodespliegue reconstruye lo que el commit toca
**CA:** Dado un commit grande que toca `despliegue/kong/`, cuando corre el temporizador, entonces se construye `aportaya/kong:test`.
**DoD:** reproducción con el guion corregido responde SI; despliegue en TEST con la ruta de conversaciones respondiendo 401 sin sesión.
**Estado:** HECHO

### H1.S1 — Corrección y despliegue
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reemplazar las dos tuberías por `grep -qE … <<< "$CAMBIOS"` | con la lista de 1735 archivos, `TODO_O '^despliegue/kong/'` → SI | `bash` en el host con la función corregida (evidencia/correccion.txt) | HECHO — kong SI ×3, backoffice SI, control negativo NO, troncal SI (10 archivos de `plataforma/comun-*`: debían rehacerse los 15 servicios y se rehicieron 7) |
| H1.S1.M2 | Instalar el guion en el host desde `origin/test` y apuntar `ultimo-construido` a ade64a955 | el host corre el guion de test | `cmp` entre `git show origin/test:…` y `/opt/aportaya/bin/…` | HECHO — instalado tras el merge de #694 (5cc62d5df), `cmp` iguales, marca en ade64a955, temporizador activo · `evidencia/instalacion.txt` |
| H1.S1.M3 | Despliegue con Kong y fronts reconstruidos | `/api/v1/conversaciones` sin sesión → 401 | `curl -o /dev/null -w '%{http_code}'` | HECHO — corrida de 551ffc8 «listo»; web y backoffice reconstruidas y recreadas; `/api/v1/conversaciones` sin sesión → 401 (`evidencia/despliegue-551ffc8.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Reconstruir todo tarda (~1 h: clientes + móvil) | TEST con Kong viejo mientras tanto | se hace en la misma tanda del PR #694 |
