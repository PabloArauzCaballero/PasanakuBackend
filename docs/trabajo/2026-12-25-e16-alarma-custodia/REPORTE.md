# Reporte — Función para la alarma de custodia

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-alarma-custodia-20261225`, sobre `-h17` de E6 (`7d859e4dc`)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `fn_ops_diferencia_de_custodia()` dice en cuántas monedas falta o sobra, con y sin lo que va en camino | `integrationTest --tests '*DiferenciaDeCustodia*'` | PASS, [pruebas.txt](./evidencia/pruebas.txt) |
| H1.S1.M2 | Solo `rol_alarmas` la ejecuta, y ese rol no puede leer las cuentas | mismo comando | PASS |
| H1.S1.M3 | Una comisión de 100 en custodia no avisa, y no tapa un faltante de 60 | mismo comando | PASS |
| H1.S1.M4 | Una cuenta del plan, una cuenta lógica o un hecho contable nuevos hacen fallar la prueba hasta que se clasifiquen | `test --tests '*CustodiaClasificada*'` | PASS; probado agregando un hecho y una cuenta |
| H1.S1.M5 | Un recargo por mora o una cobertura ya no avisan que falta plata | `integrationTest --tests '*HechosEnCustodia*'` | PASS, 19 hechos y la secuencia de R1; sin restar 1.2.02 fallan 6 |
| H1.S1.M6 | El fondo de garantía sobregirado ya no tapa lo que les falta a las personas, y la función dice qué cuenta quedó en negativo | `integrationTest --tests '*Custodia*'` | PASS; sin el mínimo cero fallan 2 |
| H1.S1.M7 | Lo que el moroso debe ya no tapa plata que les falta a las personas o a los grupos; y la función nueva se aplica sobre una base que tenía la anterior | `integrationTest --tests '*Custodia*'` | PASS, los dos casos de R1 y el de lo retenido |

## A medias
Ninguna.

## Pendiente
Ninguna. Las reglas ALR-33 y ALR-34 las escribe E6.

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt)

## No cubierto
- El evaluador de alarmas llamando a la función: falta la regla.
- El esquema aplicado sobre el de `dev` y el de `test`: se probó en una base nueva y repetido.

- Se mira el total de cada cuenta: dentro de 2.1.02 un grupo en negativo todavía puede tapar a otro, y lo mismo entre personas en 2.1.01.

## Desvíos del plan
- El plan decía que la función no nombraría cuentas. R1 pidió decir cuál quedó en negativo: devuelve su código y moneda, sin importe. El importe se ve en el tablero de Tesorería.
- La prueba de los 19 hechos ahora parte de 1.000 en cada cuenta ajena: una entrega sola dejaba 2.1.02 en negativo.
- La base no compilaba sus pruebas: `BaseDeEntregas` no pasaba el `Outbox` que ahora pide `ConsumoDeReembolsos`. Se corrigió esa línea, que no es de este trabajo.

## Riesgos residuales
- El aporte y la entrega llegan al mayor por temas distintos y su orden no está garantizado. Si la entrega llega primero, 2.1.02 queda en negativo y avisa que falta hasta que entre el aporte. Las reglas de E6 esperan 15 vueltas seguidas, una por minuto: cubre un cruce breve, no un aporte trabado más tiempo. En ese caso el aviso nombra 2.1.02. No se ejercitó con mensajes reales.
- Un fondo que cubre sin tener la plata avisa en el acto, no recién al castigar la deuda.
- Las columnas sin «en camino» quedan en falta después de que un moroso paga: ningún asiento pasa 1.1.02 a 1.1.01. La alarma mira las otras.
- Las líneas de cada hecho están copiadas en la prueba: si un servicio cambia su asiento sin cambiar de cuenta u origen, esta prueba no se entera.
- Una cuenta en dólares mapeada por entorno tendría otro código y quedaría fuera (P3 de R1). Hoy no hay ninguna.
- `CustodiaClasificadaTest` no ve un traspaso hecho con un origen y cuentas que ya existen (por ejemplo, un AJUSTE contra capital). Ese caso lo avisa la alarma cuando ocurre.
- **El traspaso de comisiones a la empresa no va a bajar solo lo esperado.** Su asiento saca plata de la custodia pero no toca el ingreso: cuando exista, hay que restar su cuenta de destino en la función. Mientras no se haga, avisa que falta, que es el lado seguro.
- Lo mismo pasa si un cierre de año lleva los ingresos a resultados (3.2.01): avisaría que sobra.
- Lee el saldo guardado de cada cuenta. Si ese saldo se aparta del mayor, lo detecta ALR-27, no esta.

## Decisiones y ambigüedades
- Si lo que va en camino respalda: a confirmar con Contabilidad.
- Lo retenido es 4.1.01, 4.1.02, 2.2.01 y 2.2.02, menos lo devengado sin cobrar (1.2.01); y lo que el moroso le debe al fondo (1.2.02) se resta solo del fondo (2.1.03): en `garantia` no hay asiento que la use contra otra cuenta ajena. Decisión provisoria de la orquestadora; a confirmar con Contabilidad.
