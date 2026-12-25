# Plan — verificar_criterios: el CU se busca por número entero

- Fecha: 2026-12-06 · Repos: PasanakuBackend · Predecesor: #636 (DECISION_REQUIRED 1)
- Resultado observable: `verificar_criterios.py` deja de atribuir a CU-14 las pruebas y clases de CU-140…CU-149.
- Kill-test: con un `CU148…Test.java` en el mismo servicio que CU-14, el verificador sigue sumando sus `@DisplayName` a CU-14.
- Decisión: Pablo aprobó tocar esta guarda de CI el 2026-12-06 («Sí, arreglalo»). Solo quita falsos positivos; no afloja ningún chequeo.

## Alcance
- IN: `scripts/verificar_criterios.py` (líneas 67 y 91) y su prueba.
- OUT: cualquier otro criterio del verificador; el resto de guardas de CI.

## H1 — El CU se compara por número entero
**CA:** Dado CU-14 y CU-148 en el mismo servicio, cuando corre el verificador, entonces las pruebas de CU-148 no cuentan para CU-14, y las de CU-14 sí.
**DoD:** prueba dirigida en verde + `verificar_criterios.py` sobre dev igual que antes.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Filtrar `rglob` por `CU{nn}` no seguido de dígito | CU148Test no entra en CU-14 | `python3 scripts/test_verificar_criterios.py` → OK | HECHO |
| H1.S1.M2 | Sin regresión sobre dev | mismo resultado antes y después | `python3 scripts/verificar_criterios.py` exit igual en ambos | HECHO |
