---
tags:
  - arquitectura
  - adr
  - identidad
  - seguridad
titulo: "ADR-099 — Recuperación de clave de la persona: código al correo confirmado, vía asistida y espera para sacar plata"
estado: propuesta
fecha: 2026-12-25
---

# ADR-099 — Recuperación de clave de la persona

> Completa CU-09 (pasos 4 y 5), que estaba especificado y sin construir. No cambia ADR-038: la recuperación del personal
> interno sigue siendo a cuatro ojos.

## Contexto

Quien olvida su clave no tiene sesión, y la app no le daba más salida que escribir a soporte. Recuperar una cuenta con
dinero es también la puerta que busca quien quiere tomarla: el camino tiene que ser simple para la dueña y de poco valor
para los demás.

El único canal que hoy se confirma con un código es el **correo** del alta. SMS no está disponible. WhatsApp se
agregó después para confirmar el celular (ADR-100), apagado por omisión, y **no** sirve para recuperar la clave.

## Decisión

1. **Autoservicio con un código al correo ya confirmado, y solo desde un teléfono conocido** (uno donde esa persona ya
   había ingresado). Un solo canal nunca alcanza: desde un teléfono nuevo no sale ningún código y corresponde la vía
   asistida. Ocho dígitos, quince minutos, tres intentos, un solo uso. Los
   números salen de la política sembrada `RECUPERACION_CONTRASENA`; en la base solo queda el hash con pepper.
2. **El pedido no informa nada.** Misma respuesta y mismo tiempo exista o no la cuenta. El correo sale fuera de la
   respuesta. El identificador del pedido lo genera la app.
3. **Vale un solo código a la vez**: el nuevo invalida el anterior. Los errores se suman por persona y por día, entre
   códigos. Como desde un teléfono desconocido no sale nada, los pedidos ajenos no gastan el cupo de la dueña ni anulan su
   código. Pedir un código no frena ni cambia nada en la cuenta.
4. **Confirmar es todo o nada**: clave nueva, todas las sesiones cerradas, freno por intentos levantado, código consumido y
   avisos, en una transacción. No abre sesión. No toca el segundo factor: son dos secretos distintos.
5. **Espera de 24 horas para sacar plata.** Identidad no firma el segundo factor de **ningún** acto de la persona (retiro,
   transferencia, pago por QR, compra, cambio de cuenta de cobro), ni deja enrolar o rotar el autenticador, hasta cumplir
   el plazo. La regla nombra lo que no se frena, así un propósito nuevo nace frenado; se controla al abrir y al firmar. Como `nucleo-financiero` exige esa firma en todo
   retiro, no hace falta otra llamada entre servicios ni hay ventana de eventos. El plazo es el parámetro que ya existía
   para el factor reinscrito (`aportaya.acceso.recuperacion.enfriamiento-factor`). Pagar una cuota sigue disponible.
6. **Aviso por todos los canales que la persona ya tenía**, y no por el primero que ande: bandeja, teléfono y correo.
7. **Vía asistida para quien perdió también el correo** (segunda entrega): se pide sin sesión, con un correo nuevo
   confirmado y pruebas de identidad; una persona del equipo verifica y **otra** aprueba (lo exige la base); hay una espera
   en la que se avisa a los canales viejos y la dueña puede frenarla; recién entonces sale el código al correo nuevo.
   El segundo factor solo se retira si la persona declaró haberlo perdido y las dos firmas lo vieron. Los topes se cuentan
   en la base, antes de guardar una foto. Las fotos se conservan 90 días: es una propuesta, la confirma Cumplimiento.

## Motivo

- NIST SP 800-63B-4 §4.2.1.2 admite códigos emitidos de seis dígitos o más, hasta 24 horas por correo y con límite de
  intentos; §4.2.1.4 pide repetir la verificación de identidad cuando no quedan canales; §4.6 obliga a avisar.
- OWASP, *Forgot Password*: respuesta y tiempo uniformes, tope por cuenta, no ingresar sola, cerrar las demás sesiones y no
  bloquear la cuenta por un pedido.
- Quien toma el correo puede cambiar la clave. Lo que evita que se lleve la plata es la espera, el segundo factor intacto y
  los avisos por los otros canales.

## Alternativas descartadas

- **Enlace en el correo** en vez de código: exige enlaces universales confiables en la app y abre el navegador; el código
  funciona igual en cualquier teléfono.
- **Preguntas de seguridad**: OWASP las desaconseja como único mecanismo.
- **Avisar a `nucleo-financiero` por evento y frenar allá**: deja una ventana entre el cambio y el consumo del evento.
- **Exigir el segundo factor para recuperar**: deja afuera justo a quien perdió el teléfono.

## Consecuencias

- Una persona sin correo confirmado, con teléfono nuevo o que reinstaló la app depende de la vía asistida.
- Queda lugar para una vía intermedia desde un teléfono nuevo (aviso, espera con derecho a cancelar y otra espera sin
  sacar plata). Usaría el mismo expediente y el mismo freno que la asistida. No se construye sin decisión del usuario.
- Si el proceso se reinicia con correos en cola, esos códigos no llegan; vencen solos y se pide otro.
- El plazo se calcula al consultar, no se guarda: bajarlo acorta también las esperas en curso.
- El freno alcanza a lo que exige esa firma. Lo que saca plata sin pedirla (invertir, activar el pago automático) la tiene
  que exigir su servicio.
- **Teléfono robado con la sesión abierta.** Quien lo tiene puede frenar el pedido de la dueña, y el sistema no sabe quién
  de las dos es. Se cancela una sola vez; el segundo freno pasa el caso a dos personas con comprobación en vivo y el
  teléfono viejo deja de alcanzarlo. El caso no se resuelve solo: a los siete días se avisa cada día a quien supervisa.
- **Quien no tiene sesión no puede retener plata.** La revisión encontró que pedidos repetidos por un extraño mantenían
  frenada a la dueña. Ahora la salida se retiene solo con la identidad comprobada por el equipo, con un tope por cuenta de
  siete días en noventa que un pedido nuevo no renueva. El costo: entre el segundo freno y esa comprobación, quien tiene el
  teléfono y su autenticador todavía puede sacar plata; para eso está la suspensión por seguridad (CU-134).
- **Vía cerrada.** Tras un rechazo en vivo, los pedidos nuevos por esa cuenta siguen el recorrido de una que no existe. Una
  dueña de verdad que quedó ahí tiene que hacerse ver por el equipo para que la reabran.
- **El tope por origen** cuenta por dirección de red, que en una red móvil comparten muchas personas. Es de 200 al día y
  configurable; llegado al tope, la respuesta es la misma y el correo no sale.
- **Dar de baja una foto** es marcarla en el almacén. Borrar los bytes le toca al barrido de retención, que hoy no existe:
  entra con la baja de cuenta. Si el proceso se corta entre guardar una foto y anotarla, esa foto queda sin marcar.
- La web no guarda una huella entre pestañas: quien solo ingresó por web no tiene teléfono conocido y va a la vía asistida.
- A confirmar: con Cumplimiento, las 24 horas; con el usuario, que pagar una cuota quede fuera de la espera.

## Cómo se verifica

`./gradlew :servicios:identidad:integrationTest --tests '*CU09ClaveOlvidada*' --tests '*CU09EsperaTras*'`, contra PostgreSQL
real y con el rol `svc_identidad`.
