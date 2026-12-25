---
tags:
  - arquitectura
  - adr
  - notificaciones
titulo: "ADR-086 — Avisos comerciales al teléfono"
estado: propuesta
fecha: 2026-12-25
---

# ADR-086 — Avisos comerciales al teléfono

> **Pendiente de confirmación del negocio** en los puntos marcados.

## Contexto

Se pidió una herramienta de avisos push con medición que use alguien que no es de sistemas. El servicio `notificaciones`
ya tenía el adaptador de Firebase y Apple y los avisos de la cuenta; no tenía campañas, permiso de marketing ni medición.

## Decisión

1. **Vive en `notificaciones`**, con prefijo propio `/campanas-push`. No es un servicio nuevo (regla 98.7): usa los mismos
   teléfonos y el mismo proveedor.
2. **El permiso de marketing es de `identidad`** (`consentimiento`, tipo `MARKETING`). `notificaciones` guarda una copia
   (`permiso_marketing`) que llega por evento. Sin «sí» vigente no sale nada. Gana la decisión más nueva; con la misma
   hora, el retiro.
3. **Dos personas**: `PUSH_CAMPANA_GESTIONAR` y `PUSH_CAMPANA_APROBAR` son un par incompatible, y la base además exige que
   quien revisa no sea quien creó.
4. **Una fila por persona y campaña**, reclamada con `SKIP LOCKED` y una reserva con vencimiento. Si el proceso muere entre
   la respuesta del proveedor y su anotación, no se reintenta a ciegas: se prefiere un aviso de menos a uno repetido.
5. **Descanso y tope** en `politica_marketing`, que solo agrega filas. Los valores sembrados (20:00 a 09:00, 2 cada 7 días)
   son **provisorios**: se informaron al usuario, que no los objetó, pero nadie los confirmó expresamente.
6. **Se mide lo que se puede medir.** «Aceptado» no es «recibido». «Recibido y visto» va siempre sin medición.
7. **La conversión se cuenta cuando el mayor aplica el pago**, no cuando se cobra, porque un cobro puede compensarse.
8. **El texto es igual para todos** y el destino sale de una lista cerrada de pantallas que no mueven dinero.

## Motivo

El pedido es que lo use alguien que no es de sistemas sin poder equivocarse solo: por eso la segunda persona, la prueba en el
teléfono propio y el conteo de personas antes de aprobar. Lo demás sale de no molestar y de no inventar números.

## Fuentes

- Firebase, *Understanding message delivery*: los datos de recepción son de Android; por eso «recibido» no se informa.
- Apple, *App Review Guidelines* 4.5.4: los avisos promocionales piden consentimiento explícito y una forma de darse de
  baja dentro de la app; por eso el permiso es separado y se retira desde la app.

## Qué falta para que salga de verdad

| Qué | Dónde se carga | De quién depende |
| --- | --- | --- |
| Encender el envío | `NOTIFICACIONES_CAMPANAS_HABILITADO=true` | Operación |
| Encender el push y elegir proveedor | `APORTAYA_NOTIFICACIONES_PUSH_HABILITADO`, `APORTAYA_NOTIFICACIONES_PUSH_PROVEEDOR` | Operación |
| Credenciales de Firebase | `APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO`, `_CUENTA`, `_CLAVEPRIVADA`, en el gestor de secretos | Quien administre la cuenta de Firebase |
| Credenciales de Apple | las `apns` de `ConfiguracionDePush` | Quien administre la cuenta de Apple |
| La pantalla de la app donde la persona da y retira el permiso | `/identidad/permiso-de-avisos` | E8 con E2 |
| Que Legal confirme el texto del permiso | `TextoDePermisoDeAvisos`, versión 1 | Legal |

Mientras tanto se prueba contra un doble declarado del proveedor.

## Alternativas descartadas

- **Guardar el permiso en `notificaciones`**: habría dos registros del mismo consentimiento.
- **Consultar a `identidad` por cada persona al enviar**: una llamada por destinatario, y el envío depende de otro servicio.
- **Personalizar el texto**: el dato de alguien terminaría en su pantalla bloqueada.

## Consecuencias

- Mientras la app no ofrezca el permiso, el público de toda campaña es cero personas: nadie recibe nada.
- Un aviso puede perderse, y queda contado como fallido, si el proceso muere justo después de que el proveedor aceptó.
- Los números de esta herramienta no se comparan con los de otras que cuentan «vistos»: acá eso no se informa.

## Cómo se verifica

- `CU180YCU182CampanaPushTest`, `CU181EnviarCampanaPushTest` y `CU181PermisoYConversionTest`: PostgreSQL real con el rol
  `svc_notificaciones`, dos réplicas, corte a la mitad, descanso, tope y conversión.
- `CampanasPushWebTest`: 401 y 403 por operación. `visual-avisos.e2e.ts`: tres anchos y dos temas.

## Ver también

[[CU-180 Armar y aprobar un aviso comercial al teléfono]] · [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]] ·
[[CU-182 Medir un aviso comercial sin inventar]]
