# Reporte — Lista de cuentas destino por verificar

> **AVANCE: 11 / 11 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h9`
- Peldaño de evidencia alcanzado: `TESTED` en servidor y pantalla. La pantalla se probó contra el servidor simulado del
  contrato, no contra `entregas` desplegado.

En Cumplimiento › Cuentas destino, quien verifica ve qué cuentas esperan, las más viejas primero, elige una y decide. Si la
cuenta es suya o él la rechazó antes, la fila lo dice y no ofrece decidir. Antes había que escribir el identificador.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M4 | Lista paginada, motivo por fila, decisión desde la fila, prueba visual | `ng test` · `playwright test` | 1945 y 667 en verde; capturas en 3 anchos y 2 temas, miradas |
| H1.S2.M1 | Columna `en_espera_desde` e índice | `aplicar.sql` dos veces, y desde `test` y `dev` | diferencia cero |
| H1.S2.M2 a M4 | Fecha de espera, lectura con rastro y rol real, contrato y ruta | `:servicios:entregas:integrationTest webTest` | 477 pruebas, 0 fallas |
| H1.S2.M5 | La prueba de firma inválida de CU-28 ya no coincide por azar con la buena | la misma suite | PASS |
| H1.S3.M1 y M2 | Tipos generados y regresión completa | suites y controles del CI | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [`evidencia/suites.txt`](./evidencia/suites.txt).
- Artifact de capturas: el que publique el CI del PR.

## Seguridad y datos (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Alguien sin el cargo mira la cola | `VERIFICACION_RESOLVER` en la ruta | 403 en la prueba web |
| La cola muestra datos bancarios | cuenta enmascarada; ni documento ni número completo | prueba de la lectura |
| Mirar sin dejar rastro | la lectura queda registrada por persona afectada | `CU18CuentasPorVerificarTest`, con `svc_entregas` |
| Verificar la cuenta propia | el servidor ya lo rechaza (AP-CU18-10, AP-CU18-15); la fila lo explica | pruebas de CU-18 |

Riesgo residual: quien verifica ve a quién pertenece cada cuenta. Es lo mínimo para decidir.

## No cubierto
- La pantalla contra el servicio real desplegado: queda para la revisión en TEST.
- Los E2E completos (667) se corrieron antes de unir #978; después de la unión se repitieron `entregas` y las unitarias.

## Desvíos del plan
- No se esperó a #1040 y #1052: E1 indicó que no hacía falta. El choque se resuelve al unir.

## Riesgos residuales
- Las cuentas registradas antes de este cambio no tienen fecha de espera: salen primero y la pantalla lo dice.

## Decisiones y ambigüedades
- Las cuentas viejas quedan sin fecha en vez de recibir una inventada (regla 97.4.1). A confirmar: orquestadora.
- Versión del contrato 5.4.0, dada por F1.
- Un cursor a medias es 400 AP-VAL-02, como en el catálogo de `publicidad`, y no un código de CU-18: el 17 y el 18 son de #1073.
