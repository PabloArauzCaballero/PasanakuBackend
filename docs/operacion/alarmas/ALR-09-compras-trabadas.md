# ALR-09 · Hay compras con dinero apartado sin pagar al negocio

Regla: `despliegue/alertas/reglas.yml` (`ALR-09`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Una o más compras del marketplace están en `PAGO_FALLIDO`, o llevan 8 intentos o más sin terminar. La persona ya no dispone de ese dinero y el negocio no lo recibió.

## Diagnóstico

1. En el log de `publicidad`, buscar «revisarla»: da el identificador de la compra, su estado y la clase del fallo.
2. Si fallan todas a la vez: mirar `nucleo-financiero` en el tablero «Servicios».
3. Si falla una sola: `nucleo-financiero` la está rechazando; el motivo es de esa compra.

## Acciones seguras

- Restablecer `nucleo-financiero` si está caído: las compras que todavía se reintentan se terminan solas.
- No repetir el pago a mano ni editar la compra o el mayor en la base: puede pagarse dos veces.

## Recuperación

- Las que quedaron en `PAGO_FALLIDO` no se reintentan solas: las resuelve Tesorería por el circuito de publicidad.

## Validación

- El panel «Compras trabadas» del tablero «Colas y mensajes trabados» vuelve a cero. El aviso de resuelta tarda unos 25 minutos.

## Escalamiento

- Si hay dinero apartado de varias personas o pasó un día: responsable de Tesorería y dueño de `publicidad`.
