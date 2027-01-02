# Plan — cierre del correo de la cuenta

> **AVANCE: 6 / 6 — 100 %.**

- Fecha: 2027-01-02 · Predecesor: 2027-01-02-correo-reenvio
- Resultado observable: el paso del código dice lo que pasa y deja corregir.
- Kill-test: reenviar con una contraseña que ya no coincide.
- IN: la pantalla y el estado del correo de la cuenta, dos reportes. OUT: identidad, el tope diario.

## H1 — El paso del código se comporta bien
**CA:** Dado un reenvío, cuando falla o tarda, entonces la persona lo sabe y puede seguir. **DoD:** pruebas en Actions, en
verde y en rojo sin cada arreglo. **Estado:** HECHO

### H1.S1 — Microtareas
**CA:** cada fila. **DoD:** la de su columna.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Documentos sin cantidades | Ninguna en `docs/` | `git grep` | HECHO |
| H1.S1.M2 | Estados anunciados | Región viva | correo_de_cuenta_en_vuelo_test.dart | HECHO |
| H1.S1.M3 | Contraseña que no coincide al reenviar | Se ve y se corrige ahí | correo_de_cuenta_fallos_test.dart | HECHO |
| H1.S1.M4 | Clave de idempotencia ante la duda | Un 5xx la conserva | correo_de_cuenta_fallos_test.dart | HECHO |
| H1.S1.M5 | 2xx sin cuerpo | Error y reintento | correo_de_cuenta_fallos_test.dart | HECHO |
| H1.S1.M6 | Análisis del tope diario | Corregido | lectura | HECHO |
