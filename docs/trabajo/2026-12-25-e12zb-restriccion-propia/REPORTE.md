# Reporte — Cada persona consulta su propia restricción (condición 253)

> **AVANCE: 5 / 6 — 83,3 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h30` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `consultarRestriccion` contesta solo a la propia persona; 403 a cinco combinaciones de rol y permiso, 401 sin sesión, sin leer nada | `CobranzaControllerWebTest` | PASS |
| H1.S1.M2 | El pacto con `grupos` no cambia | `RestriccionVigenteProductorContratoTest`, `HechosRestriccionGarantiaContratoTest` | PASS |
| H1.S1.M3 | garantia 5.5.0, con el 403 documentado | `scripts/regenerar.sh`, `verificar_*` | 0 |

## A medias
### H2.S1.M3 — Verificación sobre la rama de tableros (2026-12-29, unida la séptima)
- Qué anda: `CobranzaControllerWebTest` 16/0, `CU27ConsultarRestriccionTest`, `RestriccionVigenteProductorContratoTest` 6/0, `spotlessCheck`, verificadores. garantia 6.1.0.
- Qué no anda: nada visto.
- Qué falta exactamente: las suites completas de `garantia` y la cobertura (CI).
- Dónde quedó: `claude/f1-cierre-tableros-20261227`, compila.

## Pendiente
ninguna

## Evidencia
```text
$ ./gradlew spotlessCheck testBarrido contractTest :servicios:garantia:build :servicios:garantia:integrationTest :servicios:grupos:test :servicios:grupos:webTest
garantia: 577 pruebas, 0 fallos, 0 errores, 0 salteadas
$ los 21 pasos de «La boveda y el esquema no divergen»
rojos 0
```

## No cubierto
- Postular y aceptar una invitación con `grupos` y `garantia` corriendo a la vez.

## Desvíos del plan
- Las pruebas de la forma de la respuesta consultan la restricción propia.

## Riesgos residuales
- `grupos` toma cualquier falta de respuesta como restricción vigente: si la propia persona recibiera un rechazo, no podría entrar a un grupo. Por eso falta la prueba con los dos servicios.

## Decisiones y ambigüedades
- El personal no usa esta ruta: ve la restricción en el expediente.
