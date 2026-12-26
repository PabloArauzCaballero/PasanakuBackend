# ALR-65 · Se suspendió a un superusuario y nadie lo revisó

Regla: `despliegue/alertas/reglas.yml` (`ALR-65`, severidad CRITICA). Responsable: rol `ADMIN_PLATAFORMA`, que puede
revisarla. Escala a: `RESPONSABLE_SEGURIDAD`, que no la resuelve pero sigue el caso. Umbral **provisorio**: suena desde el primer minuto.

## Síntomas

- Una persona suspendió la cuenta de alguien con `SUPER_ADMIN`. Esa cuenta ya no entra: se cerraron sus sesiones y se le retiraron los roles.
- Si `quedan` es 0, hoy no hay ningún superusuario que pueda entrar.

## Diagnóstico

1. En Sistemas → Roles internos, «Pendientes de una segunda persona»: quién suspendió, a quién y por qué.
2. Hablar con las dos personas por un medio que no sea esa cuenta ni ese correo.
3. En la auditoría de accesos, qué hizo la cuenta suspendida, y también quien la suspendió, en las últimas horas.

## Acciones seguras

- **La suspensión correspondía:** aprobar la revisión. La cuenta sigue suspendida y ya se la puede dar de baja.
- **No correspondía:** rechazar la revisión. La cuenta vuelve activa y sin roles; cada rol se da de nuevo, y `SUPER_ADMIN` pide dos personas.
- La revisa alguien que no sea quien suspendió ni la persona suspendida. El sistema lo rechaza si es una de ellas.

## Recuperación

Si no queda ningún superusuario, se repone así, sin entrar a la base:

1. Alguien con `ACCESOS_ADMINISTRAR` (por ejemplo `ADMIN_PLATAFORMA` o `INTERNAL_IDENTITY_ADMIN`) asigna `SUPER_ADMIN` a una persona activa.
2. Otra persona con `ROLES_INTERNOS_GESTIONAR` aprueba el pedido.
3. La persona designada activa su segundo factor y entra. Hasta ese momento no cuenta como superusuario.

Si no hay dos personas que puedan hacer los pasos 1 y 2, seguir `docs/operacion/ingreso-al-backoffice.md`.

## Validación

- La alarma se apaga en la vuelta siguiente a la revisión, y `quedan` es 1 o más.

## Escalamiento

- Si quien suspendió no puede explicar por qué, es un incidente de seguridad: revisar también su cuenta.
