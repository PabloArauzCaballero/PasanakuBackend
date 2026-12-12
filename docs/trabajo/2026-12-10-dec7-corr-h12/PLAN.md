# Plan — dec7: filas abiertas de H1/H2 del plan de correcciones y de dec6-corr-h12 / h3b / h3d

- Fecha: 2026-12-10 · Repo: monorepo · Rama: `claude/dec7-corr-h12-20261210` (desde `origin/pablo/tren2-20261210`) · Predecesor: `2026-12-10-dec6-corr-h12`, `-h3b`, `-h3d`, `2026-11-21-plan-correcciones`
- Resultado observable: cada fila abierta queda HECHO con salida literal, o con su estado real y las cuatro respuestas; solo quedan abiertas las que exigen iPhone/firma de Pablo, parámetros sin fuente (97.5.4) o acción destructiva sobre TEST/producción.
- Kill-test: `verificar_criterios.py`, `verificar_matriz_negativa.py` y `testBarrido` siguen en verde.

## Alcance
- IN: H4.S1.M1 (renombre de `RESERVA_RESPALDO`), H2.S1.M4 (huecos de la matriz negativa), H5.S1.M2 (clave del anunciante), filas abiertas de h3d (H2.S1.M1/M3, H3.S1.M2/M3), H1.S2.M2 de plan-correcciones.
- OUT: `CONTRAER_*`/`DROP` en TEST/producción (Pablo, 97.3.6), H3.S3.M8 y H3.S8.M7 (firma externa), pantallas Flutter sin SDK, capturas de navegador sin entorno.
- Entorno: Docker y Gradle locales; sin Flutter.

## Decisiones (supuestos «a confirmar con Pablo»)
Se heredan S1–S3 de dec6-corr-h12 y A1–A3 de dec6-corr-h3d. Nuevas se registran en el REPORTE.

## H1 — Cierre
**CA:** ver cada fila. **DoD:** pruebas dirigidas con salida en `evidencia/`, gates a mano.
**Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Renombrar cuenta lógica `RESERVA_RESPALDO` → `FONDO_DE_GARANTIA` en nucleo-financiero, garantia, entregas, semillas y compose | ya no existe el nombre `RESERVA_RESPALDO` fuera de la historia | `grep` vacío + suites dirigidas | HECHO · `evidencia/h1s1m1-renombre-cuenta.txt` (62 pruebas, 0 fallos; cuenta lógica `FONDO_DE_GARANTIA`, supuesto S3 a confirmar con Pablo; las cuentas 9.x sintéticas siguen: mapean también POZO_GRUPO y otras) |
| H1.S1.M2 | Huecos de la matriz negativa (67): pruebas o reconocimiento del escáner | tope baja | `verificar_matriz_negativa.py` | dec10 lote1 (2026-12-10): `verificar_matriz_negativa.py` rc=0, 310 con prueba, 0 huecos y `--self-test` 3 niveles PASS (`docs/trabajo/2026-12-10-dec10-lote1/evidencia/matriz.txt`); `:servicios:organizador:test` y `webTest` 87 pruebas, 0 fallos (`docs/trabajo/2026-12-10-dec10-lote1/evidencia/organizador-tests.txt`). El BOLA de `organizador.aprobarTarea`/`anotarEjecucion` esta cerrado: guardia por grupo via `grupos` en el controlador (`AdministradorDelGrupo`, 404 igual que inexistente, 503 si `grupos` no responde) y en `CU96EjecutarTarea`; el arbol integrado del tren traia dos disenos mezclados y no compilaba (`consultar` inexistente): la interfaz `AdministradoresDeGrupo` ofrece ahora `administra` y `consultar`. Supuesto a confirmar con Pablo: titular de la tarea = quien administra su grupo segun `grupos`; backoffice y sistema no se preguntan. · HECHO |
| H1.S1.M3 | Clave del anunciante de `publicidad` por creador del grupo con KYC (S2) | sin `organizador_id` | suites `publicidad` | HECHO · dec9 lote7 (2026-12-10). SUPUESTO A CONFIRMAR CON PABLO: D25/decisión B (un anunciante se vincula a un usuario con rol ANUNCIANTE, `usuario_dueno_id`) reemplaza el diseño S2 «creador del grupo con KYC»; por eso no hace falta el puerto `AdministradoresDeGrupo` ni un endpoint nuevo en `grupos`. DoD: `grep` sin ningún cliente a `organizador` en `servicios/publicidad/src/main` y `./gradlew :servicios:publicidad:integrationTest --tests '*CU110*' --tests '*CU112*'` BUILD SUCCESSFUL, 26 pruebas, 0 fallos (Postgres 16 real). Evidencia: `evidencia/H1S1M3-publicidad-sin-organizador.txt`. La columna `organizador_id` sigue en el contrato (R-PUB-01, tipo ORGANIZADOR) sin renombrar. No cubierto: pacto de contrato con `grupos` (no existe tal llamada). |
| H1.S1.M4 | `POST /reclamos/propios` (h3d H2.S1.M1) | participante ingresa reclamo, idempotente | webTest + integración | HECHO · `evidencia/h1s1m4-reclamo-propio.txt` — `POST /reclamos/propios` (cumplimiento 1.3.0, aditivo), persona del token, idempotente por `usuario:clave` con `UNIQUE(clave_idempotencia)` (columna nueva en `reclamo_cliente`, DDL aplicado x2), AP-CU52-08/09. `CU52ReclamoPropioTest` 5/5 (incluye 8 hilos) y `ReclamoPropioWebTest` 4/4. Supuesto a confirmar con Pablo: canal APP/WEB → puntos PR-APP/PR-WEB. |
| H1.S1.M5 | Logro de grupo persistido idempotente (h3d H2.S1.M3) | `UNIQUE(clave_idempotencia)` | integración | HECHO contra doble · 2026-12-10 (dec8-lote8): `UNIQUE(clave_idempotencia)` y una vez por ciclo demostrados, 3/3 contra PostgreSQL real (`../2026-12-10-dec8-lote8/evidencia/h2s1m3-grupo-perfecto.txt`); disparador y consumo por `garantia` siguen pendientes contra lo real (ver H2.S1.M3 de `2026-12-10-dec6-corr-h3d`). Antes: A MEDIAS · ver `2026-12-10-dec6-corr-h3d/PLAN.md` H2.S1.M3: decisión de la tabla `logro_de_grupo` registrada, sin código |
| H1.S1.M6 | Lecturas de dueño (H1.S2.M2) | campos fuera del contrato nuevo | pruebas con doble en tres niveles | HECHO · espejo de plan-correcciones H1.S2.M2, cerrada HECHO en dec10 lote2 con la evidencia citada ahí |

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M7 | h3d H3.S1.M3 · comisión sin descuentos ni exenciones (D21) | un descuento > 0 o `exentoTotal` se rechaza antes de escribir | `integrationTest --tests '*CU30SinDescuentosTest'` + regresión de `tarifas` | HECHO · `evidencia/h1s1m7-sin-descuentos.txt`: tarifas 2.1.0 (compatible en forma: los campos siguen y se describen RETIRADOS, retiro en la próxima mayor, 2027-03-01); AP-CU30-06 y AP-CU31-05; `CU36Test` y el criterio 1 de CU-36 reescritos a «precio base, sin descuentos». Supuesto a confirmar con Pablo: el plan F3.S8.M5 manda sobre el criterio viejo de CU-36. No cubierto: la línea aparte en el QR (`aportes`) y el retiro de las tablas `exencion_comision`/promoción. |
