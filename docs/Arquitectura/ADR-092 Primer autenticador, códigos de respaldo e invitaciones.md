---
tags:
  - arquitectura
  - adr
  - seguridad
titulo: "ADR-092 — Primer autenticador, códigos de respaldo e invitaciones del backoffice"
estado: propuesta
fecha: 2026-12-25
---

# ADR-092 — Primer autenticador, códigos de respaldo e invitaciones

> Completa [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]. No lo afloja: ningún operador abre
> sesión sin TOTP (`R-SEG-10`).

## Contexto

Ver el QR exigía una sesión y la sesión exigía un autenticador. La invitación rompía ese círculo solo para quien la recibía
y la usaba. Además, perder el teléfono dependía siempre de otra persona, no se sabía si una invitación había salido, y un
superadministrador invitado no podía entrar porque su correo nunca quedaba comprobado.

## Decisión

1. **El primer enrolamiento usa un permiso, no una sesión.** Con la clave y un código al correo registrado se entrega un
   token opaco (`ENROLAMIENTO_FACTOR`): diez minutos, un uso, solo su hash en la base. No es un JWT, así que ningún
   servicio lo acepta como token de acceso. No se crea fila en `sesion`.
2. **Solo si la cuenta nunca tuvo un TOTP.** Reemplazar uno exige un código vigente o a otra persona. Si
   recuperó la clave hace menos de 72 horas, espera: el mismo correo no puede entregar los dos factores.
3. **Diez códigos de respaldo de 120 bits**, en `factor_mfa` tipo `RESPALDO`, con HMAC y llave fuera de la base. Sirven solo
   para ingresar. No sirven para el step-up, para pedir códigos nuevos ni para cambiar el autenticador.
4. **Aprobar un cambio de autenticador cierra las sesiones en ese momento.** Si el dueño entra con su autenticador, el
   pedido se cancela. Clave y autenticador no se recuperan con menos de 72 horas de diferencia.
5. **Usar un enlace prueba el correo** al que se mandó, mientras la cuenta conserve ese correo.
6. **La URL del backoffice se valida por entorno, no por perfil.** TEST corre con el perfil `local` y es un entorno
   desplegado: solo `aportaya.entorno.descartable` admite localhost o http.
7. **La siembra corre dentro de identidad**, con las mismas piezas que el alta, y se activa con una variable. Se ignora con
   perfil productivo: ahí cada alta la hace una persona con su segundo factor.

8. **Identidad le pasa a notificaciones el correo confirmado, cifrado.** Sin eso, todo aviso por correo se suprimía por «no
   verificado». Va por outbox (`identidad.correo_de_contacto_actualizado`), con AES-256-GCM. El id de la persona y la
   versión de la llave van como dato asociado: un texto copiado al mensaje de otra persona no se descifra. Los dos servicios
   comparten las llaves (`CONTACTO_LLAVES`, por versión) y el mensaje dice con cuál se cifró. Un trabajo publica cada diez segundos a quien
   falte, así que alcanza también a quienes confirmaron antes. La regla que suprime correos sin verificar no cambia.

## Motivo

- NIST SP 800-63B-4 pide que los códigos para vincular un autenticador duren diez minutos y se usen una vez; que los
  secretos de un solo uso se guarden con hash, con hash de contraseña si tienen menos de 112 bits; que haya límite de
  intentos, y que toda recuperación se avise.
- OWASP (Multifactor Authentication) pide reautenticar con un factor existente para cambiarlo, avisar por otro canal y
  sumar demoras en cuentas de alto valor.
- RFC 6238 §5.2 prohíbe aceptar dos veces el mismo código.

## Alternativas descartadas

| Alternativa | Por qué no |
| --- | --- |
| Una sesión normal con alcance restringido | La base la rechaza (`R-SEG-10`), y un JWT lo valida cada servicio: un olvido en uno lo abre |
| Enrolar con la clave sola | Quien robó la clave pondría su teléfono en la cuenta |
| Cambiar el autenticador con un código de respaldo | Quien tuviera la clave y la hoja pondría su teléfono y firmaría en el acto, sin espera ni otra persona (hallazgo de R4) |
| Códigos de respaldo de 8 dígitos | Obligan a Argon2 por código y se confunden con un TOTP |
| Tabla nueva para los códigos | `factor_mfa.tipo` ya preveía `RESPALDO` |
| Correo en claro en el evento | Quedaría en el outbox y en Kafka (regla 90.2) |
| Que notificaciones le pregunte el correo a identidad | Es lo que evitaría cifrar, y se descartó por tres motivos. Las consultas de notificaciones están apagadas y exigen una cuenta de servicio con segundo factor, que hoy no existe. Cada aviso dependería de que identidad responda, justo cuando puede estar avisando un ataque. Y habría que abrir una operación que devuelve el correo de cualquier persona |
| Sembrar con un guion SQL | Duplicaría el alta y obligaría a manejar contraseñas o llaves fuera del servicio |

## Consecuencias

- Rotar `INVITACIONES_CLAVE` anula los códigos de respaldo y los enlaces vivos: cada operador pide códigos nuevos con su
  autenticador.
- Rotar la llave: sumar la versión nueva a `CONTACTO_LLAVES`, redesplegar, y recién después cambiar `CONTACTO_LLAVE_VIGENTE`.
  La anterior se quita cuando venció la retención del tema de Kafka. Si falta una versión, el mensaje va a la cola de fallos.
- Al cargar la llave por primera vez salen solo los avisos nuevos. Los que se suprimieron antes quedaron consumidos.
- Hoy ninguna pantalla cambia el correo de una cuenta. La que se haga tiene que llamar a `CorreoDeContacto.sincronizar` en la
  misma transacción y avisar el cambio a la casilla vieja **antes** de desvincularla.
- Un aviso emitido segundos antes de que se registre el correo se suprime, por ejemplo el de la propia invitación aceptada.
- Quien pierde teléfono, códigos y clave a la vez espera 72 horas entre una recuperación y la otra.
- Con `IDENTIDAD_FACTOR_CORREO_OPERADOR=true` (D39, solo TEST) el operador sin TOTP sigue entrando con el correo. Para usar
  Google Authenticator desde el primer ingreso tiene que estar en `false`.
- **A confirmar con el dueño:** los plazos (10 minutos, 72 horas), que la siembra no corra en producción y el alcance de los
  códigos de respaldo.

## Cómo se verifica

`CU194SesionDeEnrolamientoTest`, `CU195CodigosDeRespaldoTest`, `CU196RecuperacionTest`, `CU197InvitacionTest` y
`CU197SiembraTest` corren contra PostgreSQL con el rol `svc_identidad`. `ArranquePermisoDeEnrolamientoTest` recorre todas las
rutas protegidas del servicio con un permiso vivo y exige 401 en cada una.

## Ver también

[[CU-194 Activar el primer autenticador desde el ingreso]] · [[CU-195 Usar y regenerar códigos de respaldo]] ·
[[CU-196 Recuperar el autenticador sin abrir un atajo]] · [[CU-197 Invitar operadores por correo y sembrar uno por rol]]

## Pendiente: los correos cifrados no se purgan del outbox (2027-01-02)

Dos eventos llevan un correo cifrado con la llave de contacto: `identidad.correo_de_contacto_actualizado`
(`correoCifrado`) e `identidad.aviso_de_correo_cambiado` (`correoAnteriorCifrado`). Son los únicos esquemas de
`contratos/esquemas-eventos/` con un campo cifrado.

- **Outbox de identidad** (`identidad.evento_dominio`): no se encontró ningún borrado ni archivado; la fila queda. Vale
  para todos los eventos, no solo para estos dos.
- **Kafka**: el repositorio no fija retención para estos tópicos ni para sus colas muertas (solo para el de revocación),
  así que rige la del broker. Si es la de fábrica son 7 días; no se comprobó en un broker en marcha.

Sin resolver: falta decidir el plazo de purga del outbox y fijar la retención de esos dos tópicos.

