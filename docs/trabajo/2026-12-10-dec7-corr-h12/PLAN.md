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
| H1.S1.M2 | Huecos de la matriz negativa (67): pruebas o reconocimiento del escáner | tope baja | `verificar_matriz_negativa.py` | A MEDIAS · anda: huecos 67→16, tope bajado (`evidencia/h1s1m2-matriz-negativa.txt`). Pruebas REALES nuevas contra la base: `CU155CarpetasAjenasTest` 2, `CU147ProductosAjenosTest` 1, `CU144ImportacionAjenaTest` 1, `CU134ExpedienteAjenoTest` 2 (descargo, apelación y lectura de un expediente ajeno: 403 y sin cambios; la persona afectada sí puede). 7 vínculos declarados a pruebas web/CU existentes y 21 EXCEPCIONES declaradas (operaciones de backoffice/servicio sin titular, cada una verificada en su controlador: solo las limita el permiso; supuesto a confirmar con Pablo). No anda: 19 huecos (`publicidad` 12: reseñas, sugerencias, campañas, impresiones, documentos; `grupos` 1: canje de invitación; `organizador` 2 y `auditoria.descargarExportacion`). Falta: una prueba por endpoint de `publicidad` y `grupos`; `organizador` se retira. Quedó en la rama, compila. |
| H1.S1.M3 | Clave del anunciante de `publicidad` por creador del grupo con KYC (S2) | sin `organizador_id` | suites `publicidad` | A MEDIAS · qué anda: decisión S2 (dec6) y diseño mínimo registrado; qué no anda: `publicidad` sigue consultando `consultarEstadoDeOrganizador` al servicio `organizador`; qué falta exactamente: (a) puerto nuevo `AdministradoresDeGrupo` en `publicidad` contra un endpoint de `grupos` que responda «¿este usuario creó un grupo y tiene KYC aprobado?» con credencial de servicio (hoy `grupos` no lo expone: solo `listarMisParticipaciones` con el token de la persona), (b) reinterpretar `organizadorId` como usuario administrador (sin renombrar la columna, para no romper el contrato; renombre en la próxima mayor), (c) reescribir ~10 pruebas (CU110/CU112) y la fixtura que hoy siembra `organizador.organizador`; dónde quedó: sin cambios de código |
| H1.S1.M4 | `POST /reclamos/propios` (h3d H2.S1.M1) | participante ingresa reclamo, idempotente | webTest + integración | HECHO · `evidencia/h1s1m4-reclamo-propio.txt` — `POST /reclamos/propios` (cumplimiento 1.3.0, aditivo), persona del token, idempotente por `usuario:clave` con `UNIQUE(clave_idempotencia)` (columna nueva en `reclamo_cliente`, DDL aplicado x2), AP-CU52-08/09. `CU52ReclamoPropioTest` 5/5 (incluye 8 hilos) y `ReclamoPropioWebTest` 4/4. Supuesto a confirmar con Pablo: canal APP/WEB → puntos PR-APP/PR-WEB. |
| H1.S1.M5 | Logro de grupo persistido idempotente (h3d H2.S1.M3) | `UNIQUE(clave_idempotencia)` | integración | A MEDIAS · ver `2026-12-10-dec6-corr-h3d/PLAN.md` H2.S1.M3: decisión de la tabla `logro_de_grupo` registrada, sin código |
| H1.S1.M6 | Lecturas de dueño (H1.S2.M2) | campos fuera del contrato nuevo | pruebas con doble en tres niveles | A MEDIAS · qué anda: `tarifas` ya no recibe descuentos ni exenciones del cliente (H1.S1.M7); qué no anda: `diasMora`/`montoInvolucrado`/posiciones (`garantia`) y `deducciones`/`bruto`/`recaudado` (`entregas`) siguen en los contratos; qué falta exactamente: puerto de lectura a `aportes`/mayor (molde `RecaudoPorHttp`) con doble en tres niveles (correcto, borde cero o igual a la bolsa, inválido 500/timeout) y `garantia`/`entregas` en versión mayor nueva con la pantalla de backoffice, clientes y simulador; dónde quedó: sin cambios de código |

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M7 | h3d H3.S1.M3 · comisión sin descuentos ni exenciones (D21) | un descuento > 0 o `exentoTotal` se rechaza antes de escribir | `integrationTest --tests '*CU30SinDescuentosTest'` + regresión de `tarifas` | HECHO · `evidencia/h1s1m7-sin-descuentos.txt`: tarifas 2.1.0 (compatible en forma: los campos siguen y se describen RETIRADOS, retiro en la próxima mayor, 2027-03-01); AP-CU30-06 y AP-CU31-05; `CU36Test` y el criterio 1 de CU-36 reescritos a «precio base, sin descuentos». Supuesto a confirmar con Pablo: el plan F3.S8.M5 manda sobre el criterio viejo de CU-36. No cubierto: la línea aparte en el QR (`aportes`) y el retiro de las tablas `exencion_comision`/promoción. |
