# Reporte — Función para la alarma de custodia

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-alarma-custodia-20261225`, sobre `-h17` de E6 (`7d859e4dc`)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `fn_ops_diferencia_de_custodia()` dice en cuántas monedas falta o sobra, con y sin lo que va en camino | `integrationTest --tests '*DiferenciaDeCustodia*'` | PASS, [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Solo `rol_alarmas` la ejecuta, y ese rol no puede leer las cuentas | mismo comando | PASS |
| H1.S1.M3 | Una comisión de 100 en custodia no avisa, y no tapa un faltante de 60 | mismo comando | PASS |
| H1.S1.M4 | Una cuenta del plan, una cuenta lógica o un hecho contable nuevos hacen fallar la prueba hasta que se clasifiquen | `test --tests '*CustodiaClasificada*'` | PASS; probado agregando un hecho y una cuenta |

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
- `CustodiaClasificadaTest` no ve un traspaso hecho con un origen y cuentas que ya existen (por ejemplo, un AJUSTE contra capital). Ese caso lo avisa la alarma cuando ocurre.
- **El traspaso de comisiones a la empresa no va a bajar solo lo esperado.** Su asiento saca plata de la custodia pero no toca el ingreso: cuando exista, hay que restar su cuenta de destino en la función. Mientras no se haga, avisa que falta, que es el lado seguro.
- Lo mismo pasa si un cierre de año lleva los ingresos a resultados (3.2.01): avisaría que sobra.
- Lee el saldo guardado de cada cuenta. Si ese saldo se aparta del mayor, lo detecta ALR-27, no esta.

## Decisiones y ambigüedades
- Si lo que va en camino respalda: a confirmar con Contabilidad.
- Lo retenido es 4.1.01, 4.1.02, 2.2.01 y 2.2.02, menos lo devengado sin cobrar (1.2.01). Decisión provisoria de la orquestadora; a confirmar con Contabilidad.
