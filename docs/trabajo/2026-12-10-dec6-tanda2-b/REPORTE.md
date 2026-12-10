> **AVANCE: 5 / 13 — 38,5 %.** (parcial: sesión en curso; ver «A medias»)

# Reporte — dec6 tanda2-B (parcial)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-tanda2-b-20261210`
- Peldaño de evidencia: TESTED en cumplimiento (integración con Postgres 16 real + webTest); WRITTEN/TESTED parcial en el resto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Docker + Postgres 16 + Gradle corren pruebas de cumplimiento | `./gradlew :servicios:cumplimiento:test --tests '*CU02Test'` | PASS ([evidencia](evidencia/H1S1M1-entorno.txt)) |
| H1.S1.M2 | Diligencia PEP con cuatro ojos reales | `integrationTest *CU02* *CU03*` + `webTest` + `test` | PASS, CU02Test 12/0 ([evidencia](evidencia/H1S1M2-pep-cuatro-ojos.txt)) |
| H1.S1.M3 | CU-47 sin booleanos de entrada | `integrationTest *CU47*` + webTest | PASS ([evidencia](evidencia/H1S1M3-controles-regulatorios.txt)) |
| H1.S1.M4 | Organizador profesional fuera de identidad/backoffice de cumplimiento | grep + `webTest UsuariosAutorizacionNegativaWebTest` | PASS ([evidencia](evidencia/H1S1M4-organizador.txt)) |

## A medias
Ver tablas en `evidencia/H3-L4-resto.md` y `evidencia/H3-L6-resto.md` (cada ficha con qué anda / qué no / qué falta).

## Pendiente
H2 (retiro de la doble aprobación), H3, H4: ver PLAN.

## Evidencia
`evidencia/`.

## No cubierto
Prueba visual, Flutter (no hay SDK), Playwright.

## Desvíos del plan
Ninguno hasta ahora.

## Riesgos residuales
La política de token `FIRMA_CONTRATO` sigue sembrada: la usan fixtures de `organizador` y `grupos`.

## Decisiones y ambigüedades
- A1 (a confirmar con Pablo): PEP con dos operaciones, estado `PENDIENTE_2DA`, contrato cumplimiento 2.0.0 sin convivencia (ningún cliente real enviaba los campos).
- A2 (a confirmar con Pablo / Cumplimiento): quórum de CU-47 derivado del acta guardada; la no objeción falla cerrado hasta que se defina quién la registra.
