---
tags:
  - caso-uso
  - modulo/05-notificaciones-y-comunicaciones
codigo: CU-181
criticidad: alta
actores: [Operador de publicidad, Aprobador de publicidad, Participante]
normas: [Regla 90.2.8 — consentimiento; regla 96.3 — transiciones atómicas]
---

# CU-181 — Enviar un aviso comercial a quienes lo aceptaron

> **Objetivo.** Que el aviso llegue una sola vez a cada persona que lo aceptó, sin molestar de noche ni cansar, aunque el envío se corte a la mitad.

## Actores y disparador

- **Actor principal:** el sistema, en su corrida periódica.
- **Disparadores:** hay una campaña aprobada cuya fecha llegó.

## Precondiciones

1. El envío está encendido (`NOTIFICACIONES_CAMPANAS_HABILITADO`).
2. La persona tiene un [[permiso_marketing]] vigente para PUSH y un teléfono activo.

## Flujo principal

1. Se arma una fila de [[destinatario_campana]] por persona del público con permiso vigente, y la campaña pasa a `ENVIANDO`.
2. De a un lote, cada réplica reclama filas distintas y las reserva por un plazo.
3. Antes de mandar se vuelve a mirar el permiso, el tope y el descanso de la [[politica_marketing]].
4. Se llama al proveedor fuera de la transacción y se anota qué respondió.
5. Sin filas pendientes, la campaña queda `ENVIADA`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El proceso se cae a la mitad | Lo reclamado vuelve a estar disponible al vencer la reserva; nadie con envío confirmado lo recibe de nuevo |
| 2b | Se cae justo después de que el proveedor aceptó y antes de anotarlo | No se sabe si salió: se declara así y no se reintenta a ciegas |
| 3a | La persona retiró su permiso después de armarse el envío | No sale; queda `OMITIDO` |
| 3b | Ya recibió el máximo del período | No sale; queda `OMITIDO` |
| 3c | Es horario de descanso | Espera; no se pierde |
| — | Se pausa | Lo que falta espera; al reanudar sigue donde quedó |

## Postcondiciones

- Cada persona tiene una fila por campaña con su resultado, y como máximo un envío confirmado.

## Contrato · `openapi/notificaciones.yaml`

`/campanas-push/politica` (ver y cambiar descanso y tope). El envío no tiene ruta: lo hace un trabajo. El permiso llega por `aportaya.identidad.consentimiento_marketing_cambiado`.

La persona lo da y lo retira en `openapi/identidad.yaml`: `GET`, `PUT` y `DELETE /identidad/permiso-de-avisos`. Apagado
por omisión; permitir exige la versión del texto que leyó y retirar no exige nada. Cada «sí» es una fila de
[[consentimiento]] con versión, huella, fecha y origen; el «no» la sella con su fecha.

```ts
export const ErroresCU181 = {
  POLITICA_INVALIDA: 'AP-CU181-01',
  EL_TEXTO_CAMBIO: 'AP-CU181-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `POLITICA_INVALIDA` | El descanso empieza y termina a la misma hora, o el tope está fuera de rango |
| `EL_TEXTO_CAMBIO` | Se permite con una versión del texto que ya no es la vigente |

## Contrato · `openapi/identidad.yaml`

`/identidad/permiso-de-avisos` (ver, permitir, retirar): la persona decide en `identidad` y `notificaciones` se entera por evento.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `PoliticaDeMarketing` | Descanso en hora de La Paz y ventana del tope; puro |
| Molécula | `DestinatarioDeCampanaRepositorio` | Reclamo con `SKIP LOCKED`, permiso y conteos |
| Organismo | `CU181EnviarCampanaPush` · `AplicarPermisoDeMarketing` | El envío por lotes y la copia local del permiso |
| Organismo | `CU181PermitirAvisosComerciales` (identidad) | La constancia y su evento en una transacción |
| Página | `EnvioDeCampanas` · `ConsumidorDePermisoDeMarketingKafka` | El reloj y el borde con Kafka |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | `EnvioDeCampanas` (cada 10 s, con candado) | `PUSH_CAMPANA_APROBAR` para la política |

## Interfaz

- **App:** El aviso en la pantalla bloqueada; tocarlo abre una pantalla de la lista cerrada.
- **Backoffice:** Publicidad › Avisos al teléfono › Cuidado de las personas.

## Restricciones aplicables

`R-AUD-01` (la política de avisos solo agrega filas)

## Evidencia que deja

[[destinatario_campana]] · [[permiso_marketing]] · [[politica_marketing]]

## Criterios de aceptación

```gherkin
Dado una persona sin permiso de marketing vigente
Cuando sale una campaña para todos
Entonces esa persona no la recibe

Dado una persona que permitió los avisos
Cuando los retira
Entonces su constancia queda con fecha de retiro y deja de recibirlos

Dado dos réplicas enviando la misma campaña
Cuando terminan
Entonces cada persona la recibió una sola vez

Dado una persona que ya recibió el máximo del período
Cuando sale otra campaña
Entonces queda OMITIDO y no la recibe

Dada una campaña aprobada
Cuando se envía
Entonces cada persona la recibe una vez, con su texto y su pantalla, y la campaña termina

Dada una campaña que se está enviando
Cuando se la pausa y después se la reanuda
Entonces lo que faltaba espera y sigue donde quedó

Dada una campaña ya empezada
Cuando una persona retira su permiso
Entonces no la recibe

Dado el horario de descanso
Cuando hay una campaña por salir
Entonces no sale nada y a la mañana siguiente sigue sola

Dada una campaña con fecha
Cuando todavía no llegó su hora
Entonces no empieza

Dado un público elegido
Cuando sale la campaña
Entonces la reciben solo las personas de ese público

Dada la política sembrada como provisoria
Cuando alguien la cambia
Entonces queda decidida y la anterior no se borra

Dado una persona que nunca decidió
Cuando se consulta su permiso
Entonces está apagado, y retirarlo responde que no estaba

Dado el texto vigente del permiso
Cuando la persona lo acepta dos veces
Entonces queda una constancia con su versión y su huella, y un solo evento

Dado una persona que retiró el permiso
Cuando lo vuelve a dar
Entonces la constancia anterior queda sellada con su fecha y hay una nueva

Dado una persona que decide sobre sus avisos
Cuando se guarda
Entonces no cambia nada de otra persona ni de sus otros consentimientos

Dado un cambio de permiso
Cuando se publica
Entonces el evento lleva exactamente los campos del pacto con notificaciones
```

## Ver también

[[destinatario_campana]] · [[permiso_marketing]] · [[politica_marketing]] · [[ADR-086 Avisos comerciales al teléfono]]
