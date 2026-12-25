> **AVANCE: 2 / 2 — 100 %.**

# Reporte — Avisar cuando una restitución queda esperando (ALR-19)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h10`
- Peldaño: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cuenta solo lo que espera más de 24 horas | [conteo en PostgreSQL](./evidencia/conteo.txt), con `rol_alarmas` | PASS |
| H1.S1.M2 | Regla ALR-19 y su procedimiento | [`AlarmasContratoTest`](./evidencia/contratos.txt), `test_avisos.py` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
-- pendiente de 2 h, ejecutado de verdad de 30 h, rechazado de 30 h (esperado: 0) → 0
-- mas un pendiente de 25 h (esperado: 1) → 1
```
- Artifact de capturas: ninguno, sin cambio visual.

**Seguridad (90.6):** `rol_alarmas` recibe solo un conteo y una fecha; no puede leer los reversos. **Dinero (91.6):** solo lectura.

## No cubierto
- El evaluador completo avisando por ALR-19: usa el mismo camino que las demás alarmas, ya probado con ellas.

## Desvíos del plan
- El primer commit de la rama se subió con `AlarmasContratoTest` en rojo: faltaba anotar la alarma nueva en la lista esperada. Se corrigió en el siguiente.

## Riesgos residuales
- Mientras no exista una operación que cierre la restitución, la alarma queda encendida. Los recordatorios son espaciados y tienen tope.
- ALR-11 recorre toda la historia en cada vuelta (hallazgo de R1 en #1026: 140 a 190 ms con 200.000 cobros). Hoy alcanza; hay que acotarla cuando crezca.

## Decisiones y ambigüedades
- 24 horas es provisorio: el mismo umbral que los otros pendientes de Tesorería.
- **Para Pablo:** cómo se cierra una restitución.
