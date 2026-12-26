# Reporte — Un periodo que no existe en los indicadores es una entrada inválida

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-periodo-invalido-20261226`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un periodo mal escrito o que no existe (mes 13, 30 de febrero, texto libre, vacío) da 400 `AP-VAL-02` | `:servicios:auditoria:webTest --tests *IndicadoresControllerWebTest` | PASS, 33/0. Antes del arreglo, 15 en rojo |
| H1.S1.M2 | Página, límite, identificador, cantidad de periodos y cuerpo de un tablero tienen prueba de borde | `:servicios:auditoria:webTest --tests *TablerosWebTest` | PASS, 20/0. Ya respondían bien: sin cambios |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
antes:   IndicadoresControllerWebTest tests=33 failures=15 · Status expected:<400> but was:<500>
después: IndicadoresControllerWebTest tests=33 failures=0 · TablerosWebTest tests=20 failures=0
suite del servicio: 518 pruebas, 0 fallas · BUILD SUCCESSFUL
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El pedido contra un servicio desplegado. Las pruebas web usan el controlador real con el caso de uso simulado.
- El recorrido del contrato (`:servicios:auditoria:contractTest`) pasa: 1/0. Contrato en 1.0.1.
- El lector de eventos acepta por forma un mes 13 y falla al calcular la fecha: no es una entrada de una persona y no se tocó.

## Desvíos del plan
ninguno

## Riesgos residuales
- El patrón admite años de 1000 a 2999.

## Decisiones y ambigüedades
- `AP-VAL-06` no corresponde: en esta base ya no existe, y nombraba el formato de la respuesta (406). La entrada mal formada es `AP-VAL-02`.
