# Plan — el ingreso que no llegaba a la billetera en modo profile

- Fecha: 2027-01-02 · Rama: claude/f1-textos-filas-20270102 · Origen: dispositivo-en-mac H1.S2.M2
- Resultado observable: la prueba t05 en modo profile entra a la billetera.
- Kill-test: en profile, la prueba se queda en la pantalla de ingreso.

## Alcance
- IN: `integration_test/telefono/_telefono.dart`.
- OUT: la app.

## H1 — Causa y arreglo
**CA:** Dado el APK en profile, cuando la prueba ingresa, entonces llega a la billetera. **DoD:** corrida con y sin el
arreglo. **Estado:** HECHO

### H1.S1 — Causa
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Causa demostrada y arreglo | Sin el cambio falla, con él entra | `evidencia/t05-perfil.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El emulador no tiene GPU | Los cuadros medidos no valen | No se usan como medida |
