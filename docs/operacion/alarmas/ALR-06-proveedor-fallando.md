# ALR-06 · Un proveedor de mensajería está fallando

Regla: `despliegue/alertas/reglas.yml` (`ALR-06`, severidad ALTA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- Más del 20 % de las llamadas a un proveedor no fueron aceptadas en 30 minutos, con 5 llamadas o más.
- Efecto visible: hay personas que no reciben sus avisos o los reciben tarde.

## Diagnóstico

1. Sistemas → Proveedores: salud, porcentaje de error y adaptador en uso.
2. Tablero «Proveedores» de Grafana: ¿rechaza, tarda de más o no responde?
3. Sistemas → Webhooks: últimos acuses y su código de error.
4. Correo por Gmail: `despliegue/TEST.md`, «Correo por Gmail», explica cada código.

## Acciones seguras

- Si otro proveedor lleva el mismo canal: proponer un cambio de prioridad o apagar el que falla, en Sistemas → Proveedores. Lo aprueba otra persona.
- **Nunca** cambiar la fila del proveedor a mano en la base: no queda quién ni por qué.

## Recuperación

- Lo que no salió se reintenta solo hasta cinco veces; después queda en la cola muerta ([[ALR-08-mensajes-en-cola-muerta]]).

## Validación

- La campana recibe «Resuelta: proveedor fallando» y el porcentaje de error vuelve a bajar.

## Escalamiento

- Credencial rechazada: quien administra los secretos del entorno. Caída del proveedor: su soporte.
