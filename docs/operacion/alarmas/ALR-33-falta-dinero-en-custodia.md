# ALR-33 · En custodia hay menos dinero del que debería haber

Regla: `despliegue/alertas/reglas.yml` (`ALR-33`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `CONTABILIDAD`. Los dos reciben el aviso en la campana del backoffice.

**Hoy está apagada** (`apagada` en la regla) hasta que se apruebe el cálculo de la función. Mientras tanto no avisa nadie.

## Síntomas

- Desde hace 15 minutos, en una o más monedas la cuenta de custodia tiene menos que lo que se debe a las personas, los grupos, los
  negocios y el fondo de garantía, más las comisiones e impuestos ya cobrados.
- El aviso dice en cuántas monedas, nunca cuánto.

## Diagnóstico

1. Ver si es un faltante de verdad o plata que todavía no llegó del recaudador:

```sql
SELECT * FROM aportes.fn_ops_diferencia_de_custodia();
```

   Si `faltan` es mayor que cero y `faltan_con_en_camino` es cero, la plata está cobrada y falta la liquidación del recaudador.
2. Si las dos son mayores que cero, Tesorería o Contabilidad abre el balance de comprobación en el backoffice y compara «Cuentas de
   custodia» con las cuentas de lo que se debe.
3. Buscar el último movimiento que sacó plata de la custodia antes de que empezara la alarma.
4. Ver si también suena `ALR-01` (lo que dice el banco), `ALR-22` o `ALR-27`. Si suena `ALR-27`, resolver esa primero: esta cuenta sale
   de los saldos que aquella dice que están mal.

## Acciones seguras

- No aprobar salidas de dinero hasta saber qué falta.
- **No** cargar un asiento para que cierre: taparía el faltante.

## Recuperación

- Liquidación demorada: reclamarla al recaudador. Al entrar, la alarma se resuelve sola.
- Un asiento equivocado: se corrige con un contraasiento, con la aprobación de dos personas.
- Si ya se pasan las comisiones a la cuenta de la empresa, revisar que la función reste esa cuenta: si no, avisa que falta sin ser así.

## Validación

- La consulta del diagnóstico da cero y a los 10 minutos llega el aviso de resuelta.

## Escalamiento

- En el momento a Contabilidad y a Sistemas. Si en una hora no hay explicación, al oficial de cumplimiento.
