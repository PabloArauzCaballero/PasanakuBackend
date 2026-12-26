# Plan — Ensayo del pase del paso 1 a TEST, ida y vuelta

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: guía de D1 (`claude/d1-pases-20261225`)
- Resultado observable: la guía del pase recorrida entera en Docker, con sus frenos, los tiempos y lo que le pasa a quien tiene la app de hoy.
- Kill-test: un freno de la guía que no frena, o una operación que falla después del pase o de la vuelta.

## Alcance
- IN: el ensayo en contenedores descartables, con datos sintéticos.
- OUT: el servidor de TEST.

## H1 — El pase se ensayó sobre el commit que se despliega
**CA:** ida y vuelta sin operaciones mal y con todos los frenos probados. **DoD:** la tabla. **Estado:** HECHO

### H1.S1 — Ensayos
**CA:** lo de la tabla. **DoD:** lo de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | De práctica: 3e2d52360 → 1ce683ec4 y vuelta | 0 operaciones mal en las dos puntas | `stack.sh … pase vuelta` | HECHO |
| H1.S1.M2 | Paso 1: a1cea2507 → 61372503e y vuelta | ídem | ídem | DESCARTADO (F1: se corre sobre el commit final) |
| H1.S1.M3 | La app de hoy contra el servidor nuevo | se sabe qué ve la persona | `app_vieja_test.dart` | HECHO |
| H1.S1.M4 | El que vale: a1cea2507 → 7db59ce4c y vuelta | ídem, con los frenos | la guía entera | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se corta la sesión | el ensayo que vale no se hace | `REPORTE.md` dice cómo repetirlo desde cero |
