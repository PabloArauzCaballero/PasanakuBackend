# ALR-26 · El control diario de las cadenas no terminó bien

Regla: `despliegue/alertas/reglas.yml` (`ALR-26`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Pasaron más de 26 horas sin una corrida completa. Corre una vez por día, a las 04:45 de La Paz.

## Diagnóstico

1. ¿`transparencia` está sana? Si no, seguir ALR-38.
2. En sus registros, buscar «control de cadenas»: dice cuántos grupos revisó y cuántos no pudo.
3. Los que no pudo revisar aparecen con «no se pudo revisar la cadena del grupo».

## Acciones seguras

- Mirar a mano los grupos que faltaron, en la página pública de verificación.
- Levantar lo que esté caído.

## Recuperación

- Automática en la próxima corrida completa.

## Validación

- La métrica `aportaya_transparencia_control_de_cadenas_ultimo_exito_epoch_segundos` tiene la fecha de hoy.

## Escalamiento

- Dos madrugadas seguidas sin éxito: dueño de `transparencia`.
