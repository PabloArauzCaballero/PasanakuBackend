# Plan — El control de rol real reconoce una referencia a método (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-permisos-reales`
- Resultado observable: una operación cuyo controlador pasa `gestion::pausar` y tiene prueba con el rol real no da rojo.
- Kill-test: el autotest con un controlador que usa `cu1::pausar`.

## Alcance
- IN: `scripts/verificar_rol_real.py`; las pruebas de rastro que buscan un importe corto en una fila con datos al azar.
- OUT: el tope, los controladores y el código de producción.
- Ambigüedades registradas: ninguna.

## H1 — El control no da falsos rojos por la forma de escribir la llamada
**CA:** Dada una operación probada con el rol real, cuando su controlador la pasa por referencia, entonces el control la
cuenta como probada; y si no tiene prueba, la sigue marcando.
**DoD:** autotest en rojo antes y en verde después. **Estado:** HECHO

### H1.S1 — Reconocer `variable::metodo`
**CA:** el del hito. **DoD:** `python3 scripts/verificar_rol_real.py --self-test`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer la referencia a método como una llamada | probada cuenta, sin prueba no cuenta | `python3 scripts/verificar_rol_real.py --self-test` → todo PASS | HECHO |
| H1.S1.M2 | El repositorio no cambia de resultado | mismos huecos que antes | `python3 scripts/verificar_rol_real.py` → 174 huecos, salida 0 | HECHO |

## H2 — Las pruebas de rastro no fallan al azar
**CA:** Dada una fila de rastro sin importes, cuando su UUID o su hora traen los dígitos del importe, entonces la prueba
pasa; y si el importe aparece en cualquier otro campo, falla.
**DoD:** `IdsAleatoriosTest` y las dos pruebas corregidas. **Estado:** HECHO

### H2.S1 — Buscar el importe fuera de los UUID y de la hora
**CA:** el del hito. **DoD:** los de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `IdsAleatorios` pasa de grupos a comun-pruebas y reconoce la hora | tolera el UUID `8b87777d-…` y detecta el importe en seis campos | `./gradlew :plataforma:comun-pruebas:check` | HECHO |
| H2.S1.M2 | `CU17ListadoTest` y `CU13BilleteraAjenaTest` la usan | pasan contra PostgreSQL | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU17Listado*' --tests '*CU13BilleteraAjena*'` | HECHO |
