# Plan — dec7: filas abiertas de correcciones (dec3-a, dec3-c, dec4, dec2-resto, dec2-organizador)

- Fecha: 2026-12-10 · Repos afectados: este · Predecesor: dec6-corr-h12 (rama `origin/pablo/tren2-20261210`)
- Resultado observable: la matriz negativa de autorización baja de 67 a 54 huecos con excepciones declaradas y verificables.
- Kill-test: `python3 scripts/verificar_matriz_negativa.py` sigue dando 67 huecos.

## Alcance
- IN: `scripts/verificar_matriz_negativa.py`, `docs/auditoria-produccion/matriz-negativa*`.
- OUT: retiro de CU-90/91/92 (46 clases, `CONTRAER_*` con respaldo), `DROP COLUMN` en TEST, iPhone, parámetros financieros.
- Ambigüedades: ver REPORTE (supuestos «a confirmar con Pablo»).

## H1 — Matriz negativa: huecos de back-office
**CA:** Dado el escáner estático, cuando un endpoint con identificador es una operación de back-office por permiso sobre datos de la empresa, entonces figura como excepción declarada con su motivo y el tope baja.
**DoD:** `verificar_matriz_negativa.py --self-test` 6 PASS · `--bajar-tope` rc=0 · gates del PR.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | 13 excepciones declaradas (erp 5, auditoria 3, tarifas 1, cumplimiento 4) | huecos 67 → 54 | `python3 scripts/verificar_matriz_negativa.py` → TOTAL huecos=54, rc=0 | HECHO |
