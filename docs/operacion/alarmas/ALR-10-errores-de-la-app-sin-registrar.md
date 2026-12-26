# ALR-10 · Se descartan errores de las apps y las webs

Regla: `despliegue/alertas/reglas.yml` (`ALR-10`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Llegan tantos errores **distintos** en una hora que `auditoria` deja de registrar los nuevos (`motivo="grupos_nuevos"`).

## Diagnóstico

1. Tablero «Servicios», fila «Errores en las apps y las webs»: qué superficie subió.
2. ¿Hubo una versión nueva de esa app o web en la última hora?
3. En el backoffice, Sistemas → Errores: los más repetidos.

## Acciones seguras

- Si coincide con una versión nueva: volver a la anterior.
- No subir el tope para que la alarma calle: protege la base de una avalancha.

## Recuperación

- Los errores descartados no se recuperan; los que sigan ocurriendo se registran al pasar la hora.

## Validación

- El panel de descartes vuelve a cero y la campana recibe el aviso de resuelta.

## Escalamiento

- Dueño de la app o la web afectada. Si es la del portal de pagos o la billetera, avisar también a Soporte.
