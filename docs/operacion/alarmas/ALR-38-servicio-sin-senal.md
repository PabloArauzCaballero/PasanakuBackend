# ALR-38 · Un servicio dejó de dar señales

Regla: `despliegue/alertas/reglas.yml` (`ALR-38`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Un servicio de la lista esperada dejó de mandar métricas hace unos 15 minutos, o nunca mandó (el colector repite 5 minutos el último dato, así que la alarma no suena a los 10); o Prometheus no responde y no se sabe nada de ninguno.

## Diagnóstico

1. Sistemas → Servicios: ¿figura caído?
2. En el servidor: `docker ps` y el log del servicio.
3. Si faltan **todos**: el problema es el Collector o Prometheus, no los servicios.
4. No se cierra sola: solo cuando el servicio vuelve a informar. Uno retirado a propósito se saca de `outbox.esquemas` en `reglas.yml`.
5. En el primer despliegue puede sonar mientras los servicios arrancan; se resuelve cuando informan.

## Acciones seguras

- Reiniciar el servicio afectado, o `otel-collector` y `prometheus` si faltan todos. Ninguno de los dos guarda datos del negocio.

## Recuperación

- El servicio vuelve a aparecer en el tablero en menos de un minuto; el aviso de «Resuelta» llega después de 10 minutos de calma.

## Validación

- La campana recibe «Resuelta: servicio sin señal».

## Escalamiento

- Si no arranca: dueño del servicio. Si es la base: [[postgres-down]].
