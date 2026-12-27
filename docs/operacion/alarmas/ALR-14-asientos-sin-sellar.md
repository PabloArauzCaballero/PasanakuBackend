# ALR-14 · Hay asientos fuera del sello de transparencia

Regla: `despliegue/alertas/reglas.yml` (`ALR-14`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- El control diario encontró asientos del libro que ningún sello cubre. No falta dinero: falta sellarlos.

## Diagnóstico

1. En Grafana, `aportaya_transparencia_control_del_sello_asientos_sin_sellar`: cuántos son y desde qué día.
2. En la bitácora de `transparencia`, la corrida de las 04:25 y el sello del último período recaudado.
3. Si `transparencia` estuvo caída cuando cerró un período, es lo esperable.

## Acciones seguras

- Dejar `transparencia` sana y revisar que el evento de cierre de ese período se haya procesado.
- **No** tocar los sellos ni los asientos: son de solo inserción.

## Recuperación

- El sello se vuelve a intentar con el próximo cierre. Si el evento agotó sus intentos, hay que volver a publicarlo.

## Validación

- La corrida del día siguiente informa 0. El aviso de resuelta puede tardar hasta 26 horas.

## Escalamiento

- Si sigue dos días: dueño de `transparencia`.
