# ALR-24 · Cambió la cuenta de cobro de un negocio y nadie se enteró

Regla: `despliegue/alertas/reglas.yml` (`ALR-24`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice. La métrica llega con la publicación de E3 que la agrega; antes, la alarma no tiene qué medir.

## Síntomas

- `publicidad` cambió la cuenta donde cobra un negocio y no encontró a quién mandarle el aviso.

## Diagnóstico

1. En los registros de `publicidad`, buscar el aviso sin destinatario: trae el identificador del negocio.
2. Ver quién pidió el cambio y cuándo.

## Acciones seguras

- Llamar al negocio por un contacto que ya se tenía **antes** del cambio.
- Si no lo pidió, frenar sus cobros y seguir el procedimiento de incidentes de seguridad.

## Recuperación

- Cargarle al negocio un contacto que reciba los avisos.

## Validación

- El negocio confirmó la cuenta. Pasadas 24 horas sin otro caso la alarma se apaga.

## Escalamiento

- En el momento si el negocio dice que no fue: es el patrón de fraude más barato que hay.
