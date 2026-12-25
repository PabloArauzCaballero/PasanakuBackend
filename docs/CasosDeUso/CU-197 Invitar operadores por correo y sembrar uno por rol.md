---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-197
criticidad: alta
actores: [Operador del backoffice]
normas: [NIST SP 800-63B-4, OWASP Multifactor Authentication, ISO/IEC 27001 A.8.5]
---

# CU-197 — Invitar operadores por correo y sembrar uno por rol

> **Objetivo.** Que cada operador entre con una invitación a su correo, que se sepa si salió, y que un entorno de prueba arranque con una persona por rol sin guardar contraseñas.

## Actores y disparador

- **Actor principal:** administrador de usuarios internos; en la siembra, el proceso de arranque.
- **Disparadores:** alta de un operador, «Mandar otra invitación», o el arranque con la lista cargada.

## Precondiciones

1. `URL_BACKOFFICE` es https y no apunta a la propia máquina: sin eso identidad no arranca.
2. El operador todavía no definió su clave.

## Flujo principal

1. El alta emite el enlace (72 horas, un uso) y el correo sale después de confirmar la transacción.
2. Si el proveedor acepta el mensaje, el [[token_verificacion]] pasa a `ENVIADO`.
3. El administrador ve el estado en la ficha y puede mandar otra: la anterior deja de servir.
4. La persona abre el enlace, define su clave y activa su autenticador. Su correo queda comprobado.
5. **Siembra:** al arrancar, identidad lee la lista del entorno, crea una persona por rol interno y la invita.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El proveedor no acepta | Queda «sin confirmar» y se puede reenviar |
| 3a | Antes de la espera o pasado el tope del día | `ESPERAR_PARA_REENVIAR` |
| 3b | La persona ya definió su clave | `INVITACION_YA_USADA` |
| 5a | La lista tiene un error | No se crea a nadie; el registro dice la línea, no el correo |
| 5b | Segunda corrida o dos réplicas | No crea ni manda; solo reintenta lo que nunca salió |
| 5c | Perfil productivo o correo `local` | La siembra se ignora con un aviso |

## Postcondiciones

- Hay un solo enlace vivo por persona.
- Nadie, ni la base, conoce una contraseña que la persona no eligió.

## Contrato · `openapi/identidad.yaml`

`GET` y `POST /usuarios-internos/{id}/invitacion` (`consultarInvitacionDeOperador`, `reenviarInvitacionDeOperador`).

Los códigos pertenecen al caso de uso que publica la operación (CU-04, CU-08 y CU-09).

| Error | Cuándo se devuelve |
| --- | --- |
| `INVITACION_YA_USADA` (`AP-CU08-17`) | La persona ya tiene clave |
| `ESPERAR_PARA_REENVIAR` (`AP-CU08-18`) | Espera entre envíos o tope diario |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ListaDeSiembra` | Leer la lista y armar los alias; puro |
| Molécula | `InvitacionesDeOperadorRepositorio` · `SiembraDeOperadoresRepositorio` | Estado, espera y altas |
| Organismo | `InvitacionDeOperador` · `SembrarOperadores` | Reenviar y sembrar |
| Página | `UsuariosInternosController` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `identidad.usuario_interno_invitacion_emitida` · `identidad.usuario_interno_invitacion_reenviada` | Correo de invitación; aviso al dueño | `USUARIOS_INTERNOS_LEER` · `USUARIOS_INTERNOS_GESTIONAR` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Ficha del usuario interno: estado y «Mandar otra invitación».

## Restricciones aplicables

`R-SEG-07`

## Evidencia que deja

[[usuario]] · [[usuario_interno]] · [[asignacion_rol]] · [[token_verificacion]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un operador invitado
Cuando un administrador mira su ficha
Entonces ve la invitación como enviada solo si el proveedor aceptó el correo

Dado una invitación ya enviada
Cuando se reenvía
Entonces el enlace anterior deja de servir y el nuevo funciona
Y no se puede repetir antes de la espera ni pasar el tope del día

Dado un operador que ya definió su clave o que está suspendido
Cuando se quiere reenviar su invitación
Entonces se rechaza y no sale ningún correo

Dado un superadministrador invitado
Cuando acepta su invitación
Entonces su correo queda comprobado y entra con clave, correo y autenticador
Y si después le cambian el correo deja de valer

Dado una casilla para todos los roles
Cuando corre la siembra
Entonces cada rol interno tiene una persona invitada con su alias
Y nadie tiene contraseña guardada

Dado una siembra que ya corrió
Cuando corre otra vez o dos réplicas a la vez
Entonces no se crea a nadie más ni sale otro correo

Dado un proveedor de correo caído durante la siembra
Cuando vuelve a correr
Entonces manda solo las invitaciones que nunca salieron

Dado una lista con un error
Cuando corre la siembra
Entonces no se crea a nadie
Y la cuenta que otorga los roles no puede ingresar
```

## Ver también

[[ADR-092 Primer autenticador, códigos de respaldo e invitaciones]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[CU-08 Asignar y revocar roles de operador]]
