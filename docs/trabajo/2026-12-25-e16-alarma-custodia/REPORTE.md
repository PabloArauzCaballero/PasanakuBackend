# Reporte — Función para la alarma de custodia

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-alarma-custodia-20261225`, sobre `-h17` de E6 (`7d859e4dc`)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `fn_ops_diferencia_de_custodia()` dice en cuántas monedas falta o sobra, con y sin lo que va en camino | `integrationTest --tests '*DiferenciaDeCustodia*'` | PASS, [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Solo `rol_alarmas` la ejecuta, y ese rol no puede leer las cuentas | mismo comando | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna. Las reglas ALR-33 y ALR-34 las escribe E6.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt)

## No cubierto
- El evaluador de alarmas llamando a la función: falta la regla.
- El esquema aplicado sobre el de `dev` y el de `test`: se probó en una base nueva y repetido.

## Desvíos del plan
- La base no compilaba sus pruebas: `BaseDeEntregas` no pasaba el `Outbox` que ahora pide `ConsumoDeReembolsos`. Se corrigió esa línea, que no es de este trabajo.

## Riesgos residuales
- **Una comisión que queda en custodia cuenta como sobrante.** Baja lo que se debe y no saca plata de la custodia, así que el aviso de sobrante quedaría encendido desde la primera comisión. La prueba `laComisionSobra` lo deja escrito.
- Lee el saldo guardado de cada cuenta. Si ese saldo se aparta del mayor, lo detecta ALR-27, no esta.

## Decisiones y ambigüedades
- Si lo que va en camino respalda, y qué sobrante es normal: a confirmar con Contabilidad.
