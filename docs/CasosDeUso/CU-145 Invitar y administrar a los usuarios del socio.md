---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-145
criticidad: alta
actores: [Operaciones, Socio comercial, Sistema]
normas: [Regla 90.1.11 (enlace de propósito único con vencimiento), Regla 90.2.9 (token solo como hash), D14]
---

# CU-145 — Invitar y administrar a los usuarios del socio

> **Objetivo.** Que el backend le mande al socio sus credenciales por correo **cuando su versión
> inicial está lista**, con un enlace de un solo uso que vence, y que el socio tenga varios
> usuarios con roles: `ADMIN` (todo; retira con segundo factor), `VENTAS` (productos y ventas) y
> `ATENCION` (solo atención: reseñas, sugerencias y, en la Ola 3, chats) (D14).

## Actores y disparador

- **Actor principal:** el operador (para el primer `ADMIN`) o un `ADMIN` del socio.
- **Actor secundario:** identidad, que crea la cuenta y emite el token `INVITACION_SOCIO`.
- **Disparador:** «Enviar credenciales» en la ficha del socio, o «Invitar usuario» en el portal.

## Precondiciones

1. Para el primer `ADMIN`: el socio está `ACTIVO` y tiene al menos una publicación cargada (A2-3).
2. Existe la [[politica_token]] vigente de `INVITACION_SOCIO` (72 h, un uso, solo correo).

## Flujo principal

1. El operador o el `ADMIN` invita (`invitarUsuarioDelSocio`) con correo, nombre y rol.
2. Publicidad llama a identidad `invitarUsuarioDeSocio` con la **misma** clave de idempotencia:
   identidad crea (o reusa) el [[usuario]], le asigna el rol global `ANUNCIANTE` (permiso
   `PORTAL_SOCIO`), emite un [[token_verificacion]] `INVITACION_SOCIO` (solo el hash con pepper) y,
   después del commit, manda el correo con el enlace al portal (el token en el fragmento).
3. Con el `usuarioId`, publicidad crea el [[representante_socio_comercial]] `ACTIVO` con su `rol`.
4. La persona abre el enlace, enrola el TOTP (`iniciarFactorDeInvitacion`) y define su clave
   (`completarInvitacion`): el token queda usado.
5. El `ADMIN` lista usuarios (`listarUsuariosDelSocio`), cambia roles
   (`cambiarRolDeUsuarioDelSocio`) y revoca (`revocarUsuarioDelSocio`); al revocar el último vínculo
   del usuario, identidad le quita el acceso (`revocarAccesoDeSocio`).
6. En cada pedido del portal, `listarMisSocios` y el control a nivel de objeto leen el rol del
   vínculo; nucleo-financiero lo pregunta por `consultarRepresentacion`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El correo ya es usuario de ese socio | 409 `AP-CU145-01` |
| 1b | El socio no está activo o no tiene publicaciones (primer `ADMIN`) | 409 `AP-CU145-02` |
| 1c | Invita, cambia o revoca un `VENTAS` o `ATENCION` | 403 `AP-CU145-03` |
| 2a | identidad no responde | 503 `AP-CU145-05`; no queda vínculo a medias; reintentar con la misma clave retoma |
| 2b | `invitarUsuarioDeSocio` con token de persona | 403 `AP-CU145-06` |
| 2c | El correo es de personal interno | 422 `AP-CU145-07` (el rol `ANUNCIANTE` no se le da a un operador) |
| 2d | La clave ya identifica otra invitación | 422 `AP-CU145-08` |
| 4a | El enlace venció o ya se usó | Rechazo del flujo de invitación existente; el `ADMIN` reenvía |
| 5a | Se revoca o degrada al último `ADMIN` | 409 `AP-CU145-04` |

## Postcondiciones

- Cada usuario del portal tiene un vínculo con rol, un TOTP enrolado y ninguna credencial en texto
  plano en la base ni en los logs.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `listarMisSocios`, `listarUsuariosDelSocio`, `invitarUsuarioDelSocio`,
`cambiarRolDeUsuarioDelSocio`, `revocarUsuarioDelSocio`, `consultarRepresentacion`
(`SERVICIO_NUCLEO_FINANCIERO`). Identidad 1.3.0, prefijo `/usuarios-de-socio`:
`invitarUsuarioDeSocio`, `revocarAccesoDeSocio` (`SERVICIO_PUBLICIDAD`).

```ts
export const EntradaCU145 = z.object({
  correo: z.string().email().max(120),
  nombre: z.string().min(2).max(120),
  rol: z.enum(['ADMIN', 'VENTAS', 'ATENCION']),
}).strict()

export const ErroresCU145 = {
  USUARIO_YA_VINCULADO: 'AP-CU145-01',
  VERSION_INICIAL_NO_LISTA: 'AP-CU145-02',
  ROL_INSUFICIENTE: 'AP-CU145-03',
  ULTIMO_ADMIN: 'AP-CU145-04',
  IDENTIDAD_NO_DISPONIBLE: 'AP-CU145-05',
  SOLO_SERVICIO: 'AP-CU145-06',
  CORREO_DE_PERSONAL_INTERNO: 'AP-CU145-07',
  CLAVE_DE_OTRA_OPERACION: 'AP-CU145-08',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `USUARIO_YA_VINCULADO` | El correo ya es usuario de ese socio |
| `VERSION_INICIAL_NO_LISTA` | Socio no activo o sin publicaciones al invitar al primer ADMIN |
| `ROL_INSUFICIENTE` | Solo ADMIN (o el operador para el primero) administra usuarios |
| `ULTIMO_ADMIN` | El socio se quedaría sin ADMIN activo |
| `IDENTIDAD_NO_DISPONIBLE` | identidad no respondió |
| `SOLO_SERVICIO` | La operación de identidad se pidió con un token de persona |
| `CORREO_DE_PERSONAL_INTERNO` | El correo pertenece a un operador interno |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra invitación |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `RolDelSocio` | ADMIN, VENTAS, ATENCION y qué permite cada uno |
| Molécula | `RepresentantesRepositorio` | Vínculos con precondición «queda al menos un ADMIN» en la escritura |
| Molécula | `IdentidadPorHttp` | Invitación y revocación con timeout, idempotentes |
| Organismo | `CU145UsuariosDelSocio` | Invitar, cambiar rol, revocar |
| Organismo (identidad) | `InvitacionesDeSocio` | Cuenta, rol global y token con `EmisorDeInvitaciones` |
| Página | Portal «Usuarios» y backoffice «Enviar credenciales» | Lista, invitar, rol, revocar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.usuario_del_socio_invitado` / `_revocado` (outbox) | Correo de invitación (identidad, después del commit) | `PUBLICIDAD_ANUNCIANTES` o `PORTAL_SOCIO` + `ADMIN` · `SERVICIO_PUBLICIDAD` |

## Interfaz

- **Portal:** tabla de usuarios con rol (texto, no solo color), invitar con formulario accesible,
  cambiar rol y revocar con confirmación; el último `ADMIN` no se puede degradar (y el servidor
  igual lo rechaza).
- **Pantalla de invitación del portal:** mismo flujo que la del backoffice (enlace → TOTP → clave).

## Restricciones aplicables

`R-PUB-08` (un vínculo por socio y usuario) · `R-PUB-22` (cada cambio de rol o de acceso sube la versión que se difunde) · `R-SEG-08` (una asignación vigente por usuario, rol y ámbito) · `R-SEG-01` (el secreto solo como hash con pimienta).

## Evidencia que deja

[[representante_socio_comercial]] · [[usuario]] · [[token_verificacion]] · [[politica_token]] ·
[[asignacion_rol]].

## Criterios de aceptación

```gherkin
Dado un socio ACTIVO con una publicación cargada
Cuando el operador invita al primer ADMIN dos veces con la misma clave
Entonces hay un solo usuario, un solo vínculo ADMIN y un solo correo

Dado un socio sin publicaciones
Cuando el operador intenta invitar al primer ADMIN
Entonces recibe 409 AP-CU145-02 y no se crea ningún usuario

Dado un usuario VENTAS del socio
Cuando intenta invitar a otro usuario
Entonces recibe 403 AP-CU145-03

Dado un socio con un solo ADMIN
Cuando ese ADMIN intenta revocarse a sí mismo
Entonces recibe 409 AP-CU145-04 y sigue siendo ADMIN

Dado un vínculo que cambió de rol y después se revocó
Cuando corre la difusión, aunque corra dos veces
Entonces sale un solo aviso con el estado vigente y su versión
```

## Ver también

[[CU-143 Dar de alta un socio comercial con su expediente KYB]] ·
[[CU-146 Editar el perfil del socio]] · [[CU-149 Retirar el saldo del socio]]
