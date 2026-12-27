> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Avisar cuando una restitución queda esperando (ALR-19)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h10`
- Peldaño: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cuenta solo lo que espera más de 24 horas | [conteo en PostgreSQL](./evidencia/conteo.txt), con `rol_alarmas` | PASS |
| H1.S1.M2 | Regla ALR-19 y su procedimiento | [`AlarmasContratoTest`](./evidencia/contratos.txt), `test_avisos.py` | PASS |
| H1.S1.M3 | Con la alarma encendida, los casos que se suman se avisan juntos, como mucho uno por hora. Vale para 13 alarmas | [`test_avisos.py`](./evidencia/casos-nuevos.txt), 31 pruebas; con el código anterior fallan 5 | PASS |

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
- Si en el mismo minuto se cierra un caso y aparece otro, el número no cambia y el nuevo no se avisa aparte. Sale en el recordatorio.
- ALR-03, 05, 06, 10, 15 y 17 no llevan aviso por casos nuevos: miden algo que sube y baja solo, no casos que alguien resuelve uno por uno.
- Mientras no exista una operación que cierre la restitución, la alarma queda encendida. Los recordatorios son espaciados y tienen tope.
- ALR-11 recorre toda la historia en cada vuelta (hallazgo de R1 en #1026: 140 a 190 ms con 200.000 cobros). Hoy alcanza; hay que acotarla cuando crezca.

## Decisiones y ambigüedades
- Una hora entre avisos de casos nuevos es provisorio (`casos_nuevos_minutos`).
- 24 horas es provisorio: el mismo umbral que los otros pendientes de Tesorería.
- **Para Pablo:** cómo se cierra una restitución.
