# ALR-17 · No queda ningún superusuario

Regla: `despliegue/alertas/reglas.yml` (`ALR-17`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `RESPONSABLE_SEGURIDAD`. Los dos reciben el aviso en la campana del backoffice, que no depende del correo. Umbral **provisorio**.

## Síntomas

- `identidad` tuvo que mandar un aviso obligatorio a los superusuarios de Sistemas y no encontró a ninguno activo.

## Diagnóstico

1. En Sistemas → Accesos, filtrar por los roles que reciben estos avisos: ¿no hay ninguno, o están dados de baja o bloqueados?
2. En la auditoría de accesos, quién quitó al último y cuándo.

## Acciones seguras

- Designar un superusuario siguiendo el alta normal, con aprobación de dos personas. No saltearla por urgencia.
- Mientras tanto, `RESPONSABLE_SEGURIDAD` revisa a mano los cambios de acceso del día.

## Recuperación

- Con un superusuario activo, los avisos siguientes salen solos. Los que no encontraron destinatario no se vuelven a mandar: revisarlos en la auditoría.

## Validación

- Un cambio de acceso de prueba le llega por correo al nuevo superusuario. La alarma se apaga sola a las 24 horas del último caso.

## Escalamiento

- Si el último superusuario fue quitado sin que nadie lo pidiera, es un incidente de seguridad.
