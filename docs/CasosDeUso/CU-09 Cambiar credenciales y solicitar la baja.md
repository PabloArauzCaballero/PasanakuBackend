---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-09
criticidad: alta
actores: [Usuario, Soporte, Responsable de seguridad, Sistema]
normas: [ASFI Seguridad de la Información, ASFI Consumidor Financiero, Protección de datos, ISO/IEC 27001 A.5.17, ISO/IEC 27001 A.8.2]
---

# CU-09 — Cambiar credenciales y solicitar la baja

> **Objetivo.** Que el usuario pueda cambiar su clave, recuperarla si la perdió y
> pedir la baja de la cuenta, sin que ninguno de esos tres caminos se convierta en
> una forma de tomarle la cuenta a otro ni de escaparse de una deuda.

## Actores y disparador

- **Actor principal:** usuario titular.
- **Disparadores:** cambio voluntario; olvido de clave; sospecha de compromiso;
  vencimiento de la política de rotación para operadores; decisión de dar de baja.

## Precondiciones

1. Existe [[credencial_acceso]] vigente para el usuario.
2. Para el cambio con clave conocida: sesión activa y verificada.
3. Para la recuperación: canal verificado en [[canal_vinculado]] y
   [[politica_token]] con vencimiento y usos definidos.
4. Para la recuperación **de un operador** —usuario con [[asignacion_rol]] vigente sobre
   un [[rol]] de ámbito `GLOBAL`—: existe otra identidad con el permiso
   `SEGURIDAD_ACCESO_RESTABLECER` disponible para aprobar
   ([[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]).

## Flujo principal

1. **Cambio con clave conocida.** Se pide la clave actual y la nueva. Se valida la
   nueva contra la política —longitud, no reutilización, no derivada del documento
   ni del teléfono— y se compara contra [[historial_credencial]]: **las últimas N
   claves no se pueden repetir**, y la vigente tampoco. Va de a uno por persona, con el mismo
   turno que el ingreso y la recuperación. La clave actual tiene el tope y la espera creciente
   del ingreso ([[CU-04 Autenticar con MFA y registrar dispositivo]] §2a), en una cuenta aparte: agotarla frena
   el cambio, no el ingreso ni la recuperación.
2. **En la misma transacción**:
   - la clave anterior pasa a [[historial_credencial]] con `hash_contrasena` y
     `reemplazada_en`;
   - se actualiza [[credencial_acceso]] con el hash nuevo;
   - se cierran **todas** las [[sesion]] salvo la que hizo el cambio;
   - se registra en [[bitacora_evento]] y se emite `evento_dominio`
     `credencial.cambiada`.
3. Se notifica al usuario por **todos** sus canales verificados, con el aparato y la
   hora: si no fue él, tiene que enterarse por una vía que el atacante no controle.
4. **Recuperación.** Se emite [[token_verificacion]] de un solo uso y vencimiento
   corto al canal verificado. Cada intento se registra en
   [[intento_validacion_token]]; agotados los intentos, el token muere.
   **Construido el 2026-12-25** ([[ADR-099 Recuperación de clave de la persona]]): `POST /cuenta/clave-olvidada` pide el
   código y `POST /cuenta/clave-olvidada/confirmacion` lo presenta con la clave nueva. El canal es el correo confirmado en
   el alta y **no alcanza solo**: el código sale únicamente si se pide desde un teléfono donde esa persona ya había
   ingresado. Desde otro, por ahora la atiende soporte: la vía asistida es la segunda entrega. La respuesta del pedido es la misma exista o no la cuenta; un código errado, vencido, usado o inexistente da un
   solo rechazo (`TOKEN_INVALIDO`); una clave que no cumple la política no gasta el código.
   **4b · Vía asistida.** Quien cambió de teléfono, reinstaló la app o perdió el correo pide su cuenta sin haber ingresado:
   confirma un **correo nuevo** con un código, manda su documento por los dos lados y su cara, y queda en
   `recuperacion_asistida`. Una persona del equipo con `RECUPERACION_PERSONA_VERIFICAR` compara las fotos con el
   expediente de identidad; **otra**, con `RECUPERACION_PERSONA_APROBAR`, aprueba. Las dos firman con su segundo factor y
   ninguna puede ser la dueña (`R-SEG-30`). Al aprobar empieza una espera de 24 horas y la dueña recibe el aviso por todos
   sus canales de siempre: con su sesión lo frena (`POST /cuenta/recuperacion-asistida/freno`). Cumplida la espera, el
   código sale al correo nuevo y se confirma como en el paso 4; en esa misma transacción el correo nuevo pasa a ser el de
   la cuenta y los teléfonos de antes dejan de ser conocidos. Después rige la espera para sacar plata. El recorrido es el
   mismo exista o no la cuenta: el pedido se guarda sin persona, el equipo no lo ve y vence solo a los siete días.
   Quien también perdió su aplicación de códigos lo declara al pedir; el equipo lo ve antes de firmar y, al completarse, la
   anterior deja de servir. El equipo ve además cuántas veces se frenó un pedido y si hay otro sin terminar. Uno solo por
   cuenta puede pasar la verificación: el segundo recibe `OTRO_PEDIDO_EN_CURSO` con cuál resolver, y el equipo puede
   rechazar uno aunque ya esté aprobado. Un freno solo dice que salió de una sesión de la cuenta: puede ser la
   dueña o quien tenga su teléfono. Por eso el primero cancela y el segundo no: el pedido pierde las firmas que tenía y
   pasa a dos personas que comprueban la identidad **en vivo** (lo exige la base). Desde ahí esa sesión no lo alcanza ni
   ve cómo sigue, y quien pidió ve que lo van a citar. Ese caso no vence solo: a los siete días se avisa, cada día, a
   quien supervisa. **Pedir una recuperación nunca retiene plata**: la salida se frena recién cuando una persona del
   equipo comprobó la identidad, se suelta apenas el pedido se cancela, se rechaza o termina, y suma como mucho siete días
   en noventa por cuenta. Ver, cargar y pagar la cuota propia siguen disponibles. Rechazar un pedido en vivo cierra los
   demás y también la vía sin sesión de esa cuenta, hasta que el equipo ve a la dueña y la reabre. Hay topes
   de pedidos por correo nuevo, por cuenta, por aparato y por origen, y de subidas de fotos por pedido. El correo que se reemplaza recibe un aviso. Las
   fotos se dan de baja a los 90 días de terminado el pedido (plazo a confirmar con Cumplimiento).
5. Tras recuperar, la cuenta entra en **ventana de enfriamiento**: durante las horas
   que fija [[politica_billetera]] no se puede retirar ni cambiar el instrumento de
   cobro. Recuperar el acceso y vaciar la billetera en el mismo minuto es el patrón
   de fraude más común, y esta ventana es lo que lo corta.
6. **Baja de cuenta.** Se crea [[solicitud_baja]] con `motivo` y `solicitada_en`. El
   sistema evalúa obligaciones abiertas y escribe `bloqueada_por_obligaciones`:
   - **sin obligaciones** → se fija `fecha_efectiva` y se encadena con
     [[CU-16 Cerrar billetera y devolver saldo]];
   - **con obligaciones** → se rechaza motivadamente, enumerando cuáles: grupos
     activos, deuda viva, retenciones o bloqueos (`R-BIL-13`).
7. La baja **no borra datos**: dispara la evaluación de retención y anonimización de
   [[CU-07 Ejercer derechos sobre datos personales]], que decide qué se conserva por
   obligación legal y qué se seudonimiza.

### 8 · Recuperación de un operador — nunca por autoservicio

El camino de los pasos 4 y 5 sirve para el titular de una billetera. Para quien tiene un
rol de ámbito `GLOBAL` no alcanza, y el motivo es de una línea: **quien tomó el canal de
recuperación es exactamente quien va a usarlo**. Tomar el correo de un analista de
cumplimiento no debería costar más que tomar el correo de un analista de cumplimiento.

El restablecimiento exige **tres cosas y las tres quedan escritas**:

| # | Qué | Dónde queda |
| :-: | --- | --- |
| 1 | Token de un solo uso al canal verificado | [[token_verificacion]] `proposito='RECUPERACION_CONTRASENA'` + [[intento_validacion_token]] |
| 2 | **Verificación asistida**: prueba de vida y documento, igual que el flujo 4b | [[bitacora_evento]] con el operador que la condujo |
| 3 | **Aprobación de otra identidad** con `SEGURIDAD_ACCESO_RESTABLECER` | [[bitacora_evento]] con aprobador, motivo y hora |

Y **en la misma transacción** en que se escribe el hash nuevo, `R-SEG-11` corta todo lo
que colgaba de la credencial vieja:

- **todas** las [[sesion]] quedan revocadas con motivo —sin la excepción «salvo la que hizo
  el cambio» del paso 2, porque el caso que importa es que quien la hizo sea el atacante—;
- todos los [[dispositivo]] pierden `es_confiable`;
- los [[token_verificacion]] de refresco emitidos se invalidan.

Recuperar la contraseña **no reactiva el segundo factor**: son dos secretos distintos y se
restablecen por caminos distintos. Un atacante que consiguió la contraseña sigue sin el
TOTP, y `R-SEG-10` le cierra la sesión antes de abrirla.

### 9 · Reenrolamiento del segundo factor — a cuatro ojos y con enfriamiento

Perder el teléfono no puede costar el mismo trámite que olvidar la clave, porque el factor
es justamente lo que quedó en pie cuando la contraseña cayó. Dar de baja un [[factor_mfa]]
de operador y enrolar otro exige:

1. **otra identidad** con `SEGURIDAD_FACTOR_REINSCRIBIR` —nunca el propio titular—;
2. **causal escrita** y verificación asistida;
3. **enfriamiento**: durante el plazo que fija la política, el operador entra y trabaja,
   pero **no ejecuta acciones con `permiso.requiere_mfa`** —autorizar, aprobar, ejecutar,
   reversar, publicar, enviar, cerrar, leer datos de terceros—. El plazo se **guarda al
   inicio**, no se recalcula al consultar (`plazos-habiles`).

Es la ventana de enfriamiento del paso 5, aplicada del lado que puede mover plata ajena.

### 10 · Primer acceso del operador — invitación de un solo uso (P-1)

Un operador **nunca recibe una clave provisional**: no existe. El alta (CU-08) deja su
[[credencial_acceso]] con un valor inutilizable y emite, en la misma transacción, una
invitación: [[token_verificacion]] `proposito='INVITACION_OPERADOR'`, `uso_unico`, de vigencia
corta, al **correo institucional**. El enlace lleva el token en el **fragmento** (`#`), que el
navegador no manda al servidor ni queda en los registros de acceso. De la base solo sale el
**hash con pepper**; el valor plano existe en el correo y en la memoria de quien lo abre.

1. `POST /cuenta/invitacion/consultar` valida el token **sin consumirlo** y devuelve el alcance.
2. `POST /cuenta/invitacion/factor` genera la semilla TOTP (cifrada en reposo) y la devuelve una sola vez.
3. `POST /cuenta/invitacion/completar` hace, **en una sola transacción**: política de clave, hash,
   confirmación del TOTP con un código real, `requiere_cambio=false`, token `CONSUMIDO`. Si cualquier
   paso falla, el token **no se consume** y la persona puede reintentar dentro de su vigencia y su
   tope de intentos. Sin factor confirmado no hay sesión (`R-SEG-10`), de modo que la invitación
   cierra GU-02: el operador ya puede entrar.

Reemitir la invitación invalida la anterior. Todo error de token responde `TOKEN_INVALIDO` sin
distinguir vencido, usado, falso o de otro propósito.

### 11 · Recuperación asistida a cuatro ojos (P-4, ADR-038 §4 y §5)

Recuperar la clave o reinscribir el factor de un operador es un **expediente** en
`solicitud_recuperacion_acceso`, no un enlace:

| Paso | Quién | Qué queda escrito |
| :-: | --- | --- |
| 1 · Pedido | El operador (sin sesión) o una persona de seguridad en su nombre | `estado=PENDIENTE`, `alcance` (`CLAVE` o `FACTOR`), motivo; respuesta idéntica exista o no el correo |
| 2 · Aprobación o rechazo | **Otra** identidad con `SEGURIDAD_ACCESO_RESTABLECER` | `decidida_por`, `decidida_en`, motivo y `enfriamiento_hasta` (`R-SEG-16`: la base rechaza la autoaprobación) |
| 3 · Enfriamiento | El sistema | Hasta `enfriamiento_hasta` no se emite nada; el plazo se guarda al aprobar, no se recalcula |
| 4 · Invitación | Trabajo programado | Token de un solo uso (`RECUPERACION_OPERADOR_CLAVE` o `REINSCRIPCION_FACTOR`) al correo institucional; `estado=EMITIDA` |
| 5 · Cumplimiento | El operador con el enlace | `CLAVE` cambia solo la clave; `FACTOR` exige la clave actual y reemplaza solo el TOTP; ambos cierran **todas** las sesiones y quitan la confianza de los dispositivos (`R-SEG-11`) |

Hay una sola solicitud viva por operador y alcance. Cada acto emite, por outbox y en la misma
transacción, el evento `identidad.usuario_interno_*` de la bitácora (con `actorId`, `actorRol`,
`origen`, `afectadoId` y `motivo`) y el pedido de aviso al afectado y al oficial de cumplimiento (P-5).

### 12 · Agregar o cambiar el correo desde el perfil

La persona (no el personal, CU-194) vuelve a escribir su clave y el correo nuevo
(`POST /usuarios/yo/correo/codigo`, 5 por día) y confirma el código que llega a ese correo
(`POST /usuarios/yo/correo/confirmacion`). Un correo de otra cuenta recibe la misma respuesta y nunca se
confirma. Libre o ajeno, se responde **antes** de enviar: la demora y los fallos del envío no se ven (la
persona vuelve a pedirlo). Al cambiar se cierran las demás sesiones, como al cambiar la clave (la actual
sigue), se anulan los códigos de recuperación vivos, queda el rastro de auditoría y, como en la
recuperación de clave (ADR-099), durante 24 horas no se firma ningún acto de dinero ni se enrola un
autenticador; la app lo dice antes de confirmar. El aviso sale siempre en la app y, si había un correo
confirmado, también a ese correo por la cola de envíos con sus reintentos
(`identidad.aviso_de_correo_cambiado`, con la casilla cifrada). Sin llaves de contacto no hay esa cola y
se manda un único correo desde identidad.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La clave nueva coincide con una del historial | Rechazo `CLAVE_REUTILIZADA`; el historial existe justamente para esto |
| 4a | Se piden muchos tokens de recuperación seguidos | Límite por ventana y espera creciente; se registra como [[intento_autenticacion]] fallido y puede abrir [[incidente_seguridad]] |
| 4b | El canal de recuperación ya no es del usuario | La recuperación no procede por autoservicio: pasa a verificación asistida con prueba de vida y documento, y queda en [[bitacora_evento]] |
| 5a | Intenta retirar durante el enfriamiento | Rechazo con el tiempo restante explicado; **no se ofrece atajo**, ni siquiera por soporte |
| 6a | Pide la baja con un grupo en curso | Rechazo con la lista de grupos y la fecha estimada de cierre de cada uno |
| 6b | Pide la baja con saldo a favor | La baja se acepta pero exige elegir destino del saldo antes de la fecha efectiva |
| — | Rotación obligatoria de clave de operador | El sistema fuerza el cambio al iniciar sesión y no deja operar hasta completarlo |
| — | Compromiso confirmado de la cuenta | Se fuerza el cambio, se cierran sesiones y dispositivos, y se abre [[incidente_seguridad]] ([[CU-55 Gestionar un incidente de seguridad]]) |
| 10a | La invitación está vencida, usada o la manipularon | Rechazo `TOKEN_INVALIDO`, el mismo mensaje en los tres casos |
| 10b | El código TOTP de la invitación no coincide | Rechazo `AP-CU04-04`; el token **no** se consume |
| 11a | Segundo pedido con uno vivo del mismo alcance | Misma respuesta neutra; no se crea otro |
| 11b | Decidir una solicitud que ya no está pendiente | Rechazo `SOLICITUD_NO_DECIDIBLE` |
| 8a | Un **operador** intenta recuperar por autoservicio | Rechazo `RECUPERACION_ASISTIDA_REQUERIDA`: el token solo habilita el trámite, no lo completa |
| 8b | La aprobación la intenta el propio titular | Rechazo `APROBACION_REQUERIDA`; la segregación no admite que nadie se restablezca a sí mismo (`R-SEG-07`, `R-SEG-11`) |
| 8c | El operador cambió su clave y quiere seguir en la sesión que la cambió | No se puede: `R-SEG-11` revoca **todas**. Vuelve a entrar con clave y TOTP |
| 9a | Reenrolamiento del factor sin segunda identidad | No procede; queda el pedido registrado con quién lo pidió |
| 9b | Operador en enfriamiento intenta autorizar un desembolso | Rechazo con el tiempo restante; **no hay atajo**, tampoco por el responsable de seguridad |

## Postcondiciones

- Toda clave que alguna vez rigió está en el historial: se puede probar que no se
  reutilizó, sin poder reconstruir ninguna.
- Ninguna baja deja obligaciones huérfanas ni destruye información con retención
  legal vigente.
- Ningún restablecimiento de operador ocurre sin una segunda persona registrada, y
  ninguno deja viva una sesión, un dispositivo confiable ni un refresco de la credencial
  anterior.

## Contrato · `openapi/identidad.yaml`

```ts
export const EntradaCambioCU09 = z.object({
  claveActual: z.string().min(8).max(128),
  claveNueva:  z.string().min(10).max(128),
}).strict()

export const EntradaRecuperacionCU09 = z.object({
  canal:  z.enum(['SMS', 'CORREO']),
  token:  z.string().length(6),
  claveNueva: z.string().min(10).max(128),
}).strict()

// El operador no completa su recuperación con el token: lo abre. La cierra otra
// identidad con SEGURIDAD_ACCESO_RESTABLECER, y el caso de verificación asistida
// que la respalda queda referenciado.
export const EntradaRecuperacionOperadorCU09 = z.object({
  token:              z.string().length(8),
  claveNueva:         z.string().min(12).max(128),
  verificacionAsistidaId: z.string().uuid(),
}).strict()

export const EntradaAprobacionRestablecimientoCU09 = z.object({
  solicitudId: z.string().uuid(),
  motivo:      z.string().min(10).max(160),
}).strict()

export const EntradaBajaCU09 = z.object({
  motivo:  z.string().min(5).max(160),
  destinoSaldo: z.object({
    tipo: z.enum(['CUENTA_BANCARIA', 'PUNTO_ATENCION']),
    referenciaId: z.string().uuid(),
  }).nullable(),
}).strict()

export const SalidaCU09 = z.object({
  sesionesCerradas:  z.number().int(),
  enfriamientoHasta: z.string().datetime().nullable(),
  solicitudBajaId:   z.string().uuid().nullable(),
  bloqueadaPorObligaciones: z.boolean(),
  obligacionesAbiertas: z.array(z.object({
    tipo: z.string(), referenciaId: z.string().uuid(), detalle: z.string(),
  })),
}).strict()

export const ErroresCU09 = {
  CREDENCIAL_INVALIDA:   'AP-CU09-01',
  CLAVE_DEBIL:           'AP-CU09-02',
  CLAVE_REUTILIZADA:     'AP-CU09-03',
  TOKEN_INVALIDO:        'AP-CU09-04',
  DEMASIADOS_INTENTOS:   'AP-CU09-05',
  BAJA_CON_OBLIGACIONES: 'AP-CU09-06',
  SALDO_SIN_DESTINO:     'AP-CU09-07',
  RECUPERACION_ASISTIDA_REQUERIDA: 'AP-CU09-08',
  APROBACION_REQUERIDA:            'AP-CU09-09',
  FACTOR_EN_ENFRIAMIENTO:          'AP-CU09-10',
  SOLICITUD_NO_ENCONTRADA:         'AP-CU09-11',
  SOLICITUD_NO_DECIDIBLE:          'AP-CU09-12',
  RECUPERACIONES_ENCADENADAS:      'AP-CU09-13',
  CUENTA_EN_ESPERA:                'AP-CU09-14',
  PEDIDO_DE_RECUPERACION_INVALIDO: 'AP-CU09-15',
  FOTOS_INCOMPLETAS:               'AP-CU09-16',
  VERIFICO_Y_APRUEBA_LA_MISMA_PERSONA: 'AP-CU09-17',
  CORREO_DE_OTRA_CUENTA:           'AP-CU09-18',
  OTRO_PEDIDO_EN_CURSO:            'AP-CU09-19',
  FALTA_COMPROBACION_EN_VIVO:      'AP-CU09-20',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CREDENCIAL_INVALIDA` | La clave actual no coincide; el mensaje **no distingue** si el usuario existe |
| `CLAVE_DEBIL` | No cumple la política de complejidad o deriva de datos del titular |
| `CLAVE_REUTILIZADA` | Es la vigente, o coincide con alguna de [[historial_credencial]] dentro de la ventana |
| `TOKEN_INVALIDO` | Vencido, ya usado o de otro canal |
| `DEMASIADOS_INTENTOS` | Se agotaron los intentos de la ventana; se responde con el tiempo de espera. Al cambiar la clave propia viaja como `AP-CU04-05`, el mismo del ingreso, con `detalle.desde` |
| `BAJA_CON_OBLIGACIONES` | Hay grupos activos, deuda, retenciones o bloqueos (`R-BIL-13`) |
| `SALDO_SIN_DESTINO` | Pide la baja con saldo a favor y no indicó a dónde va |
| `RECUPERACION_ASISTIDA_REQUERIDA` | Un operador intentó completar la recuperación por autoservicio |
| `APROBACION_REQUERIDA` | Falta la aprobación de otra identidad con `SEGURIDAD_ACCESO_RESTABLECER`, o la intentó el titular |
| `SOLICITUD_NO_ENCONTRADA` | La solicitud de recuperación no existe |
| `SOLICITUD_NO_DECIDIBLE` | La solicitud ya fue decidida, emitida o venció |
| `RECUPERACIONES_ENCADENADAS` | Se pide restablecer clave y autenticador con menos de 72 horas de diferencia (CU-196) |
| `CUENTA_EN_ESPERA` | La persona recuperó su clave hace menos del plazo y quiere firmar un acto suyo con segundo factor (retirar, transferir, pagar un QR, comprar, cambiar la cuenta de cobro), o enrolar o rotar el autenticador. Pagar la cuota propia sigue disponible; `detalle.habilitadoDesde` dice desde cuándo |
| `PEDIDO_DE_RECUPERACION_INVALIDO` | La credencial no es de ese pedido, el pedido no existe, o el paso no corresponde (falta una firma, no terminó la espera o la dueña lo frenó). Un solo texto para todo |
| `FOTOS_INCOMPLETAS` | Se manda a revisión sin el documento por los dos lados y la cara |
| `VERIFICO_Y_APRUEBA_LA_MISMA_PERSONA` | Quien verificó la identidad intenta aprobar el mismo pedido |
| `CORREO_DE_OTRA_CUENTA` | El correo nuevo ya es de otra cuenta; se pide con otro |
| `OTRO_PEDIDO_EN_CURSO` | Otro pedido por la misma cuenta ya pasó la verificación; `detalle.pedidoEnCurso` dice cuál resolver primero |
| `FALTA_COMPROBACION_EN_VIVO` | El pedido se frenó dos veces y quien firma no declaró haber visto a la persona en vivo |
| `FACTOR_EN_ENFRIAMIENTO` | El operador reenroló su factor y la acción exige `requiere_mfa`; se responde con el tiempo restante |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `evaluarPoliticaDeClave(clave, datosTitular)` | Complejidad y derivación de datos personales; puro |
| Átomo | `calcularEnfriamiento(politica, ahora)` | Devuelve hasta cuándo se restringe; puro |
| Molécula | `CredencialRepositorio` | Hash con Argon2id, historial y comparación |
| Molécula | `TokenRecuperacionRepositorio` | Emisión, validación e intentos |
| Molécula | `EvaluadorDeObligaciones` | Enumera lo que impide la baja, con detalle legible |
| Átomo | `esOperador(rolesVigentes)` | El mismo de CU-04: ámbito `GLOBAL` vigente; puro |
| Molécula | `AprobacionRestablecimiento` | Verifica permiso, identidad distinta y deja el rastro |
| Organismo | `CU09RestablecerOperador` | Transacción: hash nuevo, corte de sesiones (`R-SEG-11`) y bitácora |
| Organismo | `CU09CambiarCredencial` · `CU09SolicitarBaja` | Transacción: escribe, cierra sesiones, bitácora y evento |
| Página | `POST /cuenta/clave` · `POST /cuenta/recuperacion` · `POST /cuenta/baja` · `POST /cuenta/recuperacion/operador` · `POST /cuenta/recuperacion/{id}/aprobacion` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `credencial.cambiada` | Aviso por todos los canales verificados | Sesión del titular |
| `credencial.recuperada` | Ventana de enfriamiento y aviso reforzado | — |
| `baja.solicitada` | Evaluación de retención y encadenamiento con el cierre de billetera | Sesión del titular |
| — | Trabajo diario que ejecuta las bajas con `fecha_efectiva` cumplida | — |

## Interfaz

- **App:** *Cuenta → Seguridad*: cambio de clave con medidor de fortaleza,
  recuperación por el canal verificado y, al fondo y sin ocultarla, la opción de dar
  de baja con la lista de lo que falta resolver.
- **Backoffice:** `acceso/recuperacion` para el operador que perdió la clave, y la
  bandeja de **recuperaciones asistidas** donde otra identidad aprueba o rechaza
  ([[Flujo de pantallas · backoffice administrador]] §2.0); tablero de bajas pendientes
  con su bloqueo.

## Restricciones aplicables

`R-SEG-02` · `R-SEG-03` · `R-SEG-07` · `R-SEG-10` · `R-SEG-11` · `R-SEG-16` · `R-SEG-30` · `R-BIL-13` · `R-AUD-01` · `R-AUD-04` · `R-CON-05`

## Evidencia que deja

[[credencial_acceso]] · [[historial_credencial]] · [[solicitud_baja]] ·
[[token_verificacion]] · [[intento_validacion_token]] · [[intento_autenticacion]] ·
[[sesion]] · [[bitacora_evento]] · `evento_dominio`

## Criterios de aceptación

```gherkin
Dado un usuario con dos sesiones abiertas
Cuando cambia su clave desde una de ellas
Entonces la otra sesión deja de ser válida
Y existe una fila en historial_credencial con la clave anterior

Dado un usuario que intenta poner una clave que ya usó
Cuando la envía
Entonces se rechaza con CLAVE_REUTILIZADA

Dado un usuario que recuperó su clave hace una hora
Cuando intenta retirar saldo
Entonces se rechaza indicando el tiempo restante del enfriamiento

Dado un usuario con un grupo activo
Cuando solicita la baja
Entonces la solicitud_baja queda con bloqueada_por_obligaciones en true
Y la respuesta enumera el grupo que lo impide

Dado un operador con rol de ámbito GLOBAL vigente
Cuando valida el token de recuperación y envía la clave nueva sin aprobación de otro
Entonces se rechaza con APROBACION_REQUERIDA
Y su credencial no cambió

Dado un operador con dos sesiones abiertas y su dispositivo marcado confiable
Cuando su credencial se restablece
Entonces ninguna sesion queda sin revocar
Y ningún dispositivo suyo queda con es_confiable en true
Y el motivo de revocación cita R-SEG-11

Dado un participante con dos sesiones abiertas
Cuando cambia su clave desde una de ellas
Entonces esa sesión sigue viva
Y el corte total de R-SEG-11 no se le aplica

Dado un operador que reenroló su segundo factor hace una hora
Cuando intenta autorizar un desembolso
Entonces se rechaza con FACTOR_EN_ENFRIAMIENTO indicando el tiempo restante

Dado un operador recién dado de alta con una invitación vigente
Cuando abre el enlace, elige una clave válida y confirma su TOTP
Entonces su credencial queda con la clave elegida y requiere_cambio en false
Y el token queda CONSUMIDO y no sirve una segunda vez

Dado una invitación vencida, usada o de otro propósito
Cuando se intenta consultar o completar
Entonces se rechaza con TOKEN_INVALIDO, con el mismo mensaje en los tres casos

Dado un operador que pidió recuperar su clave
Cuando él mismo intenta aprobar la solicitud
Entonces se rechaza con APROBACION_REQUERIDA
Y la base lo rechaza aunque se evite la aplicación (R-SEG-16)

Dado una solicitud aprobada con enfriamiento vigente
Cuando corre el trabajo de emisión
Entonces no se emite ninguna invitación
Y pasado el enfriamiento se emite una sola, aunque el trabajo corra dos veces

Dado un operador con una invitación de reinscripción del factor
Cuando la completa con su clave actual y un código del TOTP nuevo
Entonces el factor anterior queda inactivo y el nuevo confirmado
Y todas sus sesiones quedan revocadas

Dado un operador con la marca de cambio de clave pendiente
Cuando cambia su clave con la actual correcta
Entonces la marca queda en falso y la clave nueva rige
Y todas sus sesiones, incluida la actual, quedan cerradas

Dado un operador recien dado de alta sin credencial
Cuando abre su invitacion, elige su clave y confirma el TOTP
Entonces nace su credencial
Y el enlace queda usado

Dado un operador sin credencial
Cuando abre su invitacion con una clave debil
Entonces no se consume el enlace ni se crea credencial

Dado un enlace vencido, falso o de otro proposito
Cuando se intenta completar el primer acceso
Entonces no se crea credencial y se responde lo mismo

Dada una persona con dos sesiones abiertas y el código que llegó a su correo
Cuando lo presenta con una clave nueva
Entonces entra solo con la clave nueva
Y todas sus sesiones quedan cerradas
Y queda el rastro y el pedido de aviso, uno solo de cada uno

Dada una persona frenada por intentos fallidos
Cuando recupera su clave
Entonces entra en el momento con la nueva
Y los errores anteriores dejan de contar

Dada una persona para la que alguien pidió un código que nadie usó
Cuando quiere retirar
Entonces no hay ninguna espera

Dada una persona que perdió el teléfono y el correo
Cuando confirma un correo nuevo, manda sus fotos, una persona verifica, otra aprueba y pasa la espera
Entonces elige su clave con el código del correo nuevo
Y ese correo queda como el de su cuenta

Dada una cuenta que no existe
Cuando alguien pide recuperarla y manda las fotos
Entonces ve lo mismo que con una que existe
Y el equipo no recibe nada

Dada la persona del equipo que verificó la identidad
Cuando intenta aprobar el mismo pedido
Entonces se rechaza con VERIFICO_Y_APRUEBA_LA_MISMA_PERSONA
Y la base también lo rechaza

Dada una dueña que recibió el aviso de una recuperación que no pidió
Cuando la frena desde su cuenta
Entonces el código ya emitido no sirve
Y su clave y su correo no cambian

Dada una persona con su correo confirmado que olvidó la clave
Cuando pide el código con su celular
Entonces le llega un código de ocho dígitos a ese correo
Y en la base solo queda su hash

Dada una persona que se acuerda de su correo y no de su celular
Cuando pide el código con el correo, sin importar mayúsculas
Entonces le llega igual

Dado un celular o un correo sin cuenta, sin correo confirmado, de personal interno, dado de baja o con otro freno
Cuando alguien pide el código
Entonces la respuesta es la misma que para una cuenta que sí puede
Y no sale ningún correo

Dada una persona que ya usaba su cuenta en su teléfono
Cuando otros piden códigos para ella desde teléfonos donde nunca ingresó
Entonces no sale ningún correo
Y ella pide el suyo y le sirve

Dada una cuenta del personal
Cuando alguien pide recuperarla con ayuda
Entonces ve lo mismo que con una inexistente
Y el equipo no recibe nada

Dada una cuenta sin correo
Cuando lo confirma con su codigo
Entonces queda y se audita

Dada una cuenta con correo
Cuando lo cambia
Entonces queda pedido el aviso al correo de antes

Dadas dos sesiones abiertas
Cuando cambia el correo desde una
Entonces la otra queda cerrada

Dado un envio lento o que falla
Cuando pide el codigo
Entonces responde sin esperarlo ni fallar

Dada una clave equivocada
Cuando pide el codigo
Entonces no sale nada y al insistir espera

Dado un correo de otra cuenta
Cuando lo pide
Entonces recibe lo mismo y nunca lo confirma

Dado un codigo de otra cuenta o del alta
Cuando se usa en el perfil
Entonces no sirve

Dado el tope diario por persona
Cuando pide uno mas
Entonces se rechaza aunque sea otro correo

Dada una cuenta suspendida
Cuando pide el codigo
Entonces no puede cambiar el correo
```

## Ver también

[[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-07 Ejercer derechos sobre datos personales]] · [[CU-08 Asignar y revocar roles de operador]] · [[CU-16 Cerrar billetera y devolver saldo]] · [[CU-55 Gestionar un incidente de seguridad]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · `solicitud_recuperacion_acceso` · [[Seguridad]] · [[CU-194 Activar el primer autenticador desde el ingreso]] · [[CU-195 Usar y regenerar códigos de respaldo]] · [[CU-196 Recuperar el autenticador sin abrir un atajo]]
