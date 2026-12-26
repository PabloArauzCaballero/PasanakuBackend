# ALR-36 · Un servicio responde con errores

Regla: `despliegue/alertas/reglas.yml` (`ALR-36`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Más del 5 % de las respuestas de un servicio fueron errores 5xx en 10 minutos, con 20 pedidos o más.
- Efecto visible: a algunas personas les falla una pantalla o una operación.

## Diagnóstico

1. Tablero «Servicios» de Grafana: qué servicio y qué rutas concentran los errores.
2. Tablero «Java y base»: ¿se quedó sin conexiones a la base, o sin memoria?
3. Sistemas → Despliegues: ¿empezó con un despliegue?
4. Log del servicio, por `traza`.

## Acciones seguras

- Volver a la versión anterior si empezó con un despliegue.
- Reiniciar **solo** ese servicio si está sin memoria o sin conexiones.
- No reintentar a mano operaciones de dinero: esperá a saber si se registraron.

## Recuperación

- El porcentaje baja solo cuando dejan de entrar errores; la alarma se cierra en unos 10 minutos.

## Validación

- La campana recibe «Resuelta: servicio con errores».

## Escalamiento

- Si es `nucleo-financiero`, `aportes` o `entregas`: tratarlo como riesgo financiero y avisar a Tesorería.
