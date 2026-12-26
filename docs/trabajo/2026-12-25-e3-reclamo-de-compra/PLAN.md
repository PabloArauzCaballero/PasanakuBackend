# Plan — E3 · Diseño del reclamo de una compra (CU-176, condición 254)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo documentos) · Predecesor: `2026-12-25-e3-marketplace-servidor`
- Resultado observable: E1, E4, E5 y quienes revisan pueden leer qué hace el reclamo y con qué contrato, antes de programar.
- Kill-test: que falte decir qué pasa con el dinero en alguna de las salidas del reclamo.

## Alcance
- IN: la ficha CU-176 y el contrato propuesto.
- OUT: código, SQL y contrato servido; empiezan cuando cierre la última unión.
- Ambigüedades registradas (a confirmar con el usuario, las lleva la orquestadora): descargo de 5 días hábiles; sin
  devolución parcial; plazo para apelar, propuesto en 3 días hábiles; plazo interno para decidir, propuesto en 5.

## H1 — El reclamo está diseñado
**CA:** Dada la ficha, cuando se la revisa, entonces cada salida dice qué pasa con el saldo. **DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Documentos
**CA:** ver H1. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ficha CU-176 | la bóveda la acepta | verificador de la bóveda → sin errores | HECHO |
| H1.S1.M2 | Contrato propuesto | es OpenAPI válido y todo texto y lista tiene máximo | validación del archivo → sin errores | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El freno de núcleo llega después | el saldo vuelve mientras se decide | el reclamo no se habilita sin esa operación |
