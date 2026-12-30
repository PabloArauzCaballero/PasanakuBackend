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
| H1.S1.M7 | Revisión de otra persona | veredicto | mensaje | HECHO (`4a9aa8d84`: sirve para dev y test, no para producción) |
| H1.S1.M8 | Traer la versión 3 del diseño del borrado (248) | el documento está y la bóveda cierra | `verificar_boveda.py` → 0 | HECHO |
| H1.S1.M9 | Aprobar un borrado nace apagado | apagado no aprueba ni toca nada; encendido sí | `integrationTest` de AtenderDerechos | HECHO |
| H1.S1.M10 | La app no promete un borrado | el texto no dice que se vaya a hacer | `flutter test` de mis datos | HECHO |
| H1.S1.M11 | Contrato de auditoría 3.0.0 | dice que es incompatible y por qué | `verificar_*.py` | HECHO |
| H1.S1.M12 | Quién descartó y quién cargó por otro | queda en la bitácora | `integrationTest` | HECHO |
| H1.S1.M13 | Un borrado ya registrado no da 500 | responde `AP-CU07-09` | `integrationTest` | HECHO |
| H1.S1.M14 | Reporte con salidas y pendientes del dueño | están | lectura | HECHO |
| H1.S1.M15 | Revisión de los arreglos M9 a M13 | veredicto | mensaje | HECHO (2026-12-30, plata-hecha): revisado por una sesión que no escribió los cambios: sirve para dev y test; una observación menor. `servicios/auditoria/src/main/java/bo/aportaya/auditoria/aplicacion/AtenderDerechosDeDatos.java:37`. Veredicto: `evidencia/revision-m9-m13.md` |
