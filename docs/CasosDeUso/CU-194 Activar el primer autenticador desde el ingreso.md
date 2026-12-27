---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-194
criticidad: alta
actores: [Operador del backoffice]
normas: [NIST SP 800-63B-4, OWASP Multifactor Authentication, ISO/IEC 27001 A.8.5]
---

# CU-194 — Activar el primer autenticador desde el ingreso

> **Objetivo.** Que un operador con clave y sin autenticador pueda activarlo solo, sin una sesión que la base no le deja abrir y sin que alcance con saber la clave.

## Actores y disparador

- **Actor principal:** operador del backoffice que nunca activó un autenticador.
- **Disparador:** ingresa con su clave (CU-04) y no tiene TOTP.

## Precondiciones

1. La cuenta tiene un rol del personal interno vigente y nunca confirmó un TOTP.
2. Tiene un correo comprobado, o es personal interno con el correo que registró quien lo dio de alta.

## Flujo principal

1. Ingresa con su clave. El servidor manda un código de seis dígitos a su correo y responde `ENROLAMIENTO_REQUERIDO`.
2. Ingresa de nuevo con la clave y ese código. El servidor emite un permiso en [[token_verificacion]] (`ENROLAMIENTO_FACTOR`): opaco, diez minutos, un solo uso, solo su hash en la base.
3. Con el permiso pide el QR y la clave para escribir a mano. El [[factor_mfa]] queda inactivo.
4. Escribe el código de su aplicación. En una transacción se activa el factor, se gasta el permiso y se entregan los códigos de respaldo ([[CU-195 Usar y regenerar códigos de respaldo]]).
5. Ingresa con clave y autenticador.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El correo no sale, o falta esperar para pedir otro | `CORREO_NO_ENVIADO`, con desde cuándo si falta esperar; no cuenta para el bloqueo |
| 2a | Código equivocado | `TOKEN_VENCIDO`; al quinto se bloquea la cuenta |
| 3a | Permiso vencido, usado o con un TOTP ya activo | `TOKEN_INVALIDO`, sin decir cuál |
| 1b | Recuperó su clave hace menos de 72 horas | `RECUPERACIONES_ENCADENADAS` (`AP-CU09-13`), sin correo ni permiso: quien solo controla la casilla no arma los dos factores |
| — | La cuenta ya tuvo un TOTP, o es de un socio | `FACTOR_NO_ENROLADO`; se deriva a la recuperación |

## Postcondiciones

- Hay un único TOTP activo y ninguna sesión abierta por este camino.
- El permiso no abrió ninguna otra ruta: no es un token de acceso.

## Contrato · `openapi/identidad.yaml`

`POST /sesiones` (`autenticar`) con `codigoCorreo`; `POST /cuenta/invitacion/factor` y `POST /cuenta/invitacion/completar` con el permiso.

Los códigos pertenecen al caso de uso que publica la operación (CU-04, CU-08 y CU-09).

| Error | Cuándo se devuelve |
| --- | --- |
| `ENROLAMIENTO_REQUERIDO` (`AP-CU04-14`) | Clave correcta, sin autenticador; el código ya salió |
| `CORREO_NO_ENVIADO` (`AP-CU04-15`) | El proveedor de correo no aceptó el mensaje, o falta esperar para pedir otro código: ahí `detalle.desde` y el mensaje dicen desde cuándo |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `CorreoDeAccesoRepositorio` | A qué correo se le confía el código |
| Molécula | `TokensDeCuentaRepositorio` | Emite y consume el permiso |
| Organismo | `AccesoDeOperador` · `InvitacionesDeCuenta` | Decide si corresponde y activa el factor |
| Organismo | `ConfirmarMiCorreo` | El operador que ya entró confirma el correo de su cuenta |
| Página | `SesionController` · `SesionesController` · `CuentaController` | Traducen, sin token ni cookie |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `identidad.usuario_interno_enrolamiento_iniciado` · `identidad.usuario_interno_factor_activado` | Aviso al dueño y al oficial de cumplimiento | Ruta pública: la credencial es la clave y el código |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Ingreso: código del correo, QR con clave a mano, primer código y códigos de respaldo. Quien ya entró sin haber confirmado nunca su correo lo confirma en `/ingreso/correo` antes de seguir; si el correo falla puede seguir y se le vuelve a pedir en el próximo ingreso.

## Restricciones aplicables

`R-SEG-10`

## Evidencia que deja

[[intento_autenticacion]] · [[token_verificacion]] · [[factor_mfa]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un operador con clave y sin autenticador
Cuando ingresa con su clave y el código de su correo
Entonces recibe un permiso corto para enrolar
Y no se abre ninguna sesión

Dado un permiso de enrolamiento
Cuando confirma el código de su aplicación
Entonces el autenticador queda activo y entra con él
Y el permiso no sirve una segunda vez

Dado un operador que ya tuvo un autenticador confirmado
Cuando intenta activar otro desde el ingreso
Entonces no recibe permiso, aunque el anterior esté apagado

Dado alguien que solo sabe la clave
Cuando prueba códigos del correo al azar
Entonces cada uno se rechaza y la cuenta se bloquea al quinto

Dado un operador sin autenticador
Cuando la clave es incorrecta o el correo no sale
Entonces no recibe permiso
Y la falla del correo no cuenta para el bloqueo

Dado un permiso de enrolamiento
Cuando vence o se presenta para renovar una sesión
Entonces se rechaza

Dado un operador sin autenticador que recuperó su clave hace menos de 72 horas
Cuando ingresa
Entonces no recibe código ni permiso y no cuenta para el bloqueo
Y pasado el plazo sí

Dado una cuenta de socio sin autenticador
Cuando ingresa
Entonces no recibe el permiso del personal interno

# Confirmar el correo de la cuenta (2026-12-25): sin eso no le llega ningún aviso de seguridad y nadie lo nota
Dado un operador con una cuenta vieja que nunca confirmó su correo
Cuando entra, pide el código y lo escribe
Entonces su correo queda confirmado y registrado para los avisos

Dado un operador que confirma su correo
Cuando escribe un código incorrecto varias veces
Entonces cada uno cuenta y el código se bloquea, sin confirmar nada

Dado un operador que pide el código de su correo
Cuando el correo no sale o la cuenta no tiene correo
Entonces se lo dice y puede volver a pedirlo

Dado dos operadores
Cuando uno presenta el código que le llegó al otro
Entonces se rechaza y ninguno queda confirmado

Dado un operador que gastó mal el código de su correo
Cuando pide otro antes del minuto
Entonces se le dice desde cuándo puede pedirlo

Dado un operador que ya pidió el código de su correo
Cuando repite el mismo pedido o pide otro enseguida
Entonces no sale un segundo correo
```

## Ver también

[[ADR-092 Primer autenticador, códigos de respaldo e invitaciones]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-09 Cambiar credenciales y solicitar la baja]]
