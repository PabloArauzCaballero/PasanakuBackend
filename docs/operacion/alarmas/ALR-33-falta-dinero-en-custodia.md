# ALR-33 · En custodia hay menos dinero del que debería haber

Regla: `despliegue/alertas/reglas.yml` (`ALR-33`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice.

**Hoy está apagada** (`apagada` en la regla) hasta que se apruebe el cálculo de la función. Mientras tanto no avisa nadie.

## Síntomas

- Desde hace 15 minutos, en una o más monedas la cuenta de custodia tiene menos que lo que se debe a las personas, los grupos, los
  negocios y el fondo de garantía, más las comisiones e impuestos ya cobrados.
- El aviso dice en cuántas monedas, nunca cuánto.

## Diagnóstico

1. Ver en cuántas monedas falta:

```sql
SELECT * FROM aportes.fn_ops_diferencia_de_custodia();
```

   La alarma mira `faltan_con_en_camino`. Si solo `faltan` es mayor que cero no suena: la plata está cobrada y figura en «Bancos
   recaudadores», porque hoy ningún asiento la pasa a la custodia.
2. Mirar `en_negativo`. Si es mayor que cero, `cuentas_en_negativo` dice qué cuenta gastó más de lo que tenía (por ejemplo «2.1.03 BOB»,
   el fondo de garantía). Eso no es plata que falte en el banco: se arregla distinto, como dice Recuperación.
3. Tesorería o Contabilidad abre el balance de comprobación en el backoffice y compara «Cuentas de custodia» más «Bancos
   recaudadores» con las cuentas de lo que se debe.
4. Buscar el último movimiento que sacó plata de la custodia antes de que empezara la alarma.
5. Ver si también suena `ALR-01` (lo que dice el banco), `ALR-22` o `ALR-27`. Si suena `ALR-27`, resolver esa primero: esta cuenta sale
   de los saldos que aquella dice que están mal.

## Acciones seguras

- No aprobar salidas de dinero hasta saber qué falta.
- **No** cargar un asiento para que cierre: taparía el faltante.

## Recuperación

- Una cuenta en negativo: frenar lo que la gasta y decidir con Contabilidad de dónde se repone. No se corrige moviendo saldo de otra cuenta.
- Un asiento equivocado: se corrige con un contraasiento, con la aprobación de dos personas.
- Si ya se pasan las comisiones a la cuenta de la empresa, revisar que la función reste esa cuenta: si no, avisa que falta sin ser así.

## Validación

- La consulta del diagnóstico da cero y a los 10 minutos llega el aviso de resuelta.

## Escalamiento

- En el momento a Contabilidad y a Sistemas. Si en una hora no hay explicación, al oficial de cumplimiento.
