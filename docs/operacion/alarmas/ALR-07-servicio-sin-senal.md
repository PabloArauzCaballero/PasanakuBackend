# ALR-07 · Un servicio dejó de dar señales

Regla: `despliegue/alertas/reglas.yml` (`ALR-07`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Un servicio que mandó métricas en las últimas 6 horas lleva más de 5 minutos sin mandarlas; o Prometheus no responde y no se sabe nada de ninguno.

## Diagnóstico

1. Sistemas → Servicios: ¿figura caído?
2. En el servidor: `docker ps` y el log del servicio.
3. Si faltan **todos**: el problema es el Collector o Prometheus, no los servicios.
4. Un servicio retirado a propósito también la dispara: se cierra sola a las 6 horas.

## Acciones seguras

- Reiniciar el servicio afectado, o `otel-collector` y `prometheus` si faltan todos. Ninguno de los dos guarda datos del negocio.

## Recuperación

- El servicio vuelve a aparecer en el tablero en menos de un minuto.

## Validación

- La campana recibe «Resuelta: servicio sin señal».

## Escalamiento

- Si no arranca: dueño del servicio. Si es la base: [[postgres-down]].
