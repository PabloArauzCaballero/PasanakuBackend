# ALR-27 · El saldo de una cuenta contable no da lo mismo que sus movimientos

Regla: `despliegue/alertas/reglas.yml` (`ALR-27`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- El control de las 04:10 encontró una o más cuentas del plan cuyo saldo guardado no es la suma de sus movimientos.

## Diagnóstico

1. Ver cuántas son y desde cuándo:

```sql
SELECT corrido_en, cuentas_distintas FROM nucleo_financiero.control_saldo_contable ORDER BY corrido_en DESC LIMIT 7;
```

2. En los registros de `nucleo-financiero` de esa hora está qué cuentas son.
3. Buscar qué cambió entre la última corrida en cero y la primera distinta: un despliegue, una carga manual o una restauración.

## Acciones seguras

- No cerrar el mes ni sacar balances hasta resolverlo: el cierre también compara y lo rechaza.
- **No** editar el saldo ni los movimientos: lo que manda son los movimientos.

## Recuperación

- Lo hace el dueño de `nucleo-financiero`, volviendo a calcular el saldo desde los movimientos después de encontrar la causa.

## Validación

- La corrida siguiente da 0.

## Escalamiento

- En el momento a Sistemas. Un saldo que se separa de sus movimientos es un defecto, no un error de carga.
