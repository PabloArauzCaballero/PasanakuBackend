# Plan — Octava tanda, bloque A: derechos sobre datos personales (CU-07)

- Fecha: 2026-12-28 · Repo: PasanakuBackend · Rama: `claude/f1-personas-octava-20261228` · Predecesor: `docs/trabajo/2026-12-25-e18-derechos-de-datos/`
- Resultado observable: la persona pide y sigue sus derechos sobre sus datos, Cumplimiento los atiende, sobre la séptima tanda.
- Kill-test: las pruebas de CU-07 en rojo sobre la base nueva, o el esquema no aplica dos veces.

## Alcance
- IN: los 7 commits de CU-07 (hasta `8d61b2fe58`) traídos y adaptados; generados vueltos a generar.
- OUT: cribado (otra sesión), ejecución del borrado (solo diseño), dev/test/main, TEST.
- Ambigüedad: los dos commits de diseño posteriores a `e21898434b` entran porque `8d61b2fe58` se apoya en ellos.

## H1 — CU-07 sobre la séptima
**CA:** Dado un pedido de borrado, cuando Cumplimiento responde, entonces nunca se dice que se borró algo que no se borró.
**DoD:** esquema dos veces + pruebas de auditoría, backoffice y app + revisión de otra sesión.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer fuentes y regenerar | sin conflictos | `verificar_boveda.py` → TODO OK | HECHO |
| H1.S1.M2 | Esquema dos veces | ambas sin error | `psql -f sql/aplicar.sql` x2 | HECHO |
| H1.S1.M3 | Pruebas de auditoría | verdes | `gradlew :servicios:auditoria:test` | HECHO |
| H1.S1.M4 | Controles en rojo | fallan al quitar el arreglo | mutación dirigida | HECHO |
| H1.S1.M5 | Backoffice | verdes | specs de derechos y cumplimiento | HECHO |
| H1.S1.M6 | App | verdes | `flutter test` de mis datos y acceso | HECHO |
| H1.S1.M7 | Revisión de otra persona | veredicto | mensaje | TODO |
| H1.S1.M8 | Traer la versión 3 del diseño del borrado (248) | el documento está y la bóveda cierra | `verificar_boveda.py` → 0 | HECHO |
