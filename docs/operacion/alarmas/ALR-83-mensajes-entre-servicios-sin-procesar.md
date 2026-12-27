# ALR-83 · Mensajes entre servicios sin procesar

Regla: `despliegue/alertas/reglas.yml` (`ALR-83`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Umbral **provisorio**.

## Síntomas

- `aportaya_kafka_cola_muerta_total{topico=…}` subió en las últimas 24 horas: un consumidor no pudo procesar un mensaje.

## Diagnóstico

1. Backoffice → Sistemas → Mensajes sin procesar: cola, motivo y evento.
2. El log del consumidor dice por qué, con identificadores.
3. Si el tópico es de facturas de publicidad: [[facturacion-de-publicidad]].

## Acciones seguras

- Primero corregir la causa; después reprocesar ([[reproceso-cola-muerta]]). No borrar mensajes.

## Recuperación

- Reprocesar desde la bandeja: el consumidor descarta lo que ya había hecho.

## Validación

- La bandeja no muestra pendientes de ese tópico. La alarma se apaga sola 24 horas después de la última caída: que se apague no
  quiere decir que la cola esté vacía.

## Escalamiento

- Si el mensaje movía plata (aportes, entregas, cuentas por cobrar), avisar a Contabilidad.
