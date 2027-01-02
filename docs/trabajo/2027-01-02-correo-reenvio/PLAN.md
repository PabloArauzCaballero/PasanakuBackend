# Plan — el reenvío del código de correo y lo que encontró la revisión de #1313

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2027-01-02 · Repo: PasanakuBackend · Predecesor: 2027-01-02-correo-textos
- Resultado observable: pedir otro código no pisa lo que la persona hace mientras viaja.
- Kill-test: tocar «Usar otro correo» con un reenvío en camino.
- IN: la pantalla del correo de la cuenta, dos documentos. OUT: identidad, archivos de `claude/f1-matriz-20270102`.

## H1 — El reenvío se comporta bien
**CA:** Dado un pedido en camino, cuando la persona sigue usando la pantalla, entonces el paso y los textos son los suyos.
**DoD:** pruebas de la app en Actions, en verde y en rojo sin cada arreglo. **Estado:** HECHO

### H1.S1 — Microtareas
**CA:** cada fila. **DoD:** la de su columna.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | «Usar otro correo» y respuesta tardía | Deshabilitado en camino; una respuesta vieja no cambia de paso | correo_de_cuenta_en_vuelo_test.dart | HECHO |
| H1.S1.M2 | «Enviando» distinto de «Comprobando» | Un reenvío no dice que comprueba | correo_de_cuenta_en_vuelo_test.dart | HECHO |
| H1.S1.M3 | Clave de idempotencia por correo | Otro correo, otra clave | correo_de_cuenta_en_vuelo_test.dart | HECHO |
| H1.S1.M4 | Documentos sin la receta de agotamiento | Queda la condición, sin cantidades | `git grep` | HECHO |
| H1.S1.M5 | Analizar el tope de 5 por día | Opción y costo escritos | lectura del código | HECHO |
