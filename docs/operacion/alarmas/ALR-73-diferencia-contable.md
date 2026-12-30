# ALR-73 · El libro contable no coincide con las billeteras o con el banco

Regla: `despliegue/alertas/reglas.yml` (`ALR-73`, severidad CRITICA). Responsable: rol `CONTABILIDAD`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- El control encontró una diferencia a las 04:20 y seguía, por el mismo importe, a las 04:50. Hay un caso abierto por cada una.
- El aviso dice cuántos casos hay, nunca de quién ni cuánto.

## Diagnóstico

1. En Contabilidad › Diferencias del libro, ver qué comparación difiere:
   - una **masa** (personas, grupos, fondo, negocios, sin identificar): falta o sobra un asiento, o una billetera se movió sin él;
   - una **billetera**: su saldo no es la suma de sus movimientos;
   - la **custodia**: el libro y el banco no dicen lo mismo el día de esa conciliación.
2. Buscar la primera corrida con esa diferencia y qué pasó desde la anterior:

```sql
SELECT c.corrido_en, r.comparacion, r.moneda, r.resultado, r.confirmada
  FROM nucleo_financiero.resultado_control_contable r
  JOIN nucleo_financiero.control_contable c ON c.id = r.control_contable_id
 WHERE r.resultado <> 'IGUAL' AND c.corrido_en > now() - interval '7 days' ORDER BY c.corrido_en;
```

3. Ver si también suena `ALR-11` (dinero sin asentar) o `ALR-27` (saldo guardado). Si suena una, resolver esa primero.
4. Hechos que hoy mueven un lado solo, y dan diferencia aunque nadie se haya equivocado: la transferencia entre personas y grupos,
   y el pago de una deuda al fondo de garantía. Van en la explicación del caso.

## Acciones seguras

- Explicar el caso aunque todavía no esté corregido: así se sabe que alguien lo mira.
- **No** cargar un asiento solo para que cierre, ni editar un saldo.

## Recuperación

- Un asiento que falta se hace por su camino; uno equivocado, con un contraasiento.
- Con la causa corregida, esperar a la corrida siguiente. Otra persona de Contabilidad revisa la explicación y cierra el caso.

## Validación

- La comparación da «igual» y el caso queda cerrado. La alarma calla cuando no queda ninguno.

## Escalamiento

- Una diferencia en la custodia, en el momento a Tesorería. Cualquier caso sin explicar en un día, a Tesorería y a Sistemas.
