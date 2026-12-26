# ALR-59 · Hay compras, pagos o cobros de la empresa sin asiento

Regla: `despliegue/alertas/reglas.yml` (`ALR-59`, severidad ALTA). Responsable: rol `CONTABILIDAD`.
Escala a: `ADMIN_PLATAFORMA`. Umbral **provisorio**: 30 minutos.

## Síntomas

- En Compras o en Cobros, una factura, un pago o una cuenta sigue «Sin asentar» media hora después.
- El balance y los estados financieros no la incluyen. La plata de las personas no está en juego: son compras y ventas de la empresa.

## Diagnóstico

Ver qué falta, por qué y desde cuándo (sólo conteos):

```sql
SELECT * FROM aportes.fn_ops_hechos_sin_asentar(30);
```

**Motivo `EN_ESPERA`**: el libro lo tiene y no lo puede asentar. El hecho dice qué mirar:

1. **`PAGO_REGISTRADO` o `COBRO_REGISTRADO`**: falta la cuenta del banco de la empresa. `CUENTA_LOGICA_BANCO_PROPIO_BOB` está vacía en
   `nucleo-financiero`. Es lo esperable en un ambiente nuevo.
2. **`CUENTA_ABIERTA`**: es una venta de un tipo sin cuenta definida (`CUENTA_LOGICA_POR_COBRAR_…` e `INGRESO_…`).
3. **Todos a la vez**: no hay ningún mes abierto. Mirar Contabilidad → Períodos contables.
4. **Si no es ninguna**, buscar «guardado, sin asentar» en la bitácora de `nucleo-financiero`: dice la causa.

**Motivo `NO_LLEGO`**: el ERP lo avisó y el libro no lo guardó.

1. **¿Suena ALR-03?** El aviso no salió del ERP: seguir ese procedimiento.
2. **¿`nucleo-financiero` está sano y con `CONSUMO_DE_ASIENTOS_HABILITADO` en `true`?** Si no, levantarlo o encenderlo: al volver los procesa.
3. **Si está sano, lo rechazó**: el mensaje está en `aportaya.erp.hecho_contable.DLT` o `aportaya.erp.hecho_contable_anulado.DLT`. La
   bitácora de `nucleo-financiero` dice por qué.

## Acciones seguras

- Que **Contabilidad** defina la cuenta que falta y Sistemas la cargue en la variable. Para el banco propio, el plan trae 1.1.04 como
  provisoria. Ponerla es confirmar cuenta y banco: no la elige Sistemas.
- Abrir el mes que corresponda, desde Períodos contables.
- **No** cargar el asiento a mano: cuando el reintento lo asiente, quedaría dos veces.
- **No** usar una cuenta de la gente (1.1.01 a 1.1.03 o 2.1): la base la rechaza.

## Recuperación

- `EN_ESPERA`: sola. El libro reintenta cada 10 minutos y asienta cada documento una vez. Un documento de un mes ya cerrado cae en el
  primer mes abierto, con su fecha original.
- `NO_LLEGO`: corregida la causa, volver a mandar la cola muerta. El ERP también vuelve a avisar solo a los 6 días.

## Validación

- La consulta de arriba no devuelve filas, y en Compras y Cobros ya no dice «Sin asentar».

## Escalamiento

- Un día sin la cuenta definida, o un rechazo sin causa clara: `ADMIN_PLATAFORMA`.
- Antes de cerrar el mes tiene que estar resuelto: lo que se asiente después cuenta en el mes siguiente.
