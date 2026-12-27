# ALR-62 · Un cambio de acceso no se puede guardar en los chats

Regla: `despliegue/alertas/reglas.yml` (`ALR-62`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_COLA_DETENIDA`.

## Síntomas

- `conversaciones` recibió un cambio en quién atiende un negocio y no pudo aplicarlo **ni** negar el acceso. Lo reintenta sin
  fin: el acceso sigue como estaba y los cambios que vienen detrás en la misma partición esperan.

## Diagnóstico

1. En la bitácora de `conversaciones`, buscar `sin aplicar ni marcar`: la falla está al lado.
2. Causas habituales: permisos del rol `svc_conversaciones` sobre `miembro_socio_chat`, o un esquema que no coincide con la
   versión desplegada.

## Acciones seguras

- Corregir la causa (volver a aplicar el esquema o los permisos). No mover a mano la posición del grupo de consumo: se
  perdería el cambio.
- Si el cambio era una baja, esa persona **conserva el acceso** hasta que se aplique: corregir la causa no puede esperar.

## Recuperación

- Sola: el siguiente reintento aplica o marca el cambio.

## Validación

- Deja de aparecer `sin aplicar ni marcar` y la alarma se resuelve sola unos minutos después.

## Escalamiento

- Desde el primer aviso: `RESPONSABLE_SEGURIDAD`.
