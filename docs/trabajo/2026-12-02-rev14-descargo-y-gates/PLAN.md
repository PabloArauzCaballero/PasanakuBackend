# Plan — REV-14 · revisión independiente de EJEC-14 (P-12) y EJEC-17 (gates de garantía)

- Fecha: 2026-12-02 · Repos afectados: ninguno de código (solo este directorio) · Predecesor: EJEC-14, EJEC-17
- Resultado observable: el coordinador lee en `INFORME.md` un veredicto por rama, con hallazgos clasificados y archivo:línea.
- Kill-test: un hallazgo sin evidencia ejecutada, o un veredicto sin correr los gates.

## Alcance
- IN: leer los diffs contra `origin/claude/nice-mayer-29szbv`, correr los tests y gates de garantía en cada rama, verificar las semillas y escribir el informe.
- OUT: modificar las ramas revisadas o código de producción.

## H1 — Informe REV-14
**CA:** Dado las dos ramas, cuando termina la revisión, entonces `INFORME.md` tiene los veredictos en las primeras líneas y la evidencia en `evidencia/`. **DoD:** gates corridos con salida pegada. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Gates + regresión de EJEC-14 | salida obtenida | `evidencia/ejec14-gates.txt` | HECHO |
| H1.S1.M2 | Semillas de EJEC-14 ×4 con base vieja | idempotencia observada | `evidencia/ejec14-semillas.txt` | HECHO |
| H1.S2.M1 | Gates + regresión de EJEC-17 | salida obtenida | `evidencia/ejec17-gates.txt` | HECHO |
| H1.S2.M2 | Conteo y diff de la partición | 9/9 comparados | `evidencia/ejec17-particion.txt` | HECHO |
| H1.S3.M1 | Integración local 14+17 | gates corridos | `evidencia/integracion-14-17-gates.txt` | HECHO |
| H1.S3.M2 | INFORME.md con veredictos | veredictos en las primeras líneas | `head -4 INFORME.md` | HECHO |
