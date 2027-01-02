---
tags:
  - caso-uso
  - modulo/05-notificaciones-y-comunicaciones
codigo: CU-80
criticidad: alta
actores: [Sistema, Proveedor de mensajería]
normas: [Consumidor financiero, protección de datos, deber de reserva]
---

# CU-80 — Despachar una notificación desde el outbox

> **Objetivo.** Que avisar sea **confiable y no invasivo**: el mensaje sale porque
> ocurrió un hecho registrado, sale una sola vez, y no sale si el destinatario no
> quiere o si la norma manda callar.

## Actores y disparador

- **Actor principal:** el trabajador del outbox.
- **Actor secundario:** proveedor de mensajería (WhatsApp, push, SMS, correo).
- **Disparador:** un `evento_dominio` pendiente con una
  [[evento_notificable]] configurada.

## Precondiciones

1. Existe [[plantilla_mensaje]] con [[version_plantilla]] aprobada para el evento
   y el canal.
2. El destinatario tiene [[canal_vinculado]] verificado.
3. El evento no está marcado como reservado ([[CU-44 De alerta de monitoreo a reporte de operación sospechosa]]
   **no notifica al titular**).

## Flujo principal

1. El trabajador toma el evento con `SELECT … FOR UPDATE SKIP LOCKED`: dos réplicas
   nunca procesan el mismo.
2. Se resuelve el destinatario y se consulta [[preferencia_notificacion]]: canal
   preferido, horario permitido y si optó por no recibir esa categoría.
3. Se verifica [[lista_supresion]]: un número dado de baja no recibe nada, aunque
   el evento lo pida.
4. Se crea [[notificacion]] y se renderiza la plantilla con sus variables. **Los
   datos sensibles no viajan en el cuerpo**: se manda el monto y el concepto, nunca
   el número de cuenta ni el documento.
5. Se encola [[envio_notificacion]] con `clave_idempotencia` derivada de
   `(evento_id, destinatario, canal)`: el reintento del trabajador no duplica el
   mensaje (`R-NOT-01`).
6. El adaptador del proveedor envía y devuelve su identificador; se registran los
   [[evento_entrega_mensaje]] a medida que llegan los acuses (enviado, entregado,
   leído, fallido).
7. Si el mensaje incluye una acción —pagar, confirmar—, el enlace se firma con
   [[token_verificacion]] de un solo uso y vencimiento corto, y queda registrado en
   [[enlace_pago_notificado]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Fuera del horario permitido | Se reprograma para la primera hora hábil: cobrar a las 3 de la mañana es una mala práctica, no una eficiencia |
| 3a | Destinatario en lista de supresión | No se envía; queda constancia del motivo. **Nunca se fuerza un envío suprimido** |
| 6a | El proveedor falla | Reintento con espera exponencial hasta el máximo; agotado, va a [[cola_muerta]] y se avisa al equipo |
| 6b | El proveedor responde éxito y después reporta fallo | El estado se actualiza con el acuse: manda el último evento, no el primero |
| 1a | El evento ya fue notificado | La clave de idempotencia lo corta antes de gastar un envío |
| — | Identidad pide el aviso de un cambio de acceso de operador (`identidad.aviso_de_acceso_solicitado`, forma v1 de [[CU-08 Asignar y revocar roles de operador]]) | Se despacha `ACCESO_DE_OPERADOR_CAMBIADO` por CORREO a cada destinatario de la carga (el afectado y los oficiales de cumplimiento vigentes), con la plantilla `ACCESO_DE_OPERADOR_CAMBIADO_CORREO` para el afectado y `ACCESO_DE_OTRO_OPERADOR_CAMBIADO_CORREO` para los demás. El `event_id` se registra en `evento_consumido` en la misma transacción: el mismo aviso entregado dos veces no crea una segunda notificación. Una carga que no es la v1 (otra versión, otro canal, sin destinatarios) o sin `event_id` se rechaza sin darla por consumida. Un destinatario sin correo verificado no recibe nada y queda el rastro `notificacion_suprimida` |
| — | El evaluador de alarmas pide avisar a los superusuarios de sistemas (`POST /identidad/avisos/superusuarios` de identidad, que publica `identidad.aviso_a_superusuarios_solicitado`, v1: `version`, `destinatarios`, `alarmas` con `codigo`, `situacion` y `prueba`), o `notificaciones` publica `notificaciones.alarmas_sin_revisar` porque el evaluador dejó de andar, e identidad pide el mismo aviso | Se despacha `ALARMA_CRITICA_DEL_SISTEMA` por CORREO, uno por persona con todas las alarmas del pedido. Solo códigos y situaciones: ningún importe ni dato de personas. Los destinatarios son quienes tienen `SUPER_ADMIN`, `ADMIN_PLATAFORMA` o `SYSTEMS_ADMIN` con la cuenta activa; si no hay ninguno, identidad responde `AP-CU08-19` y no sale nada. Repetir la clave o el evento no manda otro. Tiene su propia parte del cupo de correo, contada en correos: con ella llena, las alarmas esperan y los avisos a las personas siguen saliendo, y al revés. Que es una prueba lo dice el pedido, no el número de la alarma |
| — | Identidad publica a qué correo confirmado se le puede escribir a una persona (`identidad.correo_de_contacto_actualizado`, v1: `usuarioId`, `correoCifrado`, `versionLlave`, `vigenteDesde`) | Se registra como único canal CORREO activo en [[canal_vinculado]]; la casilla anterior deja de serlo. `correoCifrado` vacío: ya no hay correo confirmado. El correo viaja cifrado y atado a la persona ([[ADR-092 Primer autenticador, códigos de respaldo e invitaciones]]). Quien pidió no recibir correos sigue sin recibirlos |
| — | Mensaje regulatorio obligatorio (vencimiento de plazo, cambio de tarifario) | **Ignora la preferencia comercial** pero respeta la supresión legal; se marca `es_obligatorio` |

## Postcondiciones

- Un hecho, un mensaje; con su acuse o su motivo de no envío.
- Ningún dato sensible viajó por el canal.

## Contrato · `openapi/notificaciones.yaml`

```ts
export const EntradaCU80 = z.object({
  eventoDominioId: z.string().uuid(),
  destinatarioId:  z.string().uuid(),
  canal:  z.enum(['WHATSAPP','PUSH','SMS','CORREO','BANDEJA']),
  plantillaCodigo: z.string().max(40),
  variables: z.record(z.string()),
  esObligatorio: z.boolean().default(false),
}).strict()

export const SalidaCU80 = z.object({
  notificacionId: z.string().uuid(),
  envioId: z.string().uuid().nullable(),
  estado: z.enum(['ENCOLADA','ENVIADA','SUPRIMIDA','REPROGRAMADA','FALLIDA']),
  motivoNoEnvio: z.string().nullable(),
  reprogramadaPara: z.string().datetime().nullable(),
}).strict()

export const ErroresCU80 = {
  SIN_PLANTILLA_APROBADA: 'AP-CU80-01',
  CANAL_NO_VERIFICADO:    'AP-CU80-02',
  DESTINATARIO_SUPRIMIDO: 'AP-CU80-03',
  EVENTO_RESERVADO:       'AP-CU80-04',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU80-05',
  TOKEN_DE_DISPOSITIVO_INVALIDO: 'AP-CU80-06',
  CANAL_PUSH_BLOQUEADO_POR_USUARIO: 'AP-CU80-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_PLANTILLA_APROBADA` | No hay plantilla vigente y aprobada para ese evento y canal: no se improvisa el texto |
| `CANAL_NO_VERIFICADO` | El teléfono o el correo del destinatario no está verificado |
| `DESTINATARIO_SUPRIMIDO` | Está en [[lista_supresion]] para esa categoría; **nunca se fuerza el envío** |
| `EVENTO_RESERVADO` | Otra réplica lo tomó con `SKIP LOCKED`; no es falla, es concurrencia sana |
| `FILTRO_DE_LISTADO_INVALIDO` | El listado de plantillas recibió un estado de aprobación desconocido, o `antesDe` sin `antesDeId` (o al revés) |
| `TOKEN_DE_DISPOSITIVO_INVALIDO` | El alta del canal push trajo un token fuera de `^[A-Za-z0-9:_.-]{20,255}$` o una plataforma que no es `ANDROID`/`IOS` |
| `CANAL_PUSH_BLOQUEADO_POR_USUARIO` | La persona pidió no recibir push (`BLOQUEADO_POR_USUARIO`): registrar otro token no lo revierte |

**Plantillas para Auditoría (backoffice carril A · A6).** `GET /notificaciones/plantillas`
(`listarPlantillas`, `AUDITORIA_LEER`) lista una fila por versión de plantilla con su código, evento,
canal, categoría y estado de aprobación del proveedor, si está activa, idioma y vigencia. Sin filtro trae
todos los estados de aprobación. **No devuelve asunto, cuerpo, botones ni media**: dice qué plantilla rige,
no lo que dice. Pagina por `(vigenteDesde, versionId)` de la más reciente a la más antigua. No hay permiso de
mensajería sembrado; `AUDITORIA_LEER` es el único que aplica.

**Avisos internos para operadores (campana del backoffice).** `GET /avisos-internos`, `POST /avisos-internos/{id}/leido`, `POST /avisos-internos/marcar-todos-leidos`, `POST /avisos-internos`.
Gestiona los avisos persistentes en [[aviso_interno]] dirigidos a un operador, a un rol o a un permiso (ej. alertas de cumplimiento, revisiones de catálogo pendientes, fallas de despliegue o un ticket vencido que nadie tomó, que va a `TICKET_ATENDER`). La campana se abre con `AUDITORIA_LEER`, `ADMIN_PLATAFORMA` o `TICKET_ATENDER`, y cada uno ve, cuenta y marca solo lo dirigido a su persona o a un código de su token. Un aviso a un rol o a un permiso es una sola fila: el primero que lo marca lo da por leído para todos.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `renderizarPlantilla(version, variables)` | Interpolación pura, con escape; falla si falta una variable |
| Átomo | `ventanaDeEnvio(preferencia, ahora)` | Devuelve enviar ahora o cuándo; puro |
| Molécula | `NotificacionRepositorio` · `SupresionRepositorio` · `AvisoInternoRepositorio` | |
| Molécula | `AdaptadorWhatsApp` · `AdaptadorPush` | Un adaptador por proveedor, detrás de la misma interfaz |
| Organismo | `CU80DespacharNotificacion` · `GestionarAvisosInternos` | Consumidor del outbox y gestor de avisos internos |
| Página | `AvisosInternosController` | Campana y bandeja de avisos en backoffice |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `notificacion.enviada` | Actualización de la bandeja del usuario | Interno |
| `notificacion.fallida` | Reintento y, agotado, cola muerta con aviso | — |
| — | Trabajo que reprograma los envíos fuera de horario | — |

## Interfaz

- **App:** [[bandeja_entrada]] con el histórico y el detalle de cada aviso. **D-15 (Pablo, 2026-12-03, «siempre en bandeja»):**
  todo aviso que sale —por correo, push o ambos— deja también su fila en la bandeja, una sola por hecho y destinatario.
- **Backoffice:** campana de avisos en el shell y monitor de envíos con tasa de entrega por canal y la cola muerta.

## Restricciones aplicables

`R-NOT-01` · `R-NOT-02` · `R-NOT-04` · `R-SEG-02` · `R-AUD-04`

## Evidencia que deja

[[notificacion]] · [[envio_notificacion]] · [[evento_entrega_mensaje]] ·
[[cola_muerta]] si agota reintentos · [[lista_supresion]] consultada · [[aviso_interno]]

## Criterios de aceptación

```gherkin
Dado un evento de dominio con plantilla aprobada y destinatario verificado
Cuando el trabajador lo procesa
Entonces existe un envio_notificacion con clave de idempotencia
Y el proveedor recibió exactamente un mensaje

Dado el mismo evento reprocesado tras un reinicio
Cuando se consume otra vez
Entonces no se genera un segundo envío

Dado un destinatario en lista de supresión
Cuando se procesa el evento
Entonces el estado es SUPRIMIDA con su motivo y no hay envío

Dado un pedido de aviso de soporte
Cuando se registra
Entonces queda un solo evento para el despacho

Dado alguien que pidió no recibir una categoría
Cuando quien administra un grupo consulta
Entonces se le dice que sí para esa y que no para otra

Dado alguien que pidió no recibir nada
Cuando quien administra un grupo consulta por cualquier categoría
Entonces se le dice que sí

Dado un evento fuera del horario permitido
Cuando se procesa
Entonces queda REPROGRAMADA para la primera hora hábil

# Alarmas críticas por correo (condición 173)
Dadas dos alarmas en un pedido
Cuando notificaciones lo consume dos veces
Entonces cada superusuario tiene un solo correo con las dos, sin variables sin resolver

Dado un superusuario sin correo comprobado
Cuando notificaciones consume el pedido
Entonces a él no le sale y queda el rastro, y a los demás sí

Dada la alarma de prueba
Cuando notificaciones consume el pedido
Entonces el correo dice que es una prueba

Dada una alarma reservada de Cumplimiento junto con otra
Cuando notificaciones consume el pedido
Entonces sale en un correo aparte que no dice cuál es

# Aviso de cambio de acceso de operador (CU-08 → CU-80)
Dado un aviso de acceso de operador pedido por identidad para un destinatario con correo verificado
Cuando notificaciones lo consume
Entonces el destinatario tiene en su bandeja una notificación ACCESO_DE_OPERADOR_CAMBIADO con la acción legible

Dado el mismo aviso de acceso entregado dos veces
Cuando notificaciones lo consume otra vez
Entonces no se crea una segunda notificación

Dado un aviso de acceso para un destinatario sin correo verificado
Cuando notificaciones lo consume
Entonces no se crea la notificación y queda el rastro de que no salió

# Siempre en bandeja (D-15, decisión de Pablo del 2026-12-03): todo aviso que sale deja su fila en la bandeja, una por hecho
Dado un hecho por IN_APP y PUSH (cadena PUSH>CORREO)
Cuando se confirma
Entonces salen la bandeja y el PUSH, y el usuario tiene UNA fila en su bandeja

Dado un hecho cuyo IN_APP no tiene plantilla aprobada
Cuando sale solo por CORREO
Entonces el correo igual deja su fila en la bandeja, con el texto aprobado

Dado un hecho SIN IN_APP cuyo PUSH va a la cola muerta
Cuando sale el CORREO de respaldo
Entonces sigue habiendo UNA fila en la bandeja (la del PUSH)

# Cadena de respaldo en los avisos de D-16 (R12-22, REV-12 final): el hecho sale por la bandeja y por el PRIMER externo
# viable de `cadena_respaldo`; el siguiente es respaldo, no un segundo mensaje (igual que los avisos del ciclo)
Dado un integrante con PUSH y CORREO verificados y proveedores activos
Cuando llega GRUPO_COMPLETO, otra vez el mismo evento y una re-publicación del hecho
Entonces sale UN externo (PUSH, primero de la cadena), el CORREO queda de respaldo en CREADA y hay UNA fila de bandeja, la del IN_APP

Dado un integrante SIN push verificado y con CORREO verificado
Cuando llega GRUPO_COMPLETO
Entonces el hecho cae al siguiente de la cadena y sale por CORREO (un solo externo)

Dado un GRUPO_COMPLETO que salió por PUSH con el CORREO de respaldo
Cuando el envío PUSH va a la cola muerta
Entonces sale el CORREO y la bandeja sigue con UNA fila

Dado un integrante sin push y con CORREO verificado
Cuando llega GRUPO_COMPLETO, que no es obligatorio
Entonces queda en la app y no gasta un correo

Dado un integrante sin ningún canal externo verificado
Cuando llega GRUPO_COMPLETO
Entonces sale solo por la bandeja (IN_APP) y ningún externo

Dado un titular con PUSH y CORREO verificados y una obligación que vence hoy
Cuando el trabajo de recordatorios corre dos veces
Entonces sale UN externo (PUSH) y UNA fila de bandeja, la del IN_APP

# Plantillas para Auditoría (backoffice carril A)
Dada una plantilla aprobada y otra en borrador, cada una con su versión
Cuando Auditoría abre las plantillas
Entonces ve las dos con su estado de aprobación y su versión, sin cuerpo ni asunto

Dadas dos versiones de plantilla
Cuando Auditoría recorre las plantillas de a una
Entonces ve cada versión una sola vez, de la más reciente a la más antigua, y la última página cierra sin cursor

# Grupo completo y entrega acreditada (condición 96, 2026-12-25). Reemplaza a D-16: el evento trae a quién avisar y no se le
# pregunta nada al dueño, porque esas consultas nunca se construyeron. El sorteo ya no se publica: el turno sale con turnos_asignados.
Dado un grupo que arranca y una persona con dos cupos
Cuando llega grupos.grupo_iniciado
Entonces cada persona recibe un solo aviso GRUPO_COMPLETO con el nombre del grupo, los cupos y la fecha en que arranca

Dado un desembolso que el proveedor confirmó
Cuando llega entregas.desembolso_acreditado con quien cobró
Entonces esa persona recibe ENTREGA_ACREDITADA una sola vez, con el importe solo dentro de la app

Dado un evento anterior que no dice de quién es
Cuando notificaciones lo consume
Entonces no sale ningún aviso y el evento queda consumido

# Avisos de movimientos (E12, 2026-12-25): recarga, transferencia recibida, retiro pedido, enviado y fallido, cuenta de retiro
# nueva (de la persona o del negocio), aporte que no quedó o se revirtió, turno que le tocó y cada paso de una compra. El evento dice de quién es; no los frena el horario ni una baja, y no se pueden apagar.
Dado un retiro pedido, enviado o fallido
Cuando notificaciones lo consume a cualquier hora
Entonces quien lo pidió tiene un solo aviso, con el importe dentro de la app y sin él en la pantalla bloqueada
Y el retiro pedido y la cuenta de retiro nueva preguntan «¿No fuiste vos?» y llevan a soporte

Dado un movimiento de hace más de la antigüedad máxima
Cuando notificaciones lo consume al encenderse
Entonces el aviso queda en la app con la fecha del hecho y no sale al teléfono ni al correo
Y el de seguridad sale igual

Dado una venta por entregar que llega después de que esa compra se canceló, venció o se entregó
Cuando notificaciones la consume
Entonces no avisa al negocio que tiene que entregarla

# Avisos del expediente (E12, 2026-12-25; regla 91.4): expediente abierto, plazo por vencer, respuesta al descargo, firmeza y respuesta a
# la apelación. El plazo corre desde que el aviso quedó guardado y `garantia` recibe la constancia (`notificaciones.aviso_guardado`).
# Alta del token del dispositivo (push): el emisor lee el canal PUSH de canal_vinculado, y este es el único camino que lo escribe
Dado un participante autenticado con un token de dispositivo nuevo
Cuando registra su canal push
Entonces queda un canal PUSH activo y verificado suyo y el emisor lo ve

Dado un participante que ya registró su token
Cuando repite el mismo alta
Entonces es la misma fila y no se duplica nada

Dado tokens de 20 y de 255 caracteres, los extremos válidos
Cuando se registran
Entonces entran enteros y el emisor ve el último

Dado un participante con un token ya registrado
Cuando FCM lo rota y registra el token nuevo
Entonces el anterior queda dado de baja y el emisor ve solo el nuevo

Dado un participante con canal push activo
Cuando cierra sesión y se da de baja el canal
Entonces el emisor ya no ve canal, repetir la baja no hace nada y volver a registrar reactiva la misma fila

Dado un dispositivo cuya persona anterior no cerró sesión
Cuando otra persona registra el mismo token
Entonces el canal pasa a la persona nueva y la anterior queda sin push

Dado un canal push registrado
Cuando el emisor consulta el canal verificado de la persona
Entonces ve el token y, tras la baja, ninguno

Dado el aviso «alguien intentó abrir una cuenta con tus datos» para su dueño con correo verificado
Cuando notificaciones lo consume
Entonces el dueño recibe UNA notificación sin variables sin resolver, y la segunda entrega del mismo evento no crea otra

Dado un aviso con un tipo notificable fuera de los dos conocidos
Cuando se construye
Entonces se rechaza sin consumir

# L11 (2026-12-12) · plantillas con revisión de cuatro ojos: crear o editar deja una versión PENDIENTE que otro operador aprueba
Dado una plantilla nueva propuesta por un operador
Cuando otro operador aprueba su versión
Entonces la plantilla se activa y CU-80 usa ese texto, que mientras estaba PENDIENTE no se usaba

Dado una plantilla vigente con una versión nueva PENDIENTE
Cuando otro operador la aprueba
Entonces la nueva rige y la anterior queda cerrada

Dado una versión nueva PENDIENTE
Cuando otro operador la rechaza con motivo
Entonces queda RECHAZADA con su motivo y la vigente sigue rigiendo

Dada una persona que recuperó su clave y tiene teléfono y correo vinculados
Cuando notificaciones recibe el aviso dos veces
Entonces sale una vez por la bandeja, una por el teléfono y una por el correo
Y su bandeja tiene una sola fila

Dada una persona que recuperó su clave sin teléfono ni correo vinculados
Cuando notificaciones recibe el aviso
Entonces queda en su bandeja

Dada una persona que cambió su clave con la sesión abierta
Cuando notificaciones recibe el aviso
Entonces su bandeja dice que la cambió con la contraseña anterior

Dado un cambio de acceso de un operador
Cuando se avisa al afectado y a cumplimiento
Entonces al afectado le dice que cambió su acceso y a cumplimiento que cambió el de otra persona, sin nombrarla

# El ticket vencido que nadie tomó va al permiso, no a un rol (E5, condición 306)
Dado un ticket vencido que nadie tomó
Cuando mira la campana quien tiene TICKET_ATENDER y después quien no lo tiene
Entonces el primero ve un solo aviso y el segundo no lo ve, no lo cuenta ni lo puede marcar

Dado un aviso dirigido a un permiso que una persona ya marcó
Cuando lo mira otra con el mismo permiso
Entonces figura leído también para ella y conserva quién lo leyó primero

Dado un cobro que el banco devolvió porque la cuenta está cerrada
Cuando notificaciones lo consume
Entonces el beneficiario recibe una sola vez qué corregir y que su plata sigue reservada

Dado un cobro devuelto y vuelto a pagar
Cuando se acredita el segundo pago
Entonces el beneficiario también recibe ese aviso

Dado un umbral cruzado con su evento
Cuando se consume dos veces
Entonces sale un solo correo a quien lo puso, sin cifras

# Cambio del correo de la cuenta (CU-09 §6)
Dado un correo cambiado
Cuando se consume su aviso
Entonces queda en la app y en cola al anterior

Dado el primer correo de una cuenta
Cuando se consume su aviso
Entonces queda solo en la app

Dado el texto del aviso
Cuando se siembra
Entonces no manda a recuperar la contraseña por código

Dado el mismo mensaje dos veces
Cuando llega al oyente
Entonces hay un solo aviso

Dado un mensaje mal formado
Cuando llega al oyente
Entonces se rechaza sin avisar

# Recuperar la cuenta con ayuda (E17)
Dada una persona a la que le están por devolver la cuenta a otro correo
Cuando notificaciones recibe el aviso
Entonces sale por todos sus canales con la fecha en que se habilita

Dado que no se sabe si el saldo se apartó
Cuando el hecho llega dos veces
Entonces hay un solo aviso, y si la compra ya se confirmó, ninguno de «no compres de nuevo»

Dado un aviso de acceso cuyo correo salio
Cuando corre la alarma
Entonces no lo cuenta; en cola vencido o con los reintentos agotados, si

Dada una recarga cobrada sin acreditar
Cuando sale su aviso
Entonces la bandeja y el push abren esa recarga
```

## Ver también

[[CU-69 Invitar a un contacto y registrar sus referencias]] · [[CU-70 Registrar un evento de reputación]] · [[CU-81 Programar recordatorios de aporte]] · [[CU-82 Procesar una respuesta entrante]] · [[CU-83 Enrutar el envío por proveedor de mensajería]] · [[CU-184 Leer mis avisos]]

**Alta del token del dispositivo (push).** `PUT /notificaciones/canal-push` (`registrarCanalPush`, `PARTICIPANTE`)
registra o renueva el token FCM del dispositivo de la persona **de la sesión** (nunca del cuerpo) como su canal `PUSH`
en [[canal_vinculado]]: la misma fila que lee el emisor al despachar. El token va en el cuerpo, nunca en la URL, y no
se devuelve ni se registra en logs. Es idempotente (misma llamada, misma fila). Hoy hay **un** canal `PUSH` activo por
persona: un token nuevo da de baja el anterior; si el token ya estaba en la fila de otra persona que no cerró sesión,
pasa a la persona autenticada. `DELETE /notificaciones/canal-push` (`darDeBajaCanalPush`) da de baja los canales de la
persona al cerrar sesión. Multi-dispositivo (varios `PUSH` activos a la vez) exige fan-out en el emisor y es una decisión
de producto pendiente.
