---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-08
criticidad: alta
actores: [Administrador de plataforma, Oficial de cumplimiento, Sistema]
normas: [ASFI Seguridad de la Información, ASFI control interno, segregación de funciones]
---

# CU-08 — Asignar y revocar roles de operador

> **Objetivo.** Que cada operador tenga exactamente los permisos que su función
> exige, por el tiempo que la exige, y que quitarle el acceso sea tan rápido y tan
> auditable como dárselo.

## Actores y disparador

- **Actor principal:** administrador de plataforma.
- **Disparadores:** alta de un empleado; cambio de función; licencia o baja;
  hallazgo de la revisión periódica de accesos; orden del oficial de cumplimiento.

## Precondiciones

1. Existe el [[rol]] con `codigo`, `ambito` y su conjunto de [[permiso]] en
   [[rol_permiso]]; los roles `es_sistema = true` no se editan desde la interfaz.
2. Quien otorga tiene `ACCESOS_ADMINISTRAR` (o `USUARIOS_INTERNOS_GESTIONAR`, con el que entra
   `INTERNAL_IDENTITY_ADMIN`, decisión P-2b), **confirma el acto con step-up** (`evidenciaMfa`
   de propósito `ADMIN`, un solo uso, decisión P-7) y **no es** el destinatario de la
   asignación (`R-SEG-07`, `ck_asignacion_no_autoasignada`). `R-SEG-04` es otra cosa
   —quien autoriza no ejecuta— y confundirlas produce la prueba equivocada.
3. El destinatario tiene [[usuario]] activo y perfil en [[usuario_interno]]. **Si el rol es de ámbito `GLOBAL`, el
   alta no termina en la asignación**: hasta que enrole su [[factor_mfa]] `TOTP` no
   puede abrir sesión, porque `R-SEG-10` no deja insertar la [[sesion]]
   ([[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]).

## Flujo principal

1. Se elige el [[rol]] y el `ambito` de la asignación. Los valores son los del enum
   `AmbitoRol`: **`GLOBAL`** para funciones internas de la plataforma, **`GRUPO`**
   cuando el rol solo aplica a un grupo concreto —en ese caso `ambito_id` guarda el
   `grupo_id` y **sin él la asignación se rechaza**— y `ORGANIZACION` para el alcance
   societario. No existe un ámbito `PLATAFORMA`: el que manda es el `.puml`.
2. Se fija `vigente_hasta` cuando el acceso es temporal: cobertura de vacaciones,
   consultoría externa, investigación puntual. Un acceso sin fecha de fin es una
   decisión, no un descuido, y así se pide confirmarla.
3. **En la misma transacción**:
   - se crea [[asignacion_rol]] con `usuario_id`, `rol_id`, `ambito`, `ambito_id`,
     `otorgada_por` y `otorgada_en`;
   - se registra en [[bitacora_evento]] quién otorgó qué a quién y con qué
     justificación;
   - se emite `evento_dominio` `rol.asignado`.
4. El permiso efectivo se calcula como la unión de los [[permiso]] de los roles
   **vigentes** del usuario: ni revocados, ni vencidos. La aplicación no cachea ese
   cálculo más allá de la vida del token de sesión.
5. Al revocar se escribe `revocada_en` y `motivo_revocacion`; **la fila no se
   borra** (`R-AUD-01`). Las [[sesion]] activas del usuario se invalidan en el acto:
   revocar un permiso y dejar viva la sesión que lo usaba no es revocar nada. No se elige: `cerrarSesiones` del contrato se ignora.
   **Agregar** un rol no cierra sesiones ni reescribe quién y cuándo otorgó los roles
   que el operador ya tenía (GU-06).
6. Un trabajo diario (`VencimientoDeAccesos`, 00:05 America/La_Paz) vence las asignaciones
   cuyo `vigente_hasta` pasó: escribe `revocada_en = vigente_hasta` con motivo
   `VENCIMIENTO`, cierra las sesiones del titular y deja `identidad.rol_vencido` con su
   pedido de aviso (al titular y al oficial de cumplimiento). Toma las filas
   `FOR UPDATE SKIP LOCKED` y la escritura exige `revocada_en IS NULL`: una segunda
   corrida, o una segunda réplica, no vence nada dos veces.
7. **El alta se cierra con el enrolamiento, no con la asignación.** Para un rol
   `GLOBAL` se avisa al destinatario que debe enrolar su TOTP y guardar sus códigos
   de respaldo (`acceso/enrolamiento`,
   [[Flujo de pantallas · backoffice administrador]] §2.0.3). Un operador con rol y
   sin factor es un operador que **no entra**: eso es lo correcto, y por eso el
   informe semanal de accesos vivos separa los que todavía no enrolaron.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El rol es de ámbito `GRUPO` y no se indica `ambito_id` | Rechazo `AMBITO_INCOMPLETO`: un rol de grupo sin grupo sería un rol de plataforma disfrazado |
| 3a | La combinación de roles rompe la segregación de funciones | Rechazo `INCOMPATIBILIDAD_DE_FUNCIONES`: nadie autoriza y ejecuta el mismo tipo de operación (`R-SEG-04`). Pares cerrados (P-3, decisión de Pablo 2026-11-24): `ENTREGA_AUTORIZAR`↔`ENTREGA_EJECUTAR`; `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`↔`CONTABILIDAD_ERP_PAGAR`; `BLOQUEO_AUTORIDAD_REGISTRAR`↔`BLOQUEO_AUTORIDAD_LEVANTAR`; `PUBLICIDAD_ANUNCIANTES`↔`PUBLICIDAD_APROBAR_CAMPANA`↔`PUBLICIDAD_MODERAR` (tres personas) |
| 3b | El rol es `GLOBAL` y el usuario no tiene TOTP | La asignación **se crea y es válida** —[[asignacion_rol]] no tiene columna de estado y no se inventa una—, pero el usuario no abre sesión hasta enrolar el factor (`R-SEG-10`). La respuesta lo dice con `SIN_MFA_CONFIGURADO` y deriva al enrolamiento |
| 5a | Se revoca el último rol con permiso de administración | Rechazo `ULTIMO_ADMINISTRADOR`: la plataforma nunca queda sin quien administre accesos. Se cuentan **personas** con la cuenta `ACTIVO` y una asignación **vigente** (sin revocar, ya otorgada, sin vencer) de `ACCESOS_ADMINISTRAR`, no filas: un segundo administrador suspendido o vencido no cuenta. Vale para revocar, suspender, dar de baja y el reemplazo deprecado |
| — | Sin step-up válido de quien actúa | Rechazo `STEP_UP_REQUERIDO`. Vale para asignar, revocar, alta, suspensión, reactivación, baja y desbloqueo (GU-11). Editar departamento o cargo no es un acto de gobierno y no lo pide |
| — | Quien actúa es el afectado | Rechazo `AUTOASIGNACION`: nadie se asigna, se revoca, se suspende, se reactiva, se da de baja ni se desbloquea a sí mismo |
| — | El destinatario no es un operador con la cuenta `ACTIVO` | Rechazo `DESTINATARIO_NO_HABILITADO` (precondición 3) |
| — | El ámbito pedido no es el del rol | Rechazo `AMBITO_INCOMPLETO`: el ámbito de la asignación es el del rol, como el que mira `R-SEG-10` |
| — | En producción, la cuenta ya tiene un cargo (rol del personal vigente) y se le asigna o aprueba otro | Rechazo `CUENTA_CON_CARGO` (`AP-CU08-25`): una cuenta, un cargo (decisión del dueño, 2026-12-30). Se revoca el que tiene y se da el otro. Con solo los perfiles `local`/`test` se permite. A quien ya tenía dos no se le quita nada: `despliegue/diagnosticos/cuentas_con_dos_cargos.sql` los cuenta |
| — | La misma asignación viva ya existe | Idempotente: responde la misma `asignacionId` con `yaExistia=true`, sin escribir ni anunciar nada. Revocar una ya revocada responde `yaEstabaRevocada=true` |
| — | Baja del empleado | Se revocan **todas** sus asignaciones en un acto (motivo `BAJA: …`), se cierran sus sesiones, la cuenta queda en `BAJA_LABORAL` —estado propio de la baja del personal interno, distinto de la baja voluntaria del participante (decisión de Pablo 2026-11-24)— y se conserva el histórico completo. Repetirla responde `yaEstabaDeBaja=true` |
| — | Suspensión del operador | Suspender revoca **todas** sus asignaciones vivas (motivo `SUSPENSION: …`) y cierra sus sesiones. **Reactivar devuelve la cuenta sin roles**: se vuelven a otorgar uno por uno, con su justificación. Así ningún rol queda vivo esperando una reactivación sin revisión (GU-14; decidido por Pablo el 2026-11-24: se reasignan a cuatro ojos) |
| 6a | Una asignación vencida todavía sin revocar al reasignar el mismo rol | Se la cierra como vencida (`revocada_en = vigente_hasta`) y se escribe la nueva |
| — | El listado del personal interno (`GET /usuarios-internos`, GU-17) llega con el cursor a medias: `antesDe` sin `antesDeId`, o `antesDeId` sin `antesDe` | Rechazo `FILTRO_DE_LISTADO_INVALIDO` (`AP-CU08-12`, HTTP 422) **antes de consultar la base**: una sola mitad del cursor no identifica la última fila vista, y tomarla por la siguiente repetiría o saltearía operadores sin aviso. El cursor va completo (las dos mitades de la última fila de la página anterior) o no va (primera página) |
| — | Llega el reemplazo deprecado `PUT /usuarios-internos/{id}/roles` | Rechazo `OPERACION_RETIRADA` (`AP-CU08-16`, HTTP 410) sin tocar nada: el reemplazo no pedía step-up y ningún cliente lo usa (2026-12-02, R2-01). Los roles se asignan y revocan de a uno, con su justificación y step-up |
| — | El rol tiene un permiso `ALTO` o `CRITICO` | 202: queda pedido y otra persona, ni quien lo pidió ni quien lo recibe, lo aprueba o lo rechaza (CU-135, ADR-095). En el alta de un operador rige lo mismo: la cuenta nace sin ese rol |
| — | Acceso de emergencia fuera de horario | Se otorga con `vigente_hasta` de horas y queda marcado para revisión obligatoria del oficial de cumplimiento |

## Postcondiciones

- El permiso efectivo de cualquier operador es reconstruible a cualquier fecha
  pasada a partir de las asignaciones y sus vigencias.
- Ningún acceso queda vivo sin alguien que lo haya otorgado con nombre y fecha.

## Contrato · `openapi/identidad.yaml`

Rutas reales (la ruta `/accesos/...` que proponía este documento no está entre los prefijos
que el gateway enruta a `identidad`; quedó bajo `/usuarios-internos`, ambigüedad registrada
en `docs/trabajo/2026-11-24-gu-b/PLAN.md`):

| Operación | Ruta | Exige |
| --- | --- | --- |
| `asignarRolDeOperador` | `POST /usuarios-internos/{id}/asignaciones` (`Idempotency-Key`) | `ACCESOS_ADMINISTRAR` o `USUARIOS_INTERNOS_GESTIONAR` + step-up |
| `revocarAsignacionDeRol` | `POST /usuarios-internos/asignaciones/{asignacionId}/revocacion` | ídem (es POST porque lleva el motivo en el cuerpo) |
| `darDeBajaUsuarioInterno` | `POST /usuarios-internos/{id}/baja` | ídem |
| `informeDeAccesos` | `GET /usuarios-internos/accesos/informe?seccion=VIVOS\|POR_VENCER\|SIN_TOTP&pagina&limite` | `ACCESOS_ADMINISTRAR` o `USUARIOS_INTERNOS_LEER` |
| `asignarRolesUsuarioInterno` | `PUT /usuarios-internos/{id}/roles` | **Deprecado**: compatible mientras el backoffice migra; aplica la diferencia (GU-06) |

```ts
export const EntradaCU08 = z.object({            // POST /usuarios-internos/{id}/asignaciones
  rolId:         z.string().uuid(),
  ambito:        z.enum(['GLOBAL', 'GRUPO', 'ORGANIZACION']),
  ambitoId:      z.string().uuid().nullable(),
  vigenteHasta:  z.string().datetime().nullable(),
  justificacion: z.string().min(10).max(200),
  evidenciaMfa:  z.string().min(20).max(4096),  // JWT step-up, proposito ADMIN, un solo uso
}).strict()

export const EntradaRevocarCU08 = z.object({     // POST .../asignaciones/{asignacionId}/revocacion
  motivoRevocacion:   z.string().min(10).max(120),
  cerrarSesiones:     z.boolean().default(true),
  evidenciaMfa:       z.string().min(20).max(4096),
}).strict()

export const SalidaCU08 = z.object({
  asignacionId:      z.string().uuid(),
  usuarioId:         z.string().uuid(),
  rolCodigo:         z.string(),
  ambito:            z.enum(['GLOBAL', 'GRUPO', 'ORGANIZACION']),
  ambitoId:          z.string().uuid().nullable(),
  permisosEfectivos: z.array(z.string()),
  requiereMfa:       z.boolean(),
  vigenteHasta:      z.string().datetime().nullable(),
  yaExistia:         z.boolean(),
}).strict()

export const ErroresCU08 = {
  ROL_INEXISTENTE:              'AP-CU08-01',
  AMBITO_INCOMPLETO:            'AP-CU08-02',
  INCOMPATIBILIDAD_DE_FUNCIONES:'AP-CU08-03',
  AUTOASIGNACION:               'AP-CU08-04',
  SIN_MFA_CONFIGURADO:          'AP-CU08-05',
  ULTIMO_ADMINISTRADOR:         'AP-CU08-06',
  LOTE_CON_REPETIDOS:           'AP-CU08-07',
  ROL_NO_ASIGNABLE:             'AP-CU08-08',
  STEP_UP_REQUERIDO:            'AP-CU08-09',
  DESTINATARIO_NO_HABILITADO:   'AP-CU08-10',
  MOTIVO_REQUERIDO:             'AP-CU08-11',
  FILTRO_DE_LISTADO_INVALIDO:   'AP-CU08-12',
  FECHA_DE_NACIMIENTO_INVALIDA: 'AP-CU08-13',
  OPERADOR_MENOR_DE_EDAD:       'AP-CU08-14',
  FECHA_YA_DECLARADA:           'AP-CU08-15',
  OPERACION_RETIRADA:           'AP-CU08-16',
  INVITACION_YA_USADA:          'AP-CU08-17',
  ESPERAR_PARA_REENVIAR:        'AP-CU08-18',
  SIN_SUPERUSUARIOS:            'AP-CU08-19',
  CLAVE_DE_OTRAS_ALARMAS:       'AP-CU08-20',
  EXCEPCION_NO_ADMITIDA:        'AP-CU08-21',
  EXCEPCION_NO_VIGENTE:         'AP-CU08-22',
  PLAZO_DE_EXCEPCION_INVALIDO:  'AP-CU08-23',
  CORREO_CON_ALIAS:             'AP-CU08-24',
  CUENTA_CON_CARGO:             'AP-CU08-25',
  SIN_FICHA_PENDIENTE:          'AP-CU08-26',
  SOLICITUD_DE_FICHA_NO_VIGENTE: 'AP-CU08-27',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ROL_INEXISTENTE` | El `rolId` no existe o el rol fue dado de baja |
| `AMBITO_INCOMPLETO` | Ámbito `GRUPO` sin `ambitoId` |
| `INCOMPATIBILIDAD_DE_FUNCIONES` | La combinación resultante viola la segregación de funciones (`R-SEG-04`) |
| `AUTOASIGNACION` | Quien otorga es el destinatario: **nadie se amplía sus propios permisos** |
| `SIN_MFA_CONFIGURADO` | El rol es de ámbito `GLOBAL` y el usuario no tiene TOTP confirmado: la asignación queda escrita, pero no podrá entrar hasta enrolarlo (`R-SEG-10`) |
| `ULTIMO_ADMINISTRADOR` | La revocación dejaría la plataforma sin administrador de accesos |
| `LOTE_CON_REPETIDOS` | Al resolver los nombres de operadores que firmaron (`POST /usuarios-internos/nombres`), la lista repite un identificador |
| `ROL_NO_ASIGNABLE` | El rol existe pero no se otorga a personal interno: de participante (`PARTICIPANTE`, `ORGANIZADOR`, todo rol de ámbito `GRUPO`), `ANUNCIANTE` o una identidad de servicio `SERVICIO_*` (GU-13) |
| `STEP_UP_REQUERIDO` | El acto de gobierno no trae una evidencia step-up válida de quien actúa: ajena, vencida, de otro propósito o ya usada |
| `DESTINATARIO_NO_HABILITADO` | El destinatario no tiene perfil interno o su cuenta no está `ACTIVO` |
| `MOTIVO_REQUERIDO` | El alta de un operador llega sin motivo (el contrato lo deja opcional solo por compatibilidad) |
| `FILTRO_DE_LISTADO_INVALIDO` | `AP-CU08-12` · cursor a medias en `GET /usuarios-internos` (GU-17): llega `antesDe` sin `antesDeId` o al revés |
| `FECHA_DE_NACIMIENTO_INVALIDA` | `AP-CU08-13` · el alta de un operador llega sin fecha de nacimiento o con una futura (GU-17: la declara quien da el alta, sin valor por omisión) |
| `OPERADOR_MENOR_DE_EDAD` | `AP-CU08-14` · el alta de un operador con menos de 18 años cumplidos hoy (A9, decisión de Pablo 2026-11-26); cumplirlos hoy mismo alcanza |
| `FECHA_YA_DECLARADA` | `AP-CU08-15` · se intenta completar la fecha de nacimiento de un operador que ya tiene una (GU-17/A8: solo se completa a quien está «sin dato»; no se reescribe) |
| `OPERACION_RETIRADA` | `AP-CU08-16` · HTTP 410 · el reemplazo deprecado `PUT /usuarios-internos/{id}/roles` (GU-05) fue retirado: cambiaba roles sin step-up (R2-01). Responde sin efecto a quien tiene el permiso; sin permiso, 403 |
| `INVITACION_YA_USADA` | `AP-CU08-17` · la persona ya definió su clave: no hay invitación que reenviar (CU-197) |
| `ESPERAR_PARA_REENVIAR` | `AP-CU08-18` · se pide otra invitación antes de la espera o pasado el tope del día (CU-197) |
| `SIN_SUPERUSUARIOS` | `AP-CU08-19` · el evaluador de alarmas pide avisar por correo y nadie tiene hoy un cargo de superusuario de sistemas con la cuenta activa: no se da por entregado (condición 173, [[CU-80 Despachar una notificación]]) |
| `CLAVE_DE_OTRAS_ALARMAS` | `AP-CU08-20` · el evaluador repite la clave de un aviso con otras alarmas: contestar «aceptado» sería decir que se avisaron |
| `EXCEPCION_NO_ADMITIDA` | `AP-CU08-21` · no hay conflicto que cubrir o esas funciones no se juntan nunca (ADR-095) |
| `EXCEPCION_NO_VIGENTE` | `AP-CU08-22` · la excepción ya se resolvió o venció |
| `PLAZO_DE_EXCEPCION_INVALIDO` | `AP-CU08-23` · el vencimiento no es futuro o pasa de 24 horas (valor provisorio, D-4) |
| `CORREO_CON_ALIAS` | `AP-CU08-24` · en producción el correo del operador no lleva alias: una persona por cargo (D-7) |
| `CUENTA_CON_CARGO` | `AP-CU08-25` · en producción la cuenta ya tiene un cargo y se le quiere sumar otro |
| `SIN_FICHA_PENDIENTE` | `AP-CU08-26` · se pide o aprueba la ficha de una cuenta que no la necesita |
| `SOLICITUD_DE_FICHA_NO_VIGENTE` | `AP-CU08-27` · la solicitud de ficha ya se resolvió o no existe |

Decisión D-1 (2026-12-27): una vez aplicada, los administradores no reciben de nuevo las tareas que dejaron (`R-SEG-32`), y
ni Seguridad ni quienes dan accesos bajan de dos personas activas sin nombrar antes a otra (`R-SEG-33`); hoy la base rechaza el cambio como dato inválido.

### Contrato de eventos (bitácora y aviso) · forma v1

Cada acto deja, **en la misma transacción** (outbox), dos eventos. El consumidor de la
bitácora es `auditoria` (lote E); el del aviso es `notificaciones`.

| Acción | `tipo` del evento de bitácora | `agregado` |
| --- | --- | --- |
| `ROL_ASIGNADO` | `identidad.rol_asignado` | `asignacion_rol` |
| `ROL_REVOCADO` | `identidad.rol_revocado` | `asignacion_rol` |
| `ROL_VENCIDO` | `identidad.rol_vencido` | `asignacion_rol` |
| `OPERADOR_DADO_DE_ALTA` | `identidad.usuario_interno_creado` | `usuario` |
| `OPERADOR_SUSPENDIDO` | `identidad.usuario_interno_suspendido` | `usuario` |
| `OPERADOR_REACTIVADO` | `identidad.usuario_interno_reactivado` | `usuario` |
| `OPERADOR_DADO_DE_BAJA` | `identidad.usuario_interno_dado_de_baja` | `usuario` |
| `OPERADOR_DESBLOQUEADO` | `identidad.usuario_interno_desbloqueado` | `usuario` |
| `OPERADOR_FECHA_COMPLETADA` | `identidad.usuario_interno_fecha_completada` | `usuario` |

Carga del evento de bitácora: `version` (`"1"`), `accion`, `actorId` (quien actuó; en
`ROL_VENCIDO` del trabajo diario es el id fijo del proceso), `actorRol` (el rol de la sesión
que actuó), `origen` (`PANEL_ADMIN` para los actos del backoffice, `TAREA_PROGRAMADA` para
el vencimiento: los valores del catálogo de `bitacora_evento` que lee el consumidor de
`auditoria`), `afectadoId`, `motivo` (la justificación o el motivo completo), `ocurridoEn`
(ISO-8601) y el detalle de la acción: `asignacionId`, `rolId`,
`rolCodigo`, `ambito`, `ambitoId`, `vigenteHasta`, `requiereMfa`, `sesionesCerradas`,
`asignacionesRevocadas`, `asignacionIds`, `estadoAnterior`, `vencioEn`, según corresponda.
Pedido de aviso `identidad.aviso_de_acceso_solicitado` (agregado `usuario`, id del
afectado): `version`, `eventoNotificable` = `ACCESO_DE_OPERADOR_CAMBIADO`, `eventoOrigen`
(el tipo de arriba), `accion`, `afectadoId`, `canal` = `CORREO` y `destinatarios`: el
afectado y quienes tienen vigente y activo alguno de estos roles: `SUPER_ADMIN`, `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN`,
`RESPONSABLE_SEGURIDAD` u `OFICIAL_CUMPLIMIENTO` (P-5, ampliada por ADR-095). También avisan los cambios de roles
personalizados (CU-135) y la revelación de un dato (CU-134). Con más de 50 destinatarios se parte en varios pedidos. **Solo
identificadores**: el correo lo resuelve `notificaciones` por el canal verificado; nunca
viaja correo, teléfono ni documento (regla 90.2.1). Cambiar esta forma de forma
incompatible sube `version`.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `permisosEfectivos(asignaciones, ahora)` | Une los permisos de los roles vigentes a una fecha; puro |
| Átomo | `violaSegregacion(permisos)` | Detecta pares autorizar/ejecutar incompatibles; puro y con tabla de pares explícita |
| Molécula | `RolRepositorio` · `AsignacionRolRepositorio` | Persistencia y consulta por usuario y vigencia |
| Molécula | `InvalidadorDeSesiones` | Cierra las sesiones vivas del usuario afectado |
| Organismo | `CU08AsignarRol` · `CU08RevocarRol` | Transacción: valida, escribe, bitácora, evento e invalidación |
| Organismo | `GobiernoDeAccesos` · `CU08DarDeBaja` · `CU08VencerAccesos` · `CU08InformeDeAccesos` | Step-up, nadie sobre sí mismo, nunca sin administrador, idempotencia; baja, vencimiento e informe |
| Molécula | `BitacoraDeAccesos` | Evento de bitácora y pedido de aviso de cada acto, en la transacción del acto |
| Página | `RutasDeAccesos`, servidas por `UsuariosInternosController` (`POST /usuarios-internos/{id}/asignaciones` · `POST /usuarios-internos/asignaciones/{id}/revocacion` · `POST /usuarios-internos/{id}/baja` · `GET /usuarios-internos/accesos/informe`) | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `rol.asignado` | Aviso al destinatario y al oficial de cumplimiento | `ACCESOS_ADMINISTRAR` |
| `rol.revocado` | Invalidación de sesiones y aviso | `ACCESOS_ADMINISTRAR` |
| `rol.vencido` | Trabajo diario de caducidad; informe semanal de accesos vivos | — |
| `identidad.aviso_de_acceso_solicitado` | Correo al afectado y a Sistemas, Seguridad y Cumplimiento | — |

## Interfaz

- **App:** sin pantalla. Los roles de operador son internos.
- **Backoffice:** *Accesos*: matriz de usuarios por rol, con vigencia, quién otorgó
  y un botón de revocación inmediata; y el informe de accesos que vencen esta semana.

## Restricciones aplicables

`R-SEG-04` · `R-SEG-07` · `R-SEG-08` · `R-SEG-10` · `R-SEG-12` · `R-SEG-18` · `R-SEG-21` · `R-SEG-37` · `R-SEG-38` · `R-AUD-01` · `R-AUD-04`

## Evidencia que deja

[[asignacion_rol]] · [[rol]] · [[permiso]] · [[rol_permiso]] · [[bitacora_evento]] ·
`evento_dominio` · [[sesion]]

## Accesos sin uso y revision

El informe de accesos tiene la seccion `SIN_USO`: asignaciones de rol global cuyo titular no abre ni renueva una sesion desde
hace 30 dias (provisorio, decision D-6, lo confirma Cumplimiento), o que nunca ingreso y tiene el acceso dado hace mas. Quien
revisa deja constancia en [[revision_de_acceso]]: quien, cuando y cuantos habia. No revoca ni suspende.

## Ficha de una cuenta interna

Una cuenta con un cargo interno y sin ficha no se puede suspender ni dar de baja por la via normal. La ficha se carga con
[[solicitud_de_ficha]]: una persona la pide y otra la aprueba, ninguna es la de la cuenta, cada una con su segundo factor.

## Criterios de aceptación

```gherkin
Dada un alta de operador con una fecha de nacimiento futura
Cuando se la intenta crear
Entonces se rechaza con AP-CU08-13

Dado un usuario que no es personal interno
Cuando se intenta guardarlo sin fecha de nacimiento
Entonces la base lo rechaza (R-SEG-18)

Dado un operador del personal interno
Cuando se lo guarda sin fecha de nacimiento
Entonces se acepta como sin dato

Dado un operador sin dato de fecha de nacimiento
Cuando se completa su fecha real con step-up
Entonces queda guardada
Y la bitácora lo registra

Dado un operador que ya tiene su fecha de nacimiento
Cuando se intenta completarla otra vez
Entonces se rechaza con AP-CU08-15

Dada un alta de operador que cumple 18 años hoy
Cuando se la valida
Entonces se acepta

Dada un alta de operador con 17 años y 364 días
Cuando se la valida
Entonces se rechaza con AP-CU08-14

Dada un alta de operador con una fecha de nacimiento real
Cuando se la valida
Entonces se acepta sin cambiarla

Dado un rol de ámbito GLOBAL con permisos de cumplimiento
Cuando el administrador se lo asigna a un analista con MFA configurado
Entonces existe una asignacion_rol vigente
Y sus permisos efectivos incluyen los del rol

Dado un usuario que ya tiene el permiso de autorizar entregas
Cuando se le intenta asignar el rol que ejecuta entregas
Entonces se rechaza con INCOMPATIBILIDAD_DE_FUNCIONES

Dada una asignación vigente con una sesión abierta
Cuando se la revoca
Entonces la asignación queda con revocada_en y motivo
Y la sesión del usuario deja de ser válida

Dada una asignación con vigente_hasta en el pasado
Cuando corre el trabajo diario de caducidad
Entonces deja de contar en los permisos efectivos sin que nadie la borre

Dado un usuario sin factor TOTP
Cuando se le asigna un rol de ámbito GLOBAL
Entonces la asignacion_rol queda escrita y vigente
Y al intentar abrir su sesion la base la rechaza por R-SEG-10

Dado un administrador de plataforma
Cuando intenta asignarse a sí mismo un rol
Entonces la restricción ck_asignacion_no_autoasignada lo rechaza (R-SEG-07)

Dado un usuario con un rol vigente
Cuando se piden los codigos de rol
Entonces vienen
Y los de una asignacion revocada no

Dado un usuario sin roles
Cuando se piden los codigos de rol
Entonces no hay ninguno

Dado un operador activo sin el rol
Cuando el administrador se lo asigna por asignación con justificación y step-up
Entonces la asignación queda con quién y cuándo la otorgó
Y la bitácora registra rol_asignado con la justificación
Y se pide el aviso al afectado y al oficial de cumplimiento

Dada una asignación viva igual
Cuando se repite la misma asignación
Entonces se devuelve la misma asignación sin escribir otra ni emitir otro evento

Dado un operador con dos roles
Cuando se le agrega un tercero
Entonces las asignaciones existentes conservan quién y cuándo las otorgó
Y sus sesiones siguen abiertas

Dado un acto de gobierno sin evidencia step-up válida
Cuando se intenta
Entonces se rechaza con STEP_UP_REQUERIDO y no se escribe nada

Dado un administrador
Cuando intenta revocar su propia asignación
Entonces se rechaza con AUTOASIGNACION

Dado un único administrador de accesos activo
Cuando se revoca su asignación
Entonces se rechaza con ULTIMO_ADMINISTRADOR

Dado un segundo administrador con la cuenta suspendida
Cuando se revoca la asignación del único administrador activo
Entonces se rechaza con ULTIMO_ADMINISTRADOR

Dada una asignación revocada
Cuando se la revoca otra vez
Entonces responde que ya estaba revocada sin emitir otro evento

Dado un participante sin perfil interno
Cuando se le intenta asignar un rol
Entonces se rechaza con DESTINATARIO_NO_HABILITADO

Dado un operador con asignaciones y una sesión abierta
Cuando se lo da de baja
Entonces todas sus asignaciones quedan revocadas con motivo sin borrarse
Y su sesión se cierra
Y la cuenta queda en BAJA_LABORAL

Dado un operador dado de baja
Cuando se repite la baja
Entonces responde que ya estaba de baja sin emitir otro evento

Dado un operador con roles
Cuando se lo suspende
Entonces sus asignaciones se revocan
Y al reactivarlo vuelve sin roles

Dada una asignación vencida sin revocar
Cuando corre el trabajo diario de vencimiento
Entonces queda revocada en su vigente_hasta con motivo VENCIMIENTO
Y una segunda corrida no la vuelve a tocar

Dado un acceso que vence en tres días y un operador sin TOTP
Cuando se pide el informe de accesos
Entonces el primero aparece por vencer
Y el segundo aparece sin TOTP

Dado un administrador de accesos que pide el listado del personal interno
Cuando manda antesDe sin antesDeId, o antesDeId sin antesDe
Entonces se rechaza con AP-CU08-12 FILTRO_DE_LISTADO_INVALIDO
Y no se consulta la base

Dado un administrador de accesos que pide la segunda página del personal interno
Cuando manda antesDe y antesDeId de la última fila de la primera página
Entonces recibe las filas siguientes sin repetir ninguna

Dado un administrador con permiso de exportar el personal interno
Cuando exporta tres personas
Entonces recibe el archivo con su encabezado, sin correo ni telefono
Y quedan tres filas de rastro de lectura a su nombre

Dado un administrador con permiso de exportar el personal interno
Cuando el filtro no coincide con nadie
Entonces el archivo trae solo el encabezado
Y no se escribe ningun rastro

Dada una transacción que ya tomó el candado de continuidad
Cuando otra evalúa «no dejar sin administrador»
Entonces espera hasta que la primera termina

Dado el catalogo sembrado de pares incompatibles
Cuando se lo consulta
Entonces trae los veintidos pares de P-3, D-2, avisos comerciales, ADR-095 y las segundas firmas de compras, restituciones y recargos, y cada uno produce rechazo

Dado un codigo de permiso inexistente
Cuando se lo declara en un par incompatible
Entonces la clave foranea lo rechaza

Dado un par de permisos incompatibles
Cuando se lo declara contra si mismo o repetido al reves
Entonces el orden canonico lo rechaza (R-SEG-19)

Dado un participante con su verificacion KYC
Cuando intenta aprobarsela o insertar una aprobada
Entonces la politica de fila lo rechaza

Dado un participante
Cuando intenta asignarse un rol
Entonces la politica de fila lo rechaza

Dado un participante
Cuando edita su idioma
Entonces se guarda
Y cuando intenta cambiar su nivel KYC o su estado
Entonces la base lo rechaza (R-SEG-20)

Dado el sistema
Cuando actualiza el nivel KYC de un usuario
Entonces la base lo permite

Dadas las tablas de lectura por titular
Cuando se consultan sus politicas
Entonces hay una politica por operacion y la de escritura no admite al titular

Dado un participante que NO es personal interno
Cuando un administrador intenta activarlo por /usuarios-internos
Entonces no es personal interno (404 en la ruta) y su estado NO cambia

Dado un participante
Cuando se completa su fecha de nacimiento por la ruta del personal
Entonces tampoco se toca (el JOIN a usuario_interno es obligatorio)

Dado personal interno dado de baja
Cuando se intenta reactivarlo por el PATCH
Entonces se rechaza: la baja no se deshace con un cambio de estado

Dado un rol de servicio, de participante o de ambito grupo
Cuando un administrador lo asigna a personal interno
Entonces 403 (fuera de la lista blanca) y no se escribe ninguna asignacion

Dado un rol de personal interno
Cuando un administrador lo asigna por el caso de uso vigente
Entonces se asigna y no se rompe lo bueno

# Accesos y segregación de funciones (ADR-095)
Dado quien ejecuta entregas
Cuando se le suma el rol que las autoriza
Entonces la base lo rechaza (R-SEG-21)

Dado un rol que la persona ya tiene
Cuando se le suma al rol el permiso contrario, sin contexto de sesion
Entonces la base lo rechaza

Dado un rol con un permiso
Cuando se le suma el permiso contrario
Entonces la base lo rechaza aunque nadie lo tenga

Dada una asignacion vencida
Cuando se le alarga la vigencia y completa un par
Entonces la base lo rechaza

Dado quien ya estaba en conflicto
Cuando se le revoca un rol
Entonces se puede: quitar acceso nunca se rechaza

Dado un control cuyo dueno no ve todas las filas
Cuando se escribe por cualquiera de los dos caminos
Entonces se niega a decidir en vez de aprobar

Dada una transaccion en otro aislamiento
Cuando se asigna un rol
Entonces la base se niega

Dado el servicio
Cuando intenta escribir los pares incompatibles
Entonces no tiene permiso

Dado un rol recien asignado
Cuando se le suma el permiso contrario por el repositorio de roles
Entonces sale AP-CU135-13 y no una falla interna

Dadas dos asignaciones incompatibles a la vez
Cuando las dos escriben
Entonces queda una sola, en cada ronda

Dado un rol inofensivo
Cuando a la vez se lo asigna y se le suma el permiso contrario
Entonces entra uno solo de los dos cambios

Dados dos administradores a la vez
Cuando asignan por el servicio dos roles incompatibles
Entonces uno recibe AP-CU08-03 y no una falla interna

Dado un rol de riesgo alto
Cuando una persona lo asigna
Entonces queda pedido y nadie lo recibe

Dado un rol sin permisos altos
Cuando una persona lo asigna
Entonces se da en el acto

Dado un rol pedido
Cuando otra persona lo aprueba
Entonces se asigna a nombre de quien aprobo, una sola vez

Dado un rol pedido
Cuando lo aprueba quien lo pidio o quien lo recibiria
Entonces se rechaza y no se asigna

Dado un rol pedido
Cuando cambian sus permisos antes de aprobarlo
Entonces la aprobacion se rechaza: no es lo que se vio

Dado un rol pedido
Cuando otra persona lo rechaza
Entonces nadie lo recibe y no se puede aprobar

Dado un rol pedido
Cuando la persona recibe antes otro incompatible
Entonces la aprobacion se rechaza

Dado quien tiene un rol
Cuando propone o aprueba sumarle un permiso
Entonces se rechaza

Dado un pedido sin vencimiento
Cuando se pide lo mismo con otro plazo
Entonces se rechaza avisando

Dado un pedido
Cuando quien lo hizo fue suspendido, o pasaron siete dias
Entonces no se puede aprobar

Dado un aprobador que debe su acceso solo a quien pide
Cuando aprueba
Entonces se rechaza, hasta que un tercero lo confirme

Dada un alta con un rol de riesgo alto
Cuando la hace una sola persona
Entonces la cuenta nace sin rol y el rol queda pedido

Dada un alta con un rol que no es de personal interno
Cuando se pide
Entonces se rechaza sin crear nada

Dadas dos alarmas críticas
Cuando el evaluador pide avisar
Entonces sale un solo pedido con las dos, para cada superusuario de sistemas activo y para nadie más

Dado que hay más superusuarios que correos por día
Cuando el evaluador pide el primer aviso del día
Entonces sale igual, y el siguiente se rechaza

Dados más de 50 superusuarios
Cuando el evaluador pide avisar
Entonces salen varios pedidos de hasta 50, y nadie queda afuera ni repetido

Dado un rol duplicado
Cuando alguien lo asigna
Entonces 403 y no se escribe nada

Dado quien ya tiene un duplicado
Cuando se pide de nuevo
Entonces sigue valiendo, sin error

Dado el catálogo de roles
Cuando se listan los que se pueden dar
Entonces los originales y la jefatura financiera se ofrecen y los duplicados no

Dado quien ejecuta entregas
Cuando se le suma el rol que las autoriza
Entonces la base lo rechaza (R-SEG-21)

Dado un par que admite excepcion
Cuando la aprueba otra persona
Entonces el rol queda hasta que vence

Dado un par que no admite excepcion, o un plazo de mas de 24 horas
Cuando se pide
Entonces se rechaza

Dado un pedido vencido o rechazado
Cuando se aprueba
Entonces se rechaza y no hay rol

Dado un pedido sin aprobar
Cuando se escribe la asignacion directo en la base
Entonces la base la rechaza

Dada una excepcion aprobada
Cuando se estira el rol mas alla de su plazo
Entonces la base lo rechaza

Dado personas en los cargos que reciben
Cuando se aplica D-1
Entonces el administrador general no mueve plata ni restablece claves y sus tareas pasan a Tesoreria

Dado una persona fija y otra con vencimiento en Seguridad
Cuando se siembra
Entonces D-1 no se aplica y todo queda como estaba

Dado D-1 aplicada
Cuando se va quien recibio la tarea y se siembra otra vez
Entonces el administrador sigue sin ella

Dado D-1 aplicada
Cuando se concede la tarea a mano al administrador
Entonces la base lo rechaza

Dado D-1 aplicada
Cuando la penultima persona de Seguridad pierde el cargo o se suspende sin relevo
Entonces se rechaza

Dado D-1 aplicada
Cuando hay relevo nombrado o se contiene una cuenta comprometida
Entonces no se bloquea

Dado D-1 aplicada
Cuando la penultima persona que da accesos pierde el cargo sin relevo
Entonces se rechaza

Dado el entorno de prueba
Cuando se da de alta un operador con alias
Entonces se admite

Dado produccion
Cuando se da de alta un operador con alias
Entonces AP-CU08-24

Dado producción
Cuando se suma un segundo cargo
Entonces se rechaza; revocado el primero, entra

Dado una solicitud pendiente
Cuando la persona recibe otro cargo
Entonces aprobarla se rechaza

Dado TEST o desarrollo
Cuando se suma un segundo cargo
Entonces se permite y se cuenta

Dado dos asignaciones a la vez
Cuando corren en producción
Entonces queda un solo cargo

Dado los perfiles activos
Cuando son solo local o test
Entonces se permite; si no, rige la regla

Dado D-1 y D-2 aplicadas
Cuando se mira al administrador general
Entonces da accesos y no mueve plata, publica tarifas, ve datos ocultos ni reinicia claves

Dado personas en Finanzas y Contabilidad
Cuando se aplica D-2
Entonces el tarifario lo propone Finanzas, lo decide Contabilidad y el administrador y Comercial dejan de hacerlo

Dado D-2 aplicada
Cuando se concede a mano publicar al administrador
Entonces la base lo rechaza

Dada una persona que junta dos permisos incompatibles
Cuando se corre el informe
Entonces aparece con ese par y conserva sus asignaciones; con uno solo no aparece

Dado D-1 y D-2 aplicadas
Cuando se cruzan las filas 1 a 5 con cada cargo
Entonces ninguno junta las dos puntas

Dados accesos con y sin ingresos recientes
Cuando se pide la seccion sin uso
Entonces estan solo los que no ingresan hace mas de 30 dias

Dada una revision
Cuando se deja constancia dos veces con la misma clave
Entonces hay una sola, con quien la firmo y lo que conto el servidor

Dado el rol del servicio
Cuando quiere cambiar, borrar o firmar por otra persona
Entonces la base lo rechaza

Dada una cuenta con cargo interno y sin ficha
Cuando una persona la pide y otra la aprueba
Entonces queda la ficha, quien pidio y quien aprobo, y el hecho para la bitacora

Dado un pedido de ficha
Cuando lo resuelve quien lo pidio, la persona de la cuenta o alguien sin segundo factor
Entonces no queda ficha

Dado el rol del servicio
Cuando escribe la solicitud a nombre de otro o cambia lo resuelto
Entonces la base lo rechaza con R-SEG-38
```

## Ver también

[[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-09 Cambiar credenciales y solicitar la baja]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[Seguridad]] · [[CU-49 Designar al oficial de cumplimiento y capacitar]] · [[CU-55 Gestionar un incidente de seguridad]] · [[CU-90 Postular a organizador y habilitarse]] · [[CU-91 Firmar y rescindir el contrato de organizador]] · [[CU-135 Crear, editar y retirar roles personalizados con step-up y cuatro ojos]] · [[CU-136 Gobernar las cuentas de servicio con credencial de un solo uso]] · [[CU-197 Invitar operadores por correo y sembrar uno por rol]]
