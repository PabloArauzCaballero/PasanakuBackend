---
tags:
  - arquitectura
  - adr
  - identidad
  - seguridad
titulo: "ADR-100 — Código del celular por WhatsApp con OpenWA-OTP"
estado: aceptada
fecha: 2027-01-01
---

# ADR-100 — Código del celular por WhatsApp

> Enmienda [[ADR-035 Canales por defecto|ADR-035]], [[ADR-058 Integración con proveedores externos|ADR-058]] y la
> solicitud de propuestas PX-7 **solo para el código que confirma el celular**. Los avisos siguen sin WhatsApp.

## Contexto

El alta confirmaba únicamente el correo y el teléfono nunca se comprobaba. El 2027-01-01 el dueño eligió confirmar el
celular por WhatsApp con la pasarela [OpenWA-OTP](https://github.com/UmangSattawan/OpenWA-OTP).

## Motivo

El dueño lo pidió así: quien se da de alta con su celular recibe el código por WhatsApp. Confirma que el número es de
quien se registra sin contratar un proveedor de SMS.

## Decisión

1. Un puerto en identidad (`CodigoPorWhatsApp`) con dos adaptadores: `OpenWaOtpAdaptador` y `WhatsAppApagadoAdaptador`
   (el de omisión).
2. **El código lo genera y lo comprueba la pasarela**: no admite uno nuestro. Identidad guarda en
   `token_verificacion` (`VERIFICACION_TELEFONO`, canal `WHATSAPP`) la huella del número, los intentos y el estado;
   nunca el código ni el número.
3. **Los topes son nuestros**: por número (`politica_token`), por red (en IPv6, el /64) y total, contados en la base
   antes de llamar. Envíos: 5 por hora y 20 por día por red, 28 por hora y 140 por día en total, por debajo de los de la
   pasarela (30 y 150; `scripts/test_topes_de_whatsapp.py` lo compara). Confirmaciones: 15 por red y 15 por número entre
   los códigos vivos en los últimos 15 minutos, y 50 en total (la pasarela admite 60 y para ella todo identidad es una
   sola dirección). De cada total se reserva una parte (8 por hora, 30 por día y 15 confirmaciones) para el código de
   ingreso de quien no tiene otro canal, que sale solo con la clave correcta: el alta no la puede gastar, y los topes
   por red y por número de ese ingreso se cuentan solo sobre códigos de ingreso. Agotado el total el canal responde
   «no disponible» y la app ofrece el correo. **Queda abierto**: con 4 redes se agota la parte del alta de la hora y con
   3 la de confirmaciones (quien no tiene correo no puede registrarse mientras dure), y la espera de 60 segundos por
   número de la pasarela sigue valiendo para el ingreso.
4. **Sin enumeración**: no se mira si el número tiene cuenta; el alta usa el señuelo que ya existía.
5. **Degradación**: si la pasarela falla se ofrece el correo. Nada se da por confirmado.
6. Apagado por omisión (`IDENTIDAD_WHATSAPP_HABILITADO`); encendido sin URL o clave, identidad no arranca.
7. Se despliega como servicio aparte, solo en red interna, desde el commit `1e86b6e94bcb0a54bfc06c017af1869918f36def`
   con el parche de `despliegue/openwa/`.
8. **No** es segundo factor de operadores (R-SEG-10), ni confirma operaciones de dinero, ni recupera claves (ADR-099).
   **Única excepción en el ingreso**: la persona sin autenticador ni correo, cuando claves malas ajenas obligan a pedir
   un código (CU-04 §2a), lo recibe en el celular que confirmó. Sin esto quedaba fuera de su cuenta. Pide la clave y
   además el código; la respuesta no dice si la clave era buena.
9. Las funciones para esquivar la detección de WhatsApp quedan apagadas o quitadas por el parche, y se vincula **un
   solo** número.

10. **Envío sin respuesta a tiempo** (la pasarela espacia los mensajes): el código queda confirmable y no invalida al
    anterior.
11. **La pasarela nunca llama**: identidad rechaza todo pedido que venga de ella (`FiltroDeLaPasarela`), así su red no
    sirve para falsear `X-Real-IP`.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Generar el código nosotros y usar la pasarela solo para enviarlo | No admite un código ajeno: `send-otp` lo genera |
| SMS (ADR-035) | El dueño eligió WhatsApp; no hay proveedor de SMS contratado |
| API oficial de Meta (modo `meta` de la misma pasarela) | Exige cuenta de empresa verificada y plantilla aprobada; queda como camino para producción |
| Publicar la imagen en un registro | Es publicar hacia afuera; el artefacto de Actions alcanza para `docker load` |
| Perfil de Compose en el archivo principal | No se verificó que Coolify respete perfiles; una aplicación aparte no puede romper el despliegue principal |

## Riesgos aceptados

| Riesgo | Detalle |
|---|---|
| Bloqueo del número | El modo `baileys` usa el protocolo no oficial de WhatsApp Web; su propio autor recomienda la API oficial para producción |
| Proyecto muy nuevo | Creado el 2026-12-22, un solo autor. Se fija el commit; no se actualiza sin revisar |
| Memoria y una sola instancia | Reiniciarla pierde los códigos vivos; no se puede replicar |
| Datos en su volumen | `auth_info` guarda la sesión de WhatsApp (secreta) y archivos cuyo nombre lleva números de quienes recibieron; `data/` enmascara el número en su registro |
| Envíos a números ajenos | Cualquiera puede pedir un código para cualquier `+591`: lo frenan los topes |

## Consecuencias

- Una cuenta abierta por celular **no tiene correo**: no puede recuperar la clave sola (ADR-099), ni recibir el código
  por correo para operar (necesita la aplicación de códigos), ni retomar un alta interrumpida. Falta decidir si se le
  pide agregar un correo desde su perfil.
- La vuelta atrás es apagar el interruptor: el alta queda como antes.

## Cómo se verifica

- `CU01VerificacionCelularTest`, `OpenWaOtpAdaptadorTest`, `UsuariosVerificacionCelularWebTest` (pasarela simulada y
  declarada).
- `apps/movil/test/identidad/alta_por_whatsapp_test.dart` (servidor simulado).
- `despliegue/openwa/contrato.py` contra la pasarela real en `DEV_MODE`, en `.github/workflows/pasarela-whatsapp.yml`.
- Sin verificar hasta que el dueño vincule su número: el envío real y la confirmación de un código real.
