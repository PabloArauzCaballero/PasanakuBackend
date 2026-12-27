# Plan — La prueba de humo no puede pasar rota (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: una consulta rota en `prueba_humo.sql` da rojo en el CI y nombra la comprobación que se perdió.
- Kill-test: romper el archivo como pasó en #985 y que el paso siga en verde.

## Alcance
- IN: el veredicto de la prueba de humo en los dos flujos y en `probar_humo.py`; el caso R-UIF-07, que no probaba su regla.
- OUT: agregar comprobaciones nuevas, cambiar restricciones o el esquema.
- Ambigüedades registradas: ninguna.

## H1 — El verde significa que se comprobó todo
**CA:** Dado el archivo con una consulta rota, cuando corre el CI, entonces da rojo y dice cuál no respondió.
**DoD:** el control sobre una base real, con el archivo sano y con el archivo roto.
**Estado:** HECHO

### H1.S1 — El veredicto
**CA:** Lo que psql imprimió coincide, línea por línea, con lo que el archivo declara.
**DoD:** `revisar_humo.py`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Comparar lo declarado con lo respondido | Falta una y da rojo | `revisar_humo.py --self-test` → 10/10 | HECHO |
| H1.S1.M2 | Un rechazo por otro motivo no cuenta | Una columna que falta da FALLA | el caso R-UIF-07 como estaba → FALLA | HECHO |
| H1.S1.M3 | R-UIF-07 prueba su regla | Sin la restricción da FALLA | quitarla en una base de prueba → FALLA | HECHO |
| H1.S1.M4 | Los dos flujos y el guion local usan el mismo veredicto | No queda otra cuenta de FALLA | `grep` en flujos y guion → uno solo | HECHO |
