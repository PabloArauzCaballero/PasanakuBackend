> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — El control de rol real reconoce una referencia a método (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: TESTED. Falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `cu1::pausar` cuenta como llamada; sin prueba sigue marcada | `verificar_rol_real.py --self-test` | PASS, `evidencia/control.txt` (falla con la expresión anterior) |
| H1.S1.M2 | Los huecos del repositorio son los mismos | `verificar_rol_real.py` | PASS, 174 |
| H2.S1.M1 | El importe se busca fuera de los UUID y de la hora; filtrado en cualquier otro campo, falla | `:plataforma:comun-pruebas:check` | PASS, 6/6 |
| H2.S1.M2 | `CU17ListadoTest` (5) y `CU13BilleteraAjenaTest` (7) corregidas; `CU137DesempateSorteadoTest` (7) sigue igual | `integrationTest` dirigido | PASS, `evidencia/rastro.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/control.txt`, `evidencia/rastro.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Referencias encadenadas (`a.b()::metodo`) y a constructores: no hay ninguna en los controladores que lo necesite.

## Desvíos del plan
- H2 se sumó a pedido de la orquestadora: F1 vio `CU17ListadoTest` en rojo en el CI de #985.

## Riesgos residuales
- El control es estático: dice que la prueba existe y con qué rol corre. Que pase lo dice `integrationTest`.

## Decisiones y ambigüedades
- Se encontró al cruzar #999 con #989: marcaba `pausar`, `reanudar`, `pedirAprobacion` y `ver` de las campañas, que sí
  tienen prueba con el rol real.
- `CU17ListadoTest` buscaba «777» en la fila entera, y el UUID salió `8b87777d-…`. La hora trae el mismo riesgo en sus
  fracciones, y `CU13BilleteraAjenaTest` («10.00») fallaba si la lectura caía en el segundo 10,00.
- `sinIdsAleatorios` de aportes hace lo mismo que `IdsAleatorios.neutralizados`. Queda como está: unificarlas no es de
  este trabajo.
