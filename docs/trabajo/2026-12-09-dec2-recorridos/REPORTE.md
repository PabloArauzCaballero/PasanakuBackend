> **AVANCE: 5 / 9 — 55,6 %.** (microtareas de este plan; en los planes de origen se cerraron 3 filas: tableros H4.S1.M8, H4.S2.M3 y portal-socios H2.S1.M4)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-recorridos-20261209`
- Peldaño de evidencia: stack local `VERIFIED` (8 servicios + publicidad en UP, login real) · tableros financiero y portal-socios retiro `VERIFIED` en runtime contra el stack local (no `REGRESSION_VERIFIED`: sin regresión completa).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Base `pasanaku` con 489 tablas, semillas y dev (dev corrido 2×) | `psql -f sql/aplicar.sql`, `sembrar.sql`, `sembrar_dev.sql` | PASS · `evidencia/H1S1M1-*.txt`, `H1-stack-salud.txt` |
| H1.S1.M2 | Kafka arriba; auditoría consume `*.indicador_calculado` | `levantar.sh` | PASS |
| H1.S1.M3 | identidad, aportes, cumplimiento, organizador, grupos, nucleo-financiero, auditoria, entregas (+ publicidad) en UP, SIN gateway Kong | `curl /actuator/health/readiness` | PASS · `evidencia/H1-stack-salud.txt` |
| H2.S1.M1 | Tablero financiero: pantalla = API = `indicador_kpi` = consulta SQL a `grupos.turno`; suprimidos por privacidad sin cifra; 3 viewports × 2 temas miradas; red/consola limpias | `yarn playwright test -c playwright.real.config.ts tableros` | PASS · `evidencia/tableros/` (trace, capturas) |
| H2.S2.M1 | Portal del socio: retiro con segundo factor, 3/3 contra backend local real | `yarn playwright test -c playwright.local-env.config.ts` | PASS · `evidencia/portal-socios/` |

## A medias
### H2.S1.M2 — Tablero comercial y de sistemas
- Qué anda: el admin (sin `TABLERO_COMERCIAL_VER`) no abre el tablero ni consulta `/indicadores` (PASS, capturas y trace).
- Qué no anda: ningún operador sembrado tiene COMERCIAL/EXECUTIVE_READONLY; asignarlo da 422 `AP-CU08-10` (los operadores de dev no tienen `usuario_interno`) — `evidencia/tableros/asignar-comercial-AP-CU08-10.txt`. Sistemas: no hay Prometheus/Collector locales.
- Falta: sembrar en el generador un operador sintético COMERCIAL con TOTP (o decisión sobre enrolamiento TOTP del alta); levantar Prometheus local.
- Dónde quedó: `apps/backoffice/e2e-real/tableros.real.ts`, compila y pasa.
### H2.S2.M2 — Portal: perfil/productos/importación
- Qué anda: ingreso, perfil y productos (3/4).
- Qué no anda: importación → ENVIRONMENT: sin MinIO (`quay.io` 401, no está en `mirror.gcr.io`), publicidad falla cerrado 503 AP-CU143-08 (comportamiento correcto) — `evidencia/portal-socios/importacion-503-sin-almacen.png`.
- Falta: almacén S3 local (o doble) y repetir; luego TEST.
- Dónde quedó: `apps/portal-socios/playwright.local-env.config.ts`, `proxy.local-env.js`; compila.
### H2.S3.M1 y H2.S4.M1 — resto de filas pedidas
- NO abordadas: campania-cu-principales (10), backoffice-correccion-y-atlas (resto), alta-atlas (13), carril-a H7.S4.M1/H7.S5.M1, impl-backoffice-viejos, recorrido-real-local, acceso-por-correo, backoffice-como-atlas, portar-comportamiento-atlas, impl2-sueltos. Siguen A MEDIAS en sus planes, sin cambios. Causa: el tiempo se fue en levantar el stack (compilar 9 jars, claves/TOTP/cuentas de servicio) y en los tableros y el portal.
- Hallazgo útil para ellas: `GET /identidad/verificaciones` lo sirve `kyc`, que no está en el ensayo (404 AP-VAL-05 en `recorrido-del-ciclo` OP_CUM: ENVIRONMENT, kyc no levantado).
- App Flutter: no hay SDK Flutter en el contenedor → `integration_test` en Linux BLOQUEADO (ENVIRONMENT).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Filas listadas arriba | TODO | otra sesión con el stack ya levantado (`levantar.sh` + `ensayo/`), kyc y MinIO |

## Evidencia
> Capturas y trazas (tableros: 12 capturas + 2 trazas; portal: 7 trazas + 1 captura) se retiraron del repo por la regla 95.7/40 (no se versionan) y **no se publicaron como artifact**: el contenedor de la sesión es efímero, así que se perdieron. Las capturas se miraron en la sesión. Se regeneran con `levantar.sh` + los comandos de abajo. Quedan en el repo solo las salidas de texto.
`evidencia/`: `H1*`, `tableros/` (trace-financiero, trace-comercial-sin-permiso, capturas, `indicador_kpi-2026-11.txt`, corridas), `portal-socios/` (7 trazas, corrida, captura del 503). Scripts de ensayo en `ensayo/` (cuentas de servicio, TOTP del socio, asignación de rol).

## No cubierto
Gateway Kong (proxy por prefijo, como EJEC-4); móvil; regresión del módulo; pruebas contra TEST; retiro con saldo real; tablero de sistemas; cualquier fila no listada como PASS.

## Desvíos del plan
Un jOOQ/gradle serial por servicio era lento: se compiló en un solo build. `levantar.sh` se relanzó. Reinicio de 4 emisores de indicadores y de nucleo/publicidad para añadirles credenciales de servicio (todo local, descartable).

## Riesgos residuales y deuda
- Primer arranque local: los emisores publican antes de que auditoría consuma (se pierden indicadores de relleno) — solo del ensayo local; reiniciar emisores lo corrige.
- `clave_dev.py` solo cubre USR0000xx: el socio sintético necesita credencial aparte (aquí por script).

## Decisiones y ambigüedades
- Traza y captura encendidas en el portal local: semilla TOTP local descartable y datos sintéticos (el config de TEST las mantiene apagadas). Confirmar con Pablo.
- Datos: todos sintéticos de dev; ninguna persona real; secretos solo en `/tmp/ensayo-ejec4` (fuera del repo).
