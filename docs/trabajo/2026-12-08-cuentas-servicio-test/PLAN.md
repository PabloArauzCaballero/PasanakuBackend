# Plan — Cuentas de servicio en TEST y E2E del portal contra el backend real

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (+ espejo PasanakuFrontend) · Predecesor: Kong H1.S3 (A MEDIAS solo por H1.S3.M5, que depende de Pablo: ticket y 4 máquinas)
- Resultado observable: el E2E `test:e2e:test-env` del portal de socios corre en la Mac contra TEST real (`api.aportaya…sslip.io`) con la cuenta SINT-E2E-SOC y queda todo en verde; la billetera del socio deja de dar 503.
- Kill-test: `GET /api/v1/billeteras-de-socio/<socio demo>` con el token de SINT-E2E-SOC responde 503 AP-CU148-02.

## Hallazgos (2026-12-08, corrida en la Mac contra TEST)
- E2E contra TEST: 8 PASS · 2 FAIL · 5 no corrieron (`evidencia/e2e-1-antes.txt`).
- FAIL 1 (ingreso): `apoyo/sesion.ts:31` lee `r.json()` de `POST /sesiones` cuando la página ya navegó → «Response body is not available for a response that was navigated away from». TEST_BUG (carrera del helper); el otro archivo obtuvo token con el mismo helper.
- FAIL 2 (CU-149): 503 AP-CU148-02. Log de nucleo-financiero: `representacion no verificable … causa=sin credencial de servicio hacia publicidad`.
- Causa raíz: `aprovisionar_cuentas_servicio_test.sh --estado` → **ninguna** cuenta de servicio existe en TEST (grupos, entregas, inversiones, garantia, kyc, organizador: `cuenta=no archivo=no`), y el guion no conoce `nucleo-financiero` (rol `SERVICIO_NUCLEO_FINANCIERO`, `sql/60_semillas/10-roles-y-permisos.sql:45`).
- Además el compose de Coolify no propaga `NUCLEO_FINANCIERO_SERVICIO_CLAVE`: `ConfiguracionDeSocios.java` la lee por `@Value` (no por el yml) y `generar_compose.py` solo barre los `${…}` del yml. Patrón existente para esto: `VARIABLES_SIN_PLACEHOLDER` (notificaciones).

## Alcance
- IN: generador del compose (una entrada), guion de aprovisionamiento (una cuenta más), aprovisionar las cuentas en TEST, cargar sus variables en Coolify (app 13), redesplegar, helper `apoyo/sesion.ts` del E2E de TEST.
- OUT: código de los servicios; los guiones no versionados de `/opt/aportaya/bin`; producción.
- Ambigüedades: ninguna de negocio. Las cuentas son sintéticas (teléfonos +5910000900x no asignables), sin datos de personas.

## H1 — El portal de socios verificado contra TEST real
**CA:** Dado TEST con las cuentas de servicio cargadas, cuando corre `test:e2e:test-env` con SINT-E2E-SOC, entonces todos los tests pasan con consola y red limpias.
**DoD:** salida del E2E en verde en `evidencia/`; estado de cuentas con todo `si`; segunda corrida del guion «creadas: 0 · completadas: 0».
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El compose de Coolify propaga `NUCLEO_FINANCIERO_SERVICIO_CLAVE` | La línea aparece en el servicio nucleo-financiero del compose generado | `python3 scripts/generar_compose.py --coolify && grep NUCLEO_FINANCIERO_SERVICIO_CLAVE docker-compose.coolify.yml` → 1 línea | HECHO — línea 794; test_generar_compose 9 OK; límites OK ([evidencia](evidencia/H1.S1.M1-M2.txt)) |
| H1.S1.M2 | El guion de aprovisionamiento conoce `nucleo-financiero` | `--estado` lista la fila de nucleo-financiero | `--estado` en el VPS → fila `[estado] nucleo-financiero SVCNUCLEOFIN rol=existe` | HECHO — fila presente; además `avisar_compose` revisa las 3 variables de las 7 cuentas ([evidencia](evidencia/H1.S1.M1-M2.txt)) |
| H1.S1.M6 | (descubierta; antes M2b) El generador de DDL repara la deriva inversa: único de UNA columna opcional que quedó con `NULLS NOT DISTINCT` de una versión vieja | En una base con la marca vieja, aplicar el esquema nuevo la quita; la segunda aplicación no cambia nada; un correo repetido se sigue rechazando | ensayo en postgres:16 descartable (VPS, `--network none`) → `evidencia/ensayo-deriva-nnd.txt` | HECHO — reproduce el rechazo y lo repara; 17 índices de TEST cubiertos ([evidencia](evidencia/ensayo-deriva-nnd.txt)) |
| H1.S1.M7 | (descubierta; antes M2c) La reparación llega a TEST por el despliegue normal | En TEST `uq_usuario_correo` y los otros 16 quedan sin la marca | consulta `pg_indexes` en TEST → solo los 8 que el repo declara | HECHO — en TEST solo quedan 8 índices NND, todos multi-columna y declarados en el repo; `uq_usuario_correo` = f (`evidencia/H1.S1.M2c-indices-test.txt`) |
| H1.S1.M3 | Las 7 cuentas de servicio existen en TEST | `--estado` da `cuenta=si clave=si asignado=si totp=si archivo=si` para las 7; segunda corrida no crea nada | salida de la corrida y de la segunda corrida (`creadas: 0 · completadas: 0`) | HECHO — primera corrida «creadas: 7», segunda «creadas: 0 · completadas: 0», `--estado` con las 7 filas en `si` (`evidencia/H1.S1.M3-M4-cuentas-y-variables.txt`) |
| H1.S1.M4 | Las variables están en Coolify y llegan a los contenedores | Tras redesplegar, el guion ya no avisa «el contenedor NO recibe …» | `--estado` sin `[aviso]`; despliegue `finished` en ApplicationDeploymentQueue | HECHO — 21 variables cargadas en la app 13, despliegue `finished`, `--estado` con 0 `[aviso]` (misma evidencia) |
| H1.S1.M5 | La billetera del socio responde | `GET /billeteras-de-socio/<socio demo>` con token de SINT-E2E-SOC → 200 | E2E CU-149 o curl con token (sin imprimirlo) → 200 | HECHO — gateway: `GET /api/v1/billeteras-de-socio/<socio demo> 200` ×3 durante el E2E (`evidencia/e2e-3-con-cuentas.txt`) |
| H1.S2.M1 | El helper de sesión del E2E no pierde el cuerpo de `/sesiones` | El ingreso real pasa sin «navigated away» | test `ingreso real` PASS en `test:e2e:test-env` | HECHO — `✓ 1 … ingreso real … (8.2s)` contra TEST ([evidencia](evidencia/e2e-2-helper.txt)) |
| H1.S2.M6 | (descubierta; antes M1b) Un segundo ingreso en la misma corrida no reusa la ventana TOTP | Tras un fallo (worker reiniciado) el ingreso siguiente usa una ventana nueva con ≥3 s de margen | E2E contra TEST: el ingreso del archivo de retiro pasa | HECHO — corrida con `--workers=1`: los dos reingresos tras un fallo pasaron (ingresos 200 en el gateway), sin código reusado (`evidencia/e2e-3-con-cuentas.txt`) |
| H1.S2.M3 | (descubierta) Productos: un rechazo de esquema (400 `AP-VAL-*`, sin `detalle.campo`) en el alta vuelve al campo que está fuera del contrato | Con «Entrega en días» = 31 (contrato 1..30) el 400 pinta `aria-invalid` en ese campo, un solo envío, lo escrito se conserva | test unitario del formulario + E2E `productos: una entrega a 31 días…` PASS contra TEST | HECHO — spec nueva verde (19/19 dirigidos) y E2E `productos: una entrega a 31 días…` PASS contra TEST (`evidencia/H1.S2.M3-M4-specs.txt`, `evidencia/e2e-5-verde.txt`) |
| H1.S2.M4 | (descubierta) Retiro: el portal abre el desafío step-up con el contrato v1 (`{proposito: RETIRO}`), sin campos de atadura que identidad solo admite con `ADMIN` | El desafío devuelve 201 y el retiro sin saldo se rechaza; reintentar con la misma clave no retira | spec del flujo de retiro + E2E `step-up real…` PASS contra TEST | HECHO — spec del flujo de retiro con `{proposito: RETIRO}` verde y E2E `step-up real…` PASS contra TEST (mismas evidencias) |
| H1.S2.M5 | (descubierta, TEST_BUG) La planilla del E2E de importación usa los 8 encabezados de la plantilla del contrato (`PlanillaDeCatalogo`, `descargarPlantillaDeCatalogo`) | Con encabezados válidos y una fila inválida, el servidor responde la vista previa con errores por celda (no 422 AP-CU144-01) | E2E `importación: una planilla con una fila inválida…` PASS contra TEST | HECHO — E2E `importación…` PASS contra TEST (`evidencia/e2e-5-verde.txt`) |
| H1.S2.M2 | El E2E del portal contra TEST en verde | 15/15 PASS (o los que apliquen, ninguno en rojo ni sin correr) | `yarn workspace @aportaya/portal-socios test:e2e:test-env --workers=1` → 0 failed | HECHO — 15 passed, 0 failed, 0 sin correr (`evidencia/e2e-5-verde.txt`); regresión del portal 126/126, lint y tsc en 0 (`evidencia/regresion-portal.txt`) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Al recibir credencial, servicios que hoy fallan cerrado empiezan a llamar de verdad y aparecen errores nuevos | Comportamiento nuevo en TEST | Es lo correcto (TEST debe parecerse a producción); se revisan logs tras el despliegue |
| Una cuenta a medias impide arrancar el servicio («A medias … no arranca») | Servicio caído | Se cargan las 3 variables juntas por servicio y se verifica salud tras desplegar |
