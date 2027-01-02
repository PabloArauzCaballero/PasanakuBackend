# ALR-88 · Se agotó el cupo de códigos por WhatsApp

Regla: `despliegue/alertas/reglas.yml` (`ALR-88`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Con el canal apagado no suena.

## Síntomas

- En la última hora identidad no mandó, o no comprobó, un código porque el total ya estaba gastado.
- `parte="alta"`: no se puede registrar quien no tiene correo. `parte="ingreso"`: tampoco puede entrar quien solo tiene celular.

## Diagnóstico

1. Mirar en Prometheus `aportaya_identidad_whatsapp_topes_agotados_total` por `parte`.
2. Contar los códigos por WhatsApp de las últimas 24 horas por red de origen: ¿pocas redes piden casi todo?

## Acciones seguras

- Si es abuso, bloquear esas redes en el borde. No subir los totales: por encima de los de la pasarela no sirve y arriesga el número.
- Avisar a Soporte que pida correo a quien quiera registrarse mientras dure.

## Recuperación

- Los cupos se liberan solos: el de confirmaciones a los 15 minutos, el de la hora a la hora y el del día a las 24 horas.

## Validación

- Pedir un código de prueba con un número propio. La alarma se apaga sola a la hora del último caso.

## Escalamiento

- Si vuelve a agotarse al liberarse, apagar el canal (`IDENTIDAD_WHATSAPP_HABILITADO=false`) y avisar al dueño.
