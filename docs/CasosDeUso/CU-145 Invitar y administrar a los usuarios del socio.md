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

> **Objetivo.** Que el socio reciba su acceso por correo cuando ya está aprobado y con paquete, con un
> enlace de un solo uso que vence y segundo factor, y que administre a sus propios usuarios con permisos
> por acción y por sucursal: una plantilla (`ADMIN`, `VENTAS`, `ATENCION`) o permisos a medida (D14, E7).

## Actores y disparador

- **Actor principal:** el operador (para el primer `ADMIN`) o un `ADMIN` del socio.
- **Actor secundario:** identidad, que crea la cuenta y emite el token `INVITACION_SOCIO`.
- **Disparador:** «Enviar credenciales» en la ficha del socio, o «Invitar usuario» en el portal.

## Precondiciones

1. Para el primer `ADMIN`: el socio está `ACTIVO` y tiene un paquete vigente, o ya operaba con una
   publicación cargada (A2-3; E7: exigir un producto dejaba el alta sin salida).
2. Existe la [[politica_token]] vigente de `INVITACION_SOCIO` (72 h, un uso, solo correo).

## Flujo principal

1. El operador o el `ADMIN` invita (`invitarUsuarioDelSocio`) con correo, nombre, plantilla o
   permisos y sucursales. Nadie da un permiso ni una sucursal que no tiene.
2. Publicidad llama a identidad `invitarUsuarioDeSocio` con la **misma** clave de idempotencia:
   identidad reusa el [[usuario]] de ese correo o, con teléfono y fecha de nacimiento, abre uno en
   `PRE_REGISTRO` (una persona, una cuenta, aunque trabaje en varios negocios), le asigna el rol global `ANUNCIANTE` (permiso
   `PORTAL_SOCIO`), emite un [[token_verificacion]] `INVITACION_SOCIO` (solo el hash con pepper) y,
   después del commit, manda el correo con el enlace al portal (el token en el fragmento).
3. Con el `usuarioId`, publicidad crea el [[representante_socio_comercial]] `ACTIVO` con su `rol`.
4. La persona abre el enlace, enrola el TOTP (`iniciarFactorDeInvitacion`) y define su clave
   (`completarInvitacion`): el token queda usado.
   Quien ya entraba con su segundo factor recibe un aviso, no otra credencial.
5. Quien administra ve en qué está cada acceso (`listarUsuariosDelSocio`), reenvía la invitación
   (`reenviarInvitacionDelSocio`; el enlace anterior deja de servir), cambia el acceso con la versión
   que leyó (`cambiarRolDeUsuarioDelSocio`) y revoca (`revocarUsuarioDelSocio`); al revocar el último vínculo
   del usuario, identidad le quita el acceso (`revocarAccesoDeSocio`).
6. En cada pedido del portal se leen los permisos del vínculo en la base, no del token: una
   revocación vale en el pedido siguiente, con la sesión abierta; nucleo-financiero lo pregunta por `consultarRepresentacion`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El correo ya es usuario de ese socio | 409 `AP-CU145-01` |
| 1b | El socio no está activo, o no tiene paquete ni publicaciones (primer `ADMIN`) | 409 `AP-CU145-02` |
| 1c | Invita, cambia o revoca alguien sin `USUARIOS_ADMINISTRAR` | 403 `AP-CU145-03` |
| 1d | Da un permiso o una sucursal que no tiene, o toca a quien puede más | 403 `AP-CU145-11` |
| 1e | El paquete no admite más usuarios | 409 `AP-CU145-13`; no sale ningún correo |
| 1f | La sucursal no es de este negocio | 422 `AP-CU145-14` |
| 2a | identidad no responde | 503 `AP-CU145-05`; no queda vínculo a medias; reintentar con la misma clave retoma |
| 2b | `invitarUsuarioDeSocio` con token de persona | 403 `AP-CU145-06` |
| 2c | El correo es de personal interno | 422 `AP-CU145-07` (el rol `ANUNCIANTE` no se le da a un operador) |
| 2d | La clave ya identifica otra invitación | 422 `AP-CU145-08` |
| 2e | El correo no tiene cuenta y falta teléfono o nacimiento, o es menor de edad | 422 `AP-CU145-09` con el campo |
| 2f | Ese teléfono es de otra cuenta | 422 `AP-CU145-10` |
| 2g | Ya se le mandaron hoy las invitaciones que permite la política | 422 `AP-CU145-15` |
| 4a | El enlace venció o ya se usó | Rechazo del flujo de invitación existente; el `ADMIN` reenvía |
| 5a | Se revoca o degrada al último `ADMIN` que puede entrar (una invitación sin abrir no cuenta) | 409 `AP-CU145-04` |
| 5b | Otra persona cambió a ese usuario mientras se editaba | 409 `AP-CU145-12` |

## Postcondiciones

- Cada usuario del portal tiene un vínculo con rol, un TOTP enrolado y ninguna credencial en texto
  plano en la base ni en los logs.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `listarMisSocios`, `listarUsuariosDelSocio`, `invitarUsuarioDelSocio`,
`cambiarRolDeUsuarioDelSocio`, `revocarUsuarioDelSocio`, `consultarRepresentacion`
(`SERVICIO_NUCLEO_FINANCIERO`). Publicidad 4.2.0 suma `consultarVinculoConElNegocio`, para el mismo servicio: si alguien
es o fue parte del negocio en los últimos meses. Publicidad 5.7.0 la amplía sin cambiar la respuesta (condición 190): haber sido representante legal o
dueño declarado cuenta siempre. Al dueño se lo reconoce por el documento, que compara kyc (`compararDocumento`, 2.1.0), o por el
nombre. Si kyc o identidad no responden es 503 `AP-CU143-08`, nunca un «no». Identidad 1.3.0, prefijo `/usuarios-de-socio`:
`invitarUsuarioDeSocio`, `revocarAccesoDeSocio` (`SERVICIO_PUBLICIDAD`). E7: publicidad 3.0.0 suma
`reenviarInvitacionDelSocio` y exige `version` al cambiar el acceso; identidad 2.7.0 suma
`buscarPersonaParaSocio`, `consultarAccesosDeSocio` y `reenviarInvitacionDeSocio`.

```ts
export const EntradaCU145 = z.object({
  correo: z.string().email().max(120),
  nombre: z.string().min(2).max(120),
  rol: z.enum(['ADMIN', 'VENTAS', 'ATENCION', 'A_MEDIDA']),
  permisos: z.array(z.string()).optional(), // solo con A_MEDIDA
  todasLasSucursales: z.boolean().default(true),
  sucursales: z.array(z.string().uuid()).optional(),
  telefono: z.string().regex(/^\+[1-9]\d{7,14}$/).nullable().optional(),
  fechaNacimiento: z.string().date().nullable().optional(),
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
  FALTAN_DATOS_DE_LA_PERSONA: 'AP-CU145-09',
  TELEFONO_DE_OTRA_CUENTA: 'AP-CU145-10',
  PERMISO_NO_OTORGABLE: 'AP-CU145-11',
  VERSION_DESACTUALIZADA: 'AP-CU145-12',
  TOPE_DE_USUARIOS: 'AP-CU145-13',
  SUCURSAL_DESCONOCIDA: 'AP-CU145-14',
  DEMASIADOS_ENVIOS: 'AP-CU145-15',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `USUARIO_YA_VINCULADO` | El correo ya es usuario de ese socio |
| `VERSION_INICIAL_NO_LISTA` | Socio no activo, o sin paquete ni publicaciones, al invitar al primer ADMIN |
| `ROL_INSUFICIENTE` | Hace falta `USUARIOS_ADMINISTRAR` (o ser el operador para el primero) |
| `ULTIMO_ADMIN` | El socio se quedaría sin ADMIN activo |
| `IDENTIDAD_NO_DISPONIBLE` | identidad no respondió |
| `SOLO_SERVICIO` | La operación de identidad se pidió con un token de persona |
| `CORREO_DE_PERSONAL_INTERNO` | El correo pertenece a un operador interno |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra invitación |
| `FALTAN_DATOS_DE_LA_PERSONA` | El correo no tiene cuenta y falta su teléfono o su nacimiento, o es menor de edad |
| `TELEFONO_DE_OTRA_CUENTA` | Ese teléfono ya es de otra cuenta |
| `PERMISO_NO_OTORGABLE` | Se da un permiso o sucursal que no se tiene, o se toca a quien puede más |
| `VERSION_DESACTUALIZADA` | Otra persona cambió a ese usuario mientras se editaba |
| `TOPE_DE_USUARIOS` | El paquete no admite más usuarios |
| `SUCURSAL_DESCONOCIDA` | La sucursal no es de este negocio |
| `DEMASIADOS_ENVIOS` | Ya se mandaron hoy las invitaciones que permite la política |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `PermisoDelSocio`, `RolDelSocio` | Las acciones y qué trae cada plantilla |
| Átomo | `AccesoDelSocio` | Qué puede una persona en un negocio y en qué sucursales; `exigir`, `exigirEnSucursal` |
| Molécula | `UsuariosDelSocioRepositorio` | Vínculos, permisos y sucursales con la versión en la escritura |
| Molécula | `AccesosDeIdentidadPorHttp` | Invitar, reenviar, revocar y consultar, con timeout; falla cerrado |
| Organismo | `CU145UsuariosDelSocio`, `CambiarAccesoDelUsuario` | Invitar, reenviar, listar · editar y revocar |
| Organismo (identidad) | `InvitacionesDeSocio` | Cuenta, rol global y token con `EmisorDeInvitaciones` |
| Organismo (identidad) | `PersonasDeSocio` | Buscar por correo, estado del acceso y abrir la cuenta |
| Página | Portal «Usuarios» y backoffice «Accesos» | Lista, invitar, permisos, reenviar, revocar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.miembro_de_socio_actualizado` (outbox, a los segundos de cada cambio de rol, permiso, estado o paquete) | conversaciones arma quién atiende los chats de cada negocio (ADR-070) | Trabajo `DifusionDeMiembros` |
| `publicidad.usuario_del_socio_invitado` / `_revocado` (outbox) | Correo de invitación (identidad, después del commit) | `PUBLICIDAD_ANUNCIANTES` o `PORTAL_SOCIO` + `ADMIN` · `SERVICIO_PUBLICIDAD` |

## Interfaz

- **Portal:** lista de usuarios con su plantilla, sucursales y el estado de su acceso en texto (no solo
  color); invitar y editar con permisos agrupados por área, donde lo que uno no tiene se ve y no se
  puede marcar; reenviar y revocar con confirmación. Si otra persona lo cambió, se avisa y se recarga.
- **Pantalla de invitación del portal:** mismo flujo que la del backoffice (enlace → TOTP → clave).

## Restricciones aplicables

`R-PUB-08` (un vínculo por socio y usuario) · `R-PUB-22` (cada cambio de acceso sube la versión) · `R-PUB-32` (tope de usuarios) · `R-PUB-35` (cada representante legal reemplazado queda registrado) · `R-PUB-33` (un permiso y una
sucursal vigentes por usuario) · `R-SEG-08` (una asignación vigente por usuario, rol y ámbito) · `R-SEG-01` (el secreto solo como hash con pimienta).

## Evidencia que deja

[[representante_socio_comercial]] · [[permiso_usuario_socio]] · [[sucursal_usuario_socio]] · [[usuario]] · [[token_verificacion]] · [[politica_token]] ·
[[asignacion_rol]].

## Criterios de aceptación

```gherkin
Dado un socio ACTIVO con una publicación cargada
Cuando el operador invita al primer ADMIN dos veces con la misma clave
Entonces hay un solo usuario, un solo vínculo ADMIN y un solo correo

Dado un socio sin publicaciones
Cuando el operador intenta invitar al primer ADMIN
Entonces recibe 409 AP-CU145-02 mientras no tenga paquete, y entra apenas se le habilita uno (E7)

Dado un usuario VENTAS del socio
Cuando intenta invitar a otro usuario
Entonces recibe 403 AP-CU145-03

Dado un socio con un solo ADMIN
Cuando ese ADMIN intenta revocarse a sí mismo
Entonces recibe 409 AP-CU145-04 y sigue siendo ADMIN

Dado un usuario que administra a otros pero no puede retirar dinero
Cuando intenta darse o dar a otro el permiso de retirar
Entonces recibe 403 AP-CU145-11 y nada cambia

Dadas dos personas que editan al mismo usuario sobre la misma versión
Cuando las dos guardan a la vez
Entonces una queda guardada entera y la otra recibe 409 AP-CU145-12

Dado un usuario revocado con la sesión abierta
Cuando hace el pedido siguiente con el mismo token
Entonces recibe 404 AP-VAL-05

Dado un usuario con permisos a medida
Cuando usa el portal
Entonces puede exactamente lo que le dieron y lo demás es 403

Dada una persona que trabaja en dos negocios
Cuando la revocan de uno
Entonces conserva el otro, con los permisos que tenía en ese

Dado un vínculo que cambió de rol y después se revocó
Cuando corre la difusión, aunque corra dos veces
Entonces sale un solo aviso con el estado vigente y su versión

Dado un negocio con un dueño declarado
Cuando se pregunta por esa persona, aunque ya la hayan sustituido
Entonces es parte del negocio por su documento, y otra persona no

Dado un dueño declarado con un dígito cambiado en su documento
Cuando se pregunta por alguien con el mismo nombre
Entonces es parte del negocio; con un nombre solo parecido, no

Dada una persona sin documento que se pueda comparar
Cuando se pregunta si es parte del negocio
Entonces decide el nombre, y no se la da por ajena sin mirarlo

Dado un negocio con más dueños declarados de los que entran en un pedido
Cuando se pregunta por el último de la lista
Entonces se compara con todos y es parte del negocio

Dada una persona que ya es parte por su vínculo y otra que no lo es
Cuando se pregunta por cada una
Entonces queda una fila de rastro por respuesta, sin nombres ni documentos, y por la primera no se consulta a kyc

# Condición 190 y R-PUB-54 · la declaración de no tener relación (apagada hasta que Cumplimiento confirme)
Dado una persona sin documento comparable y la declaración exigida
Cuando se pregunta si puede firmar por un negocio y después declara que no tiene relación
Entonces primero falta la declaración y después puede, sin ella nunca

Dado una declaración vigente
Cuando pasa un año o cambia el representante legal
Entonces vuelve a faltar, y declarar de nuevo la repone

Dado quien figura como parte, sin marcar la casilla o la regla apagada
Cuando intenta declarar o se pregunta por su firma
Entonces quien es parte no puede declarar, sin marcar no queda nada y apagada no se pide

Dado una declaración guardada
Cuando por fuera de la aplicación se la edita, se la borra o se la guarda por más de un año
Entonces la base lo rechaza

Dado la regla apagada
Cuando alguien intenta declarar
Entonces se rechaza y no se guarda nada

```

## Ver también

[[CU-143 Dar de alta un socio comercial con su expediente KYB]] ·
[[CU-146 Editar el perfil del socio]] · [[CU-149 Retirar el saldo del socio]] ·
[[CU-175 Definir paquetes y habilitárselos a un socio]]
