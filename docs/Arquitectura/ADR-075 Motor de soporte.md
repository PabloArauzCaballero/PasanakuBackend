---
tags:
  - arquitectura
  - adr
  - soporte
  - tiempo-real
titulo: "ADR-075 — Motor de soporte: el ticket vive en conversaciones, con tablas propias, y el socket solo avisa"
estado: propuesta
fecha: 2026-12-25
---

# ADR-075 — Motor de soporte

> Pedido del usuario (2026-12-25): la persona inicia un ticket desde la app y habla con un operador en el backoffice.
> **Pendientes de Pablo:** horario de atención, tiempos del SLA, retención y quién puede reasignar.

## Contexto

Había dos piezas a medias. `auditoria.ticket_soporte` existe en el modelo y ningún servicio la usa.
[[ADR-070 Servicio conversaciones]] tiene mensajes, adjuntos, boleto, WebSocket y difusión entre réplicas, pero toda
conversación exige un socio comercial y es única por `(cliente, socio)`.

Un ticket guarda lo que una persona cuenta sobre su plata. Lo ve un operador interno, que además escribe notas que la
persona no debe ver nunca.

## Decisión

1. **El ticket vive en `conversaciones`**, dueño de la mensajería con personas. No es un servicio nuevo (regla 98.7):
   comparte equipo, transporte, almacén de archivos y perfil de riesgo con el chat.
2. **Con tablas propias** (`ticket_atencion`, `mensaje_ticket`, `nota_ticket`, `evento_ticket`, `adjunto_ticket`,
   `operador_soporte`). No se toca `conversacion` ni el contrato cliente ↔ socio.
3. **El socket solo avisa.** Reutiliza `/conversaciones/tiempo-real`, el boleto y los latidos de
   [[ADR-071 Protocolo de tiempo real de conversaciones]]. El boleto lleva un **ámbito** (`CHAT`, `SOPORTE_PERSONA`,
   `SOPORTE_OPERADOR`) y la conexión recibe solo lo de su ámbito. El marco `novedad_soporte` lleva `ticketId` y
   `secuencia`, sin texto. Quien lo recibe pide lo nuevo por REST, donde se valida el permiso del token cada vez.
4. **Las notas internas no tienen camino hacia la persona:** tabla aparte, rutas que exigen `TICKET_ATENDER`, y un
   evento que la persona no recibe. Tampoco ve la versión interna del ticket, que delataría actividad oculta.
5. **Permiso propio `TICKET_ATENDER`** para `SOPORTE` y `SUPPORT_AGENT`. Leer exige el permiso y deja rastro en
   `registro_acceso_datos` (ficha, hilo, notas, historial y adjuntos). La bandeja no lo deja: es la lista de trabajo,
   se relee sola con cada aviso y muestra el asunto y un identificador, sin nombre ni mensajes. Escribir exige
   además tener el ticket asignado. Nadie ve ni atiende su propio ticket.
6. **El SLA es un dato guardado** (regla de plazos): se calcula al abrir, en horas de atención, con los feriados del
   catálogo. Se pausa mientras se espera a la persona, y solo
   después de haberle escrito. Cambiar la prioridad corre los vencimientos por la diferencia. Horario y tiempos son configuración con **valores de prueba**.
7. **Un ticket no es un reclamo.** El reclamo formal sigue en `cumplimiento` (CU-52), con su número, su plazo legal y
   su segunda instancia. Un ticket no lo reemplaza ni lo convierte solo.
8. **El reclamo de entrega de un negocio cuelga de un ticket del cliente** ([[CU-162 Resolver el reclamo de entrega de un negocio]]).
   Reusa el hilo, el plazo guardado, la alarma y los avisos. `conversaciones` lleva el caso y la decisión de una persona;
   `publicidad` habla con el núcleo, que congela la retención y ejecuta. Acá no se mueve dinero.
9. `auditoria.ticket_soporte` queda superada. La retira su dueño con el mecanismo `CONTRAER_*`; acá no se toca.

## Motivo

- Un único camino de lectura es lo que hace verificable que una nota no se filtra: hay una consulta que revisar, no dos.
- Si a un operador le quitan el rol con el socket abierto, a lo sumo recibe identificadores; el contenido ya no.
  Es lo que pide OWASP: una conexión abierta no equivale a acceso ilimitado.
- Reanudar es gratis: al reconectar, el cliente pide desde su última secuencia.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Usar `auditoria.ticket_soporte` | Auditoría registra lo que hicieron otros; no conversa. No tiene mensajes, archivos ni socket |
| Hacer opcional `conversacion.socio_comercial_id` | La unicidad `(cliente, NULL)` dejaría un ticket por persona, y un error de filtro mezclaría soporte con comercios |
| Mandar el mensaje por el socket | Dos caminos de autorización y de ocultamiento para el mismo dato, por unos milisegundos |
| Un servicio `soporte` nuevo | No cumple ninguna de las cuatro razones de la regla 98.7 |
| Proveedor externo de tickets | Saca del sistema datos financieros de personas (regla 90.2.4) |

## Consecuencias

- Dos avisos salen por el outbox y los da `notificaciones`: `ticket_respondido` (push a la persona, sin texto) y
  `ticket_vencido` (campana del backoffice, a quien lo tiene; el que nadie tomó, a quienes traen `TICKET_ATENDER` en su sesión, no
  a un rol: ADR-095). Un vencido se avisa una vez por vencimiento, a lo sumo cinco minutos tarde. El aviso al equipo es uno solo:
  quien lo lee primero lo da por leído para todos, y el ticket sigue vencido en la bandeja.
- La operación adjunta se confirma con su servicio dueño al abrir. Si no contesta en un segundo, o es más vieja que los
  últimos 100 movimientos o 50 compras, queda «sin verificar» y el ticket se abre igual.
- El permiso de otro operador no se puede consultar sin llamar a identidad: solo se reasigna a quien usó la bandeja
  hace poco (`operador_soporte`), que la abrió con el permiso en su token.
- Nada se purga hasta que se defina la retención.

## Cómo se verifica

- [ ] Persona ajena 404, operador sin permiso 403, sin sesión 401, en cada operación.
- [ ] Una nota no aparece en ninguna respuesta ni aviso a la persona.
- [ ] Dos operadores toman el mismo ticket a la vez: uno gana, el otro recibe 409.
- [ ] El mismo `idCliente` dos veces deja un solo ticket y un solo mensaje.
- [ ] Una conexión de ámbito `CHAT` no recibe avisos de soporte.
