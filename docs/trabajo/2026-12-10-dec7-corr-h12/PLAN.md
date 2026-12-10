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
**Estado:** EN CURSO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Renombrar cuenta lógica `RESERVA_RESPALDO` → `FONDO_DE_GARANTIA` en nucleo-financiero, garantia, entregas, semillas y compose | ya no existe el nombre `RESERVA_RESPALDO` fuera de la historia | `grep` vacío + suites dirigidas | HECHO · `evidencia/h1s1m1-renombre-cuenta.txt` (62 pruebas, 0 fallos; cuenta lógica `FONDO_DE_GARANTIA`, supuesto S3 a confirmar con Pablo; las cuentas 9.x sintéticas siguen: mapean también POZO_GRUPO y otras) |
| H1.S1.M2 | Huecos de la matriz negativa (67): pruebas o reconocimiento del escáner | tope baja | `verificar_matriz_negativa.py` | TODO |
| H1.S1.M3 | Clave del anunciante de `publicidad` por creador del grupo con KYC (S2) | sin `organizador_id` | suites `publicidad` | TODO |
| H1.S1.M4 | `POST /reclamos/propios` (h3d H2.S1.M1) | participante ingresa reclamo, idempotente | webTest + integración | TODO |
| H1.S1.M5 | Logro de grupo persistido idempotente (h3d H2.S1.M3) | `UNIQUE(clave_idempotencia)` | integración | TODO |
| H1.S1.M6 | Lecturas de dueño (H1.S2.M2) | campos fuera del contrato nuevo | pruebas con doble en tres niveles | TODO |
