# Reporte — El retiro igual se explica y la app vieja se entera de que hay una nueva

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h27` y `-h28` (M4)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «No pedimos otro retiro»: dice que hay uno igual, cuánto esperar o que cambie el importe; sin botón de reintentar, con el monto cargado, y el aviso se va al cambiarlo | `flutter test` de retiro, unidad, contrato y billetera | PASS |
| H1.S1.M3 | La app y los tres Kong dicen contrato «3»; Kong lo generó el guion | `python3 -I scripts/test_generar_gateway.py` | PASS; con la app en «2» falla |
| H1.S1.M2 | El aviso se lee entero en celular, claro y oscuro | guion de navegador contra el servidor real | PASS; en la base quedó un solo retiro |
| H1.S1.M4 | El aviso se va al volver a cotizar, y se releen los retiros y el saldo | `flutter test test/widget/pantalla_retirar_segundo_factor_test.dart` | PASS; al quitar cada parte, falla |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
flutter analyze                                              No issues found!
pantalla_retirar_segundo_factor + unidad + contrato + billetera   01:09 +756: All tests passed!
scripts/test_generar_gateway.py                              Ran 40 tests in 48.428s  OK
  con la app en 2 y el gateway en 3                          FAILED (failures=1)
verificacion_contrato_test.dart                              +9: All tests passed!
sobre -h28 con M4: app +2511 · accesibilidad +32 · diseño +466 · goldens +56 y +510: All tests passed!
```
- Artifact de capturas: ninguno publicado; se miraron en la sesión.

## No cubierto
- El aviso de versión nueva con una app instalada de verdad.
- El aviso en tablet y escritorio; el arreglo M4 en el navegador; que el aviso se vaya al ir a cambiar la cuenta (escrito, sin prueba).

## Desvíos del plan
ninguno

## Riesgos residuales
- Si el gateway sale antes que la app nueva, quien vea «Hay una versión nueva» todavía no va a tener qué instalar: salen juntos.
- Quien de verdad quiere dos retiros iguales tiene que esperar o cambiar el importe hasta que llegue la confirmación de E2.

## Decisiones y ambigüedades
- Texto definido por la coordinación.
