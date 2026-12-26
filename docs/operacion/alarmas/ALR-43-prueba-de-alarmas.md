# ALR-43 · Prueba de las alarmas

Regla: `despliegue/alertas/reglas.yml` (`ALR-43`, severidad CRITICA para que recorra también el correo). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- Alguien pidió una prueba. No pasó nada.

## Diagnóstico

Cómo se pide, en el servidor:

```bash
docker exec "$(docker ps -qf name=alarmas)" python3 -B /alertas/evaluar_alarmas.py --prueba
```

En un minuto tiene que aparecer «Alarma: prueba de alarmas» en la campana de Sistemas.

## Acciones seguras

- Marcar el aviso como leído: eso deja constancia de quién lo vio.
- Se puede repetir cuando haga falta. No toca datos del negocio.

## Recuperación

- Se apaga sola a los 5 minutos.
- Si no llega: mirar el log de `alarmas`. Dice qué variable falta, o qué servicio no contestó.

## Validación

Quién la vio y cuándo, en la base:

```sql
SELECT rol_destinatario, creado_en, leido_en, leido_por
  FROM notificaciones.aviso_interno WHERE titulo = 'Alarma: prueba de alarmas' ORDER BY creado_en DESC LIMIT 2;
```

La prueba sirve si al menos una fila tiene `leido_por`.

## Escalamiento

- Si en 5 minutos no llegó, las demás alarmas tampoco están llegando: avisar a Sistemas en el momento.
