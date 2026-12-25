> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Un aviso de pago rechazado no puede dejar la cuota pagada (condición 110)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h16`
- Peldaño alcanzado: `VERIFIED` (servicio real). Falta la CI completa.

**Qué pasaba:** nadie miraba el tipo de aviso. Un aviso firmado que decía «rechazado» o «vencido» dejaba la cuota pagada y mandaba asentar dinero que no entró.
**Qué cambia:** solo el aviso que confirma el pago mueve dinero. Los demás quedan guardados como `DESCARTADO`.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido sobre dev `9046448f5` | `CU100WebhookOrdenTest` | Rojo: [rojo-sobre-dev.txt](./evidencia/rojo-sobre-dev.txt) |
| H1.S1.M2 | Rechazado, vencido, vacío o desconocido no acreditan | la misma prueba | PASS |
| H1.S1.M3 | Repetidos, en desorden y diez a la vez: un solo cobro | la misma prueba | PASS |
| H1.S1.M4 | Suites, guardias y servicio real | abajo | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
aportes: test 126, integrationTest 361 (con base), webTest 153, contractTest 6, testBarrido 4 -> 650 casos, 0 fallas
guardias del repositorio -> todas en 0
```
Servicio real con avisos firmados: [servicio-real.txt](./evidencia/servicio-real.txt).

- **Dinero (91.6):** un rechazo no genera asiento ni evento; el aviso confirmado sigue el camino de siempre, que este cambio no toca. Idempotencia: repetidos en `servicio-real.txt`. No hay divisiones ni redondeo.
- **Seguridad (90.6):** la firma se sigue verificando antes de leer el cuerpo. El riesgo era que un aviso auténtico, pero negativo, acreditara.

## No cubierto
- Una pasarela real: no hay ninguna integrada.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Si una pasarela usa otro nombre para confirmar, sus pagos quedan `DESCARTADO` hasta que su adaptador lo traduzca. Es a propósito: se nota y se corrige; lo contrario inventa dinero.
- Un rechazo que llega después de la confirmación no deshace el cobro: eso es una reversa, con dos personas.
- La plata que entra y no corresponde a la cuota se sigue descartando hasta #1079.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Un tipo de aviso desconocido | No mueve dinero y queda guardado | Quien integre la pasarela |
