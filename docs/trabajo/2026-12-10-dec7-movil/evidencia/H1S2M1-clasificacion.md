# Clasificación de la campaña local (dec7) — salida base en `H1S2M1-campania-base.txt`

Stack local (`levantar.sh`, proxy por prefijo como sustituto declarado de Kong), datos sintéticos, `campania_todo.py` sin modificar.
Resultado: **0 respuestas 5xx** (22×200, 2×201, 4×400, 4×401, 10×404, 4×410, 18×422).

| Respuesta | Pasos | Clase | Causa verificada |
|---|---|---|---|
| 404 `POST /organizadores/postulaciones`, `/turnos/permutas`, `/grupos/{id}/sorteo` | CU-90, CU-62, CU-60 | TEST_BUG (guion viejo) | esas rutas no existen en los OpenAPI vigentes (`grep` sobre `servicios/*/openapi`: 0 coincidencias de postulaciones/permutas); el organizador entra por D25 y la permuta ya no existe |
| 404 `GET /publico/sorteos//verificacion` | CU-61 | TEST_BUG | el guion no obtuvo id de sorteo (depende del 404 anterior) |
| 410 `AP-CU21-11` | `cobrarAporte` | esperado (D28) | cobro directo retirado: el aporte entra por recarga/pago de la pasarela |
| 401 `POST /entregas` | CU-22 | TEST_BUG | sin token: USR8/USR9 no inician sesión (422) |
| 422 en login USR8/9/91 | operadores | TEST_BUG | exigen TOTP real; el guion manda `000000` |
| 422 `AP-CU10-05`, `AP-CU12-02`, `AP-CU11-01`, `AP-CU64-01`, `AP-CU63-06`, `AP-CU68-16` | CU-10/12/11/64/63/68 | respuesta de contrato (negativos) | códigos documentados en contrato; causas de fondo ya registradas (B8 alias, B10 tarifas) en el plan de campaña |
| 400 `AP-VAL-01/02` | CU-20, CU-64 | TEST_BUG | cuerpos del guion anteriores al contrato vigente |

No cubierto: los guiones `h2_*`/`h3_*` no se reescribieron; los caminos vigentes de organizador, aporte y recarga se demostraron en dec3/dec6 (H7.S1.M3, H7.S2.M1, recarga). Las imágenes de los servicios se construyeron con `./gradlew` de esta rama dentro de `verificar`.
