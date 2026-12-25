# ALR-30 · El almacén de archivos está fallando

Regla: `despliegue/alertas/reglas.yml` (`ALR-30`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Hubo más de cinco fallas en cinco minutos al guardar o leer archivos: fotos, documentos o comprobantes.

## Diagnóstico

En Grafana, `aportaya_almacen_fallas_total` por `operacion` y `causa`:

1. `causa="tiempo"`: el almacén no contesta. Está caído, colgado o saturado.
2. Otra causa: contesta con un error. Revisar credenciales, espacio en disco y que el depósito exista.
3. Un solo servicio afectado: su configuración. Todos: el almacén.

## Acciones seguras

- Reiniciar el almacén si está colgado.
- Liberar espacio de copias viejas ya verificadas.
- **No** borrar archivos del depósito a mano: son documentos de personas.

## Recuperación

- Las personas vuelven a subir el archivo; lo que no se guardó no quedó a medias.

## Validación

- El contador deja de subir y un archivo de prueba se sube y se abre.

## Escalamiento

- A los 30 minutos, a `ADMIN_PLATAFORMA`.
