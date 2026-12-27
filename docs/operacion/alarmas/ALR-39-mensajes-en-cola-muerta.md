# ALR-39 · Hay mensajes que no salieron

Regla: `despliegue/alertas/reglas.yml` (`ALR-39`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Hay envíos que agotaron sus intentos (`notificaciones.cola_muerta`) y nadie los reprocesó.
- No es la cola muerta de Kafka: esa se atiende con [[reproceso-cola-muerta]].

## Diagnóstico

1. Sistemas → Proveedores y el tablero «Proveedores»: qué canal falla.
2. `SIN_PROVEEDOR_PARA_CANAL`: no hay ningún proveedor encendido para ese canal.
3. `AGOTADOS_LOS_REINTENTOS`: el proveedor lo rechazó en todos los intentos.

## Acciones seguras

- Primero arreglar la causa (proveedor apagado, credencial vencida). Reenviar antes solo repite la falla.
- No borrar filas de la cola muerta: son la constancia de quién no recibió su aviso.

## Recuperación

- **Pendiente:** todavía no hay una pantalla para reenviar ni para dar por revisado un envío; la alarma sigue abierta hasta que `reprocesado_en` se complete.

## Validación

- El número del tablero vuelve a cero y la campana recibe el aviso de resuelta.

## Escalamiento

- Avisos de cobro que no llegaron: avisar a Soporte, porque a esas personas les puede vencer la cuota sin saberlo.
