# Reporte — La app dice cuando la invitación no se creó (`AP-CU69-20`)

> **AVANCE: 3 / 4 — 75 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h26`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «No pudimos crear la invitación y no se envió nada. Esperá un minuto y volvé a intentar.» | `flutter test test/pasanaku/pantalla_invitar_sin_crear_test.dart` | PASS |
| H1.S1.M2 | «Volver a intentar» manda la misma invitación con la misma clave; antes solo cerraba el aviso | el mismo archivo | PASS; con la pantalla anterior, 2 en rojo |
| H1.S1.M3 | Regresión de la app | `yarn workspace @aportaya/movil test:front` | PASS |

## A medias
### H1.S1.M4 — Mirar la pantalla en el navegador
- Qué anda: la app web compila con el cambio.
- Qué no anda: el guion del navegador todavía no llega al formulario, así que no hay capturas.
- Qué falta exactamente: llegar al formulario y mirar cuatro capturas (celular claro y oscuro, tablet, escritorio).
- Dónde quedó: en esta rama; compila y sus pruebas están en verde.

## Pendiente
ninguna

## Evidencia
```text
pantalla_invitar_sin_crear_test.dart        00:01 +4: All tests passed!
  con la pantalla anterior                  00:02 +2 -2: Some tests failed.
flutter analyze                             No issues found!
test/unidad test/contrato                   00:35 +597: All tests passed!
@aportaya/movil test:front                  05:22 +2503: All tests passed!
```
- Artifact de capturas: ninguno todavía (H1.S1.M4).

## No cubierto
- El aspecto de la pantalla y la respuesta de un servidor real con #1200: el 503 de las pruebas es un doble.
- Lint del repositorio, accesibilidad y goldens no se corrieron sobre este cambio.

## Desvíos del plan
- Se sube antes de la revisión visual, a pedido de la coordinación de la unión.

## Riesgos residuales
- En los demás rechazos de invitar, «Volver a intentar» sigue cerrando el aviso sin reenviar.

## Decisiones y ambigüedades
- El título es «No se creó la invitación»: el genérico «No pudimos cargarlo» no describe lo que pasó.
