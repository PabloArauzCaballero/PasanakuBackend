# Plan — El control de rol real reconoce una referencia a método (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-permisos-reales`
- Resultado observable: una operación cuyo controlador pasa `gestion::pausar` y tiene prueba con el rol real no da rojo.
- Kill-test: el autotest con un controlador que usa `cu1::pausar`.

## Alcance
- IN: `scripts/verificar_rol_real.py`.
- OUT: el tope, las pruebas de los servicios y los controladores.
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
