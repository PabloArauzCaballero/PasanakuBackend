# ALR-09 · Hay compras con dinero apartado sin pagar al negocio

Regla: `despliegue/alertas/reglas.yml` (`ALR-09`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Una o más compras del marketplace están en `PAGO_FALLIDO`, o llevan 8 intentos o más sin terminar. La persona ya no dispone de ese dinero y el negocio no lo recibió.

## Diagnóstico

En la bitácora de `publicidad`, buscar «revisarla»: da el identificador de la compra, su estado y la clase del fallo. Hay dos casos:

1. **`ENTREGA_CONFIRMADA` con varios intentos: el pago está pendiente.** `nucleo-financiero` o `tarifas` no contestan, o la comisión está mal cargada (`AP-CU13-06`). Se sigue reintentando solo, cada vez más espaciado.
2. **`PAGO_FALLIDO`: `nucleo-financiero` lo rechazó por una regla**, por ejemplo falta la cuenta contable (`AP-CU13-07`). No se reintenta solo.

## Acciones seguras

- Caso 1: arreglar la causa (levantar el servicio o corregir la comisión). La compra se paga sola y una sola vez; no hay que tocarla.
- Caso 2: anotar el identificador de la compra y escalar. El dinero sigue apartado mientras tanto.
- En ningún caso repetir el pago a mano ni editar la compra o el mayor en la base: puede pagarse dos veces.

## Recuperación

- Caso 1: automática después de arreglar la causa; el próximo intento puede tardar hasta 30 minutos.
- Caso 2: **pendiente.** Todavía no hay pantalla ni operación para volver a intentar un `PAGO_FALLIDO`; lo resuelve el equipo de `publicidad`.

## Validación

- El panel «Compras trabadas» del tablero «Colas y mensajes trabados» vuelve a cero. El aviso de resuelta tarda unos 25 minutos más. Si `publicidad` está caída no hay medida: la alarma queda como estaba, no se da por resuelta.

## Escalamiento

- Todo `PAGO_FALLIDO`: dueño de `publicidad`, con el identificador de la compra.
- Si hay dinero apartado de varias personas o pasó un día: también al responsable de Tesorería.
