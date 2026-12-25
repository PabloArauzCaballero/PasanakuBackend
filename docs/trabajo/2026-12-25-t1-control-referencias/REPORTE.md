> **AVANCE: 2 / 2 — 100,0 %.**

# Reporte — El control de rol real reconoce una referencia a método (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: TESTED. Falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `cu1::pausar` cuenta como llamada; sin prueba sigue marcada | `verificar_rol_real.py --self-test` | PASS, `evidencia/control.txt` (falla con la expresión anterior) |
| H1.S1.M2 | Los huecos del repositorio son los mismos | `verificar_rol_real.py` | PASS, 174 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/control.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Referencias encadenadas (`a.b()::metodo`) y a constructores: no hay ninguna en los controladores que lo necesite.

## Desvíos del plan
ninguno

## Riesgos residuales
- El control es estático: dice que la prueba existe y con qué rol corre. Que pase lo dice `integrationTest`.

## Decisiones y ambigüedades
- Se encontró al cruzar #999 con #989: marcaba `pausar`, `reanudar`, `pedirAprobacion` y `ver` de las campañas, que sí
  tienen prueba con el rol real.
