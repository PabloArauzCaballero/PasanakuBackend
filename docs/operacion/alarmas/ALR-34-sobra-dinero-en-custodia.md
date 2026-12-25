# ALR-34 · En custodia hay más dinero del que se puede explicar

Regla: `despliegue/alertas/reglas.yml` (`ALR-34`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice.

**Hoy está apagada** (`apagada` en la regla) hasta que se apruebe el cálculo de la función. Mientras tanto no avisa nadie.

## Síntomas

- Desde hace 15 minutos, en una o más monedas la custodia supera lo que se debe más las comisiones e impuestos cobrados.
- Suele ser plata de alguien que entró sin quedar a su nombre.

## Diagnóstico

1. Ver en cuántas monedas:

```sql
SELECT * FROM aportes.fn_ops_diferencia_de_custodia();
```

   La alarma mira `sobran_con_en_camino`.
2. En el backoffice, abrir el balance de comprobación y buscar qué cuenta recibió la contrapartida de la última entrada a custodia.
3. Revisar los depósitos sin identificar y los cobros que quedaron sin aplicar.

## Acciones seguras

- No retirar ni usar lo que sobra: hasta saber de quién es, se trata como plata ajena.
- **No** cargar un asiento a resultados para que cierre.

## Recuperación

- Cobro de una persona sin aplicar: aplicarlo por su circuito.
- Asiento equivocado: contraasiento, con la aprobación de dos personas.
- Si coincide con el cierre del año, que pasa los ingresos a resultados, avisar a Sistemas: hay que sumar esa cuenta a la función.

## Validación

- La consulta del diagnóstico da cero y a los 10 minutos llega el aviso de resuelta.

## Escalamiento

- A Contabilidad el mismo día. Si no aparece de quién es, al oficial de cumplimiento.
