---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-04
criticidad: alta
actores: [Usuario, Sistema]
normas: [ASFI Seguridad de la Información, ISO/IEC 27001 A.5.15-A.5.18, ISO/IEC 27001 A.8.2, ISO/IEC 27001 A.8.5]
---

# CU-04 — Autenticar con MFA y registrar dispositivo

> **Objetivo.** Que cada acceso y cada operación sensible quede atada a una
> persona, un dispositivo y un factor, de forma que "yo no hice esa operación"
> tenga respuesta.

## Actores y disparador

- **Actor principal:** usuario.
- **Disparadores:** inicio de sesión; operación que supera
  `politica_billetera.requiere_mfa_desde`; alta de instrumento de fondeo; cambio
  de credencial.

## Precondiciones

1. El usuario existe y no tiene [[bloqueo_cuenta]] vigente.
2. **Si el usuario tiene un rol operativo vigente** —cualquier [[asignacion_rol]] sin
   revocar sobre un [[rol]] de ámbito `GLOBAL`— tiene además un [[factor_mfa]] de tipo
   `TOTP` **activo y confirmado**. Sin eso no hay sesión posible: lo impide `R-SEG-10`,
   no el código ([[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]).

## Flujo principal

1. Se registra el intento en [[intento_autenticacion]] **antes** de conocer el
   resultado (así los fallidos también quedan).
2. Se valida la credencial contra [[credencial_acceso]] (hash con *pepper*, nunca
   la contraseña en claro).
3. Se identifica el [[dispositivo]] por huella; si es nuevo, se marca
   `es_confiable=false`. **Al participante no se le exige factor adicional para
   iniciar sesión**, ni en un teléfono nuevo (decisión de Pablo, 2026-10-17): la
   fricción va donde se mueve plata, en el step-up de cada operación con
   `permiso.requiere_mfa` (retiro, cambio de cuenta), no en la puerta de entrada.
   **El dispositivo de confianza no exime al operador**: para quien tiene rol de ámbito
   `GLOBAL` el segundo factor se exige en **todo** acceso, en su equipo de siempre y en
   cualquier otro. Lo que para el participante es una comodidad razonable —arriesga lo
   suyo— para el operador convierte el robo del equipo en el robo del rol.
4. Se emite un desafío al [[factor_mfa]] activo; el código viaja como
   [[token_verificacion]] regido por su [[politica_token]] (vigencia, intentos
   máximos, longitud). Cada validación fallida se registra en
   [[intento_validacion_token]].
5. Verificado el factor, se abre [[sesion]] con IP, agente y expiración.
6. Para operaciones sensibles se repite el desafío y se guarda la referencia del
   factor usado en la operación (por ejemplo `orden_retiro.mfa_verificado`). «Sensible»
   no es criterio de quien programa: es `permiso.requiere_mfa`, y `R-SEG-12` garantiza
   que esté puesto en toda acción de decisión irreversible (`AUTORIZAR`, `APROBAR`,
   `EJECUTAR`, `REVERSAR`, `PUBLICAR`, `ENVIAR`, `CERRAR`) y en la lectura de datos de
   terceros (`LEER_TERCEROS`).
7. **Cierre del lado del servidor.** Cerrar sesión revoca [[sesion]] y su familia de
   refresco; no alcanza con borrar el token del cliente. En el backoffice, además, la
   sesión caduca por **inactividad**: una pantalla abierta en un escritorio compartido no
   es una sesión viva.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | **Persona**: varias claves equivocadas | Nadie bloquea su cuenta. Tras 5 fallos seguidos desde un mismo lugar, ese lugar espera 1 minuto, y el doble con cada fallo más, hasta 1 hora. El lugar es su teléfono, si ya entró en él; si no, el teléfono ajeno o su red. Un teléfono conocido no paga por los fallos ajenos |
| 2b | **Persona**: 20 fallos en 24 horas sumando los teléfonos no conocidos | Desde un teléfono no conocido hace falta además un código (su autenticador o el correo confirmado). Se pide siempre, esté bien o mal la clave, y el código sale solo si estaba bien. Quien no tiene ninguno de los dos entra desde un teléfono conocido, recupera la clave o espera |
| 2c | Los dos anteriores | La dueña recibe un aviso al empezar y otro al llegar al techo. Ninguna respuesta dice si la cuenta existe ni si está en espera: una cuenta inexistente recorre el mismo camino. Pasado el techo, además, tardan lo mismo. Recuperar la clave pone la cuenta en cero |
| 2d | El mismo origen junta 100 fallos en una hora, contra cualquier cuenta | Desde un teléfono no conocido no se mira la clave hasta que los fallos salen de la ventana. La respuesta es la de siempre |
| 2d | **Personal interno**: N intentos fallidos consecutivos | Se crea [[bloqueo_cuenta]] con motivo y vencimiento |
| 4a | Fuerza bruta sobre el token | La política corta por `intentos_maximos`; se emite alerta de seguridad |
| 3a | Dispositivo nuevo + retiro inmediato | [[evaluacion_antifraude]] eleva el puntaje y puede exigir revisión manual (`R-BIL-09`) |
| 5a | Sesión expirada o revocada | Toda operación en curso se rechaza; no hay continuidad silenciosa |
| 3b | **Operador** en un dispositivo ya marcado confiable | Se le exige el factor igual; `es_confiable` no habilita ningún atajo (`R-SEG-10`) |
| 4c | **Operador sin TOTP enrolado** | No entra. Si nunca tuvo uno, lo activa desde el ingreso con un código a su correo ([[CU-194 Activar el primer autenticador desde el ingreso]]); si no, `FACTOR_NO_ENROLADO`. También se lo deriva a la **invitación de un solo uso** que recibió en su correo institucional al darse de alta, donde elige su clave y enrola su TOTP sin necesitar una sesión previa ([[CU-09 Cambiar credenciales y solicitar la baja]] §10); si perdió el teléfono, pide la reinscripción del factor, que otra persona de seguridad aprueba (§11). Una asignación de rol sin factor deja al operador afuera, y eso es lo correcto |
| 4d | Alguien intenta enrolar `SMS` o `WHATSAPP` como factor de un operador | Rechazo `FACTOR_NO_ADMISIBLE`: canales apagados ([[ADR-035 Canales por defecto]]) y expuestos al intercambio de SIM (`R-SEG-10`) |
| 1b | **Cuenta de servicio** (CU-136) vencida o revocada, con la clave correcta | No entra: `AP-CU04-02` y el intento queda con motivo `CUENTA_DE_SERVICIO_NO_VIGENTE`; quien no es cuenta de servicio no se ve afectado |
| 6c | Se pide un código por correo para otra operación mientras hay uno vivo | Cada código confirma solo aquello para lo que se pidió, y el de entrar es aparte. Si es la misma operación, sirve el que ya llegó. Si es otra, sale uno nuevo que reemplaza al anterior; si pasó menos de un minuto o se llegó al tope, no sale y se dice desde cuándo pedirlo (`AP-CU04-17`), y el anterior sigue sirviendo para la suya. El minuto de entrar y el de confirmar van aparte: haber entrado recién no demora una confirmación |
| 6d | El código se pidió en una sesión y se escribe en otra | No sirve: «Ese código ya no sirve. Pedí uno nuevo» (`AP-CU04-04`). Renovar la sesión no la cambia; volver a ingresar, sí |
| 6b | Acción con `permiso.requiere_mfa` sin desafío vigente | Se pide reautenticación por paso; la vigencia del desafío es corta y está atada a la operación, no a la sesión |

**Sin otro canal (ADR-100).** La persona sin autenticador ni correo, pasado el techo de fallos ajenos,
recibe el código en el celular que confirmó por WhatsApp. Pide la clave y además el código; la
respuesta no dice si la clave era buena. No aplica al personal ni a movimientos de dinero.

## Postcondiciones

- Toda operación sensible tiene sesión, dispositivo y factor identificables.
- Los intentos fallidos son analizables sin depender de logs de aplicación.
- **Ninguna sesión de operador existe sin dos factores.** No es una promesa del guard:
  es una fila que la base no deja insertar.

## Contrato · `openapi/identidad.yaml`

```ts
export const EntradaCU04 = z.object({
  telefonoE164: z.string(),
  credencial:   z.string().min(8).optional(),
  huellaDispositivo: z.string().max(128),
  factor:       z.object({ tipo: z.enum(['OTP','BIOMETRIA','TOTP']), valor: z.string() }).optional(),
}).strict()

export const SalidaCU04 = z.object({
  sesionId:   z.string().uuid(),
  expiraEn:   z.string().datetime(),
  requiereFactorAdicional: z.boolean(),
  dispositivoConfiable:    z.boolean(),
}).strict()

export const ErroresCU04 = {
  CREDENCIAL_INVALIDA: 'AP-CU04-01',
  CUENTA_BLOQUEADA: 'AP-CU04-02',
  FACTOR_REQUERIDO: 'AP-CU04-03',
  TOKEN_VENCIDO: 'AP-CU04-04',
  DEMASIADOS_INTENTOS: 'AP-CU04-05',
  FACTOR_NO_ENROLADO: 'AP-CU04-06',
  FACTOR_NO_ADMISIBLE: 'AP-CU04-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CREDENCIAL_INVALIDA` | Usuario o credencial no coinciden |
| `CUENTA_BLOQUEADA` | Personal interno con bloqueo vigente por intentos fallidos. A una persona se le dice solo si su clave está bien y la cuenta está frenada por otro motivo o no habilitada |
| `FACTOR_REQUERIDO` | Dispositivo nuevo u operación sensible, o el paso de más de §2b |
| `TOKEN_VENCIDO` | El código expiró según su política |
| `DEMASIADOS_INTENTOS` | Se agotaron los intentos del token |
| `FACTOR_NO_ENROLADO` | El usuario tiene rol operativo y no tiene TOTP confirmado (`R-SEG-10`) |
| `FACTOR_NO_ADMISIBLE` | Se intentó usar `SMS` o `WHATSAPP` como factor de un operador (`R-SEG-10`) |
| `ATADURA_INVALIDA` (`AP-CU04-12`) | Step-up v2: la firma de operador pide atadura a medias, un acto de otra audiencia, un propósito que no es `ADMIN`, o un recurso, monto o moneda mal formados (`step-up-jwt.md §v2`) |
| `ENROLAMIENTO_REQUERIDO` (`AP-CU04-14`) | Operador sin autenticador, clave correcta: el código para activarlo ya salió a su correo (CU-194) |
| `CORREO_NO_ENVIADO` (`AP-CU04-15`) | El proveedor no aceptó el correo con el código; no cuenta para el bloqueo |
| `SIN_TURNO_DE_CALCULO` (`AP-CU04-16`, `503`) | Hay más ingresos a la vez de los que el servicio puede calcular: pide probar de nuevo en unos segundos. No se miró la clave: no cuenta como intento ni bloquea. Las cuentas de servicio tienen turnos reservados |
| `SIN_CODIGO_POR_AHORA` (`AP-CU04-17`) | El código por correo para confirmar un acto no salió: pasó menos de un minuto del anterior, o la persona o esa parte de los correos llegó a su tope de 24 horas. No se hizo nada; dice desde cuándo pedir otro. Con autenticador no pasa. El correo dice qué acto se está por confirmar, sin cuenta, destino ni importe |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `evaluarRiesgoDeAcceso` | Combina dispositivo, geo e historial; puro |
| Átomo | `politicaDeToken` | Vigencia, longitud e intentos según propósito |
| Átomo | `esOperador(rolesVigentes)` | Verdadero si alguno es de ámbito `GLOBAL`; puro, sin consultar nada |
| Átomo | `exigeSegundoFactor(perfil, dispositivo, permiso)` | Para operador devuelve siempre `true`; puro |
| Molécula | `CredencialRepositorio` | Hash con pepper, nunca la credencial en claro |
| Molécula | `SesionRepositorio` | Alta y revocación de sesiones |
| Molécula | `TokenAdaptador` | Emisión y validación del segundo factor |
| Organismo | `CU04Autenticar` | Registra el intento, valida y abre sesión en una transacción |
| Página | `POST /sesiones` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `sesion.iniciada` | Registro de dispositivo y notificación si es nuevo | Ninguno: ruta pública |
| `acceso.bloqueado` | Bloqueo de cuenta del personal interno | — |
| `identidad.aviso_de_acceso_solicitado` (`INTENTOS_DE_INGRESO`) | Aviso a la dueña por bandeja, teléfono y correo | — |

## Interfaz

- **App:** Ingreso con teléfono **o correo** y contraseña; sin segundo factor al entrar. Las operaciones sensibles lo piden en su paso (step-up).
- **Backoffice:** ingreso en dos pasos —credencial y TOTP— en `acceso/ingreso` y
  `acceso/desafio` ([[Flujo de pantallas · backoffice administrador]] §2.0), sin atajo
  biométrico y sin «recordar este equipo». Y la auditoría de accesos por usuario, con
  dispositivos e IP.

## Restricciones aplicables

`R-SEG-01` · `R-SEG-02` · `R-SEG-03` · `R-SEG-09` · `R-SEG-10` · `R-SEG-12` ·
`R-BIL-09` · `R-AUD-02` · `R-AUD-09`

## Evidencia que deja

[[intento_autenticacion]] · [[sesion]] · [[dispositivo]] · [[factor_mfa]] ·
[[token_verificacion]] · [[intento_validacion_token]] · [[bitacora_evento]] ·
[[evidencia_mfa_consumida]]

## Criterios de aceptación

```gherkin
Dado una cuenta pendiente de aprobacion manual
Cuando inicia sesion con credenciales correctas
Entonces inicia sesion y su estado sigue pendiente

Dada una cuenta sin documento
Cuando inicia sesion con credenciales correctas
Entonces inicia sesion y sigue INCOMPLETO_KYC

Dado un participante activo sin factor
Cuando inicia sesion desde un teléfono nuevo
Entonces obtiene su sesión sin que se le pida código

Dado un participante con MFA activo
Cuando inicia sesión desde un teléfono nuevo
Entonces obtiene su sesión sin que se le pida código
Y queda registrado el dispositivo con es_confiable = false

Dado un participante con MFA activo
Cuando la operación exige MFA (requiere_mfa)
Entonces se le sigue pidiendo el factor y no se crea sesión

Dado un usuario con correo en su cuenta
Cuando inicia sesión con ese correo en otras mayúsculas y su contraseña
Entonces entra igual que con su teléfono

Dado un correo que no es de ninguna cuenta, o que dos cuentas comparten salvo mayúsculas
Cuando se intenta entrar con él
Entonces se responde AP-CU04-01, igual que una contraseña mala

Dado un retiro que supera el umbral de MFA
Cuando el usuario no completa el desafío
Entonces la orden_retiro no se crea

Dado un step-up emitido por una replica
Cuando el codigo se verifica en otra
Entonces se acepta, y el titular recibio el codigo por el canal

Dado un retiro de 10.00 BOB con step-up ligado
Cuando se verifica en otra replica
Entonces la evidencia lleva la huella de ESE retiro

Dado un operador con cinco intentos fallidos consecutivos
Cuando ocurre el sexto
Entonces existe un bloqueo_cuenta vigente para ese usuario

Dado un tercero que prueba 200 claves desde 200 redes
Cuando la dueña entra desde su teléfono
Entonces entra siempre, y nadie bloquea su cuenta

Dada una dueña que se equivoca cinco veces en su teléfono
Cuando prueba de nuevo
Entonces espera un minuto, sin que se lo confirmemos a nadie, y entra

Dada una cuenta que existe y otra que no
Cuando se prueban igual, desde uno o muchos lugares
Entonces se responde lo mismo en cada intento

Dado el techo alcanzado
Cuando la dueña entra desde un teléfono nuevo con su clave y su código
Entonces entra, y ese teléfono ya es conocido

Dado un operador con rol de ámbito GLOBAL vigente y su dispositivo marcado confiable
Cuando inicia sesión
Entonces se le exige el segundo factor igual
Y no existe camino que lo omita

Dado un operador cuyo factor TOTP está desactivado
Cuando se intenta abrir su sesion
Entonces la transacción falla por R-SEG-10
Y la respuesta es FACTOR_NO_ENROLADO

Dado un operador
Cuando se intenta enrolarle un factor de tipo SMS
Entonces la transacción falla por R-SEG-10
Y para un participante el mismo factor SMS se acepta

Dado un permiso cuya acción es APROBAR
Cuando se lo intenta crear con requiere_mfa en false
Entonces la restricción ck_permiso_decision_exige_mfa lo rechaza

Dado un operador que ya entró cinco veces con su segundo factor
Cuando se equivoca una vez de contraseña
Entonces se le dice que no coincide y NO queda bloqueado

Dado cuatro fallos, un ingreso correcto y otro fallo
Cuando se cuenta para bloquear
Entonces solo cuenta lo posterior al ingreso correcto

Dado un refresh vivo
Cuando se usa
Entonces entrega otro de la misma familia y el usado queda consumido

Dado un refresh ya rotado hace rato
Cuando alguien lo reusa
Entonces se revoca la familia y la sesion, y el refresh nuevo tampoco sirve

Dado dos usos casi simultaneos del mismo refresh (dos pestanas)
Entonces el segundo se rechaza SIN revocar la sesion

Dado una renovacion sin cookie o con un valor que no es un refresh emitido
Entonces se rechaza

Dado un refresh vencido
Entonces se rechaza

Dado el limite absoluto de ocho horas
Cuando una sesion expirada renueva su refresh
Entonces se rechaza

Dado una sesion con refresh vivo
Cuando otro titular intenta cerrarla y luego su dueno la cierra
Entonces se revoca la familia y se invalida el refresh siguiente

Dado una sesion revocada (p. ej. cambio de credencial)
Entonces su refresh ya no renueva

Dado un refresh emitido
Entonces en la base solo queda su SHA-256 y nunca el valor en claro

Dado un participante sin factor y con el correo confirmado en el alta
Cuando hace una operacion que exige MFA
Entonces se le pide el codigo y le llega por correo
Y con ese codigo abre la sesion

Dado un participante sin factor que recibio el codigo por correo
Cuando escribe un codigo que no es el enviado
Entonces se rechaza con AP-CU04-04 y no abre sesion

Dado un participante cuyo correo actual NO es el que confirmo en el alta
Cuando hace una operacion que exige MFA
Entonces no se manda ningun correo

Dado un participante con TOTP enrolado y correo confirmado
Cuando hace una operacion que exige MFA
Entonces se le pide su factor enrolado y no se envia correo

Dado un operador sin factor y con correo confirmado
Cuando entra
Entonces el codigo del correo solo le sirve para activar su autenticador (AP-CU04-14) y no se abre sesion (R-SEG-10)

Dado el interruptor ENCENDIDO y un operador con correo verificado y sin TOTP
Cuando ingresa
Entonces recibe AP-CU04-10, le llega el codigo por correo y con ese codigo abre sesion

Dado el interruptor ENCENDIDO y un operador con correo verificado y sin TOTP
Cuando abre un step-up de operador (ADMIN)
Entonces el desafio es CORREO, le llega el codigo y la evidencia se emite

Dado el interruptor ENCENDIDO y un operador que YA tiene TOTP
Cuando ingresa
Entonces sigue el TOTP (AP-CU04-03) y no se manda ningun correo

Dado el interruptor ENCENDIDO y un operador SIN correo verificado ni TOTP
Cuando ingresa
Entonces AP-CU04-06 y no se manda correo

Dado un PARTICIPANTE con correo verificado y el interruptor encendido
Cuando ingresa
Entonces nada cambia para el: AP-CU04-10

Dado el interruptor APAGADO (como en produccion) y un operador con correo verificado y sin TOTP
Cuando ingresa
Entonces solo puede activar su autenticador (AP-CU04-14) y no se abre sesion

Dado el interruptor APAGADO
Cuando un operador sin TOTP abre un step-up
Entonces AP-CU04-06 (tenes que enrolar tu segundo factor)

Dado el interruptor ENCENDIDO y el codigo del correo
Cuando el operador escribe otro codigo
Entonces AP-CU04-04 y no abre sesion

Dado el interruptor por omision
Cuando se pregunta si un operador admite el factor CORREO
Entonces solo lo admite si esta ENCENDIDO y nunca admite SMS

Dado un operador con correo verificado y sin TOTP
Cuando se intenta abrir su sesion SIN la declaracion de TEST (produccion)
Entonces la BASE la rechaza con R-SEG-10

Dado un usuario que enroló y confirmó su TOTP y después recibió un rol de operador
Cuando inicia sesión con 000000, con el código vigente y con ese mismo código otra vez
Entonces solo entra con el código vigente la primera vez
Y 000000 y el código reusado responden AP-CU04-04

Dado un operador sin TOTP enrolado
Cuando inicia sesión presentando 000000
Entonces la respuesta es FACTOR_NO_ENROLADO (AP-CU04-06)

Dado un enrolamiento TOTP pendiente
Cuando se lo confirma con un código que no es de su semilla
Entonces se rechaza con AP-CU04-04 y el factor sigue inactivo

Dado el enrolamiento TOTP pendiente de otra persona
Cuando se lo intenta confirmar con el código correcto
Entonces se rechaza con AP-CU04-08

Dado un titular con un TOTP confirmado
Cuando inicia otro enrolamiento con su sesión
Entonces se rechaza con AP-CU04-09

Dado un factor reinscrito dentro del enfriamiento
Cuando abre un step-up
Entonces se rechaza con AP-CU04-11

Dado un operador con factor enrolado
Cuando abre un step-up ADMIN atado a AUTORIZAR_ENTREGA para aportaya-nucleo-financiero
Entonces se rechaza con AP-CU04-12 y no se abre desafío

Dado un factor reinscrito hace más que el enfriamiento
Cuando abre un step-up
Entonces se emite el desafío

Dado un enrolamiento TOTP iniciado
Cuando se lee su fila en factor_mfa
Entonces el secreto está cifrado con su version_llave y nunca en claro

Dada una cuenta BLOQUEADO_SEGURIDAD, BAJA_VOLUNTARIA o ELIMINADO
Cuando inicia sesión con la clave correcta
Entonces se responde AP-CU04-02 y no se abre sesión

Dado un participante con la cuenta SUSPENDIDO por una medida de CU-134
Cuando inicia sesión con la clave correcta
Entonces no se lo rechaza por su estado
Y el token que se le emite lleva alcance RESTRINGIDO

Dado un operador del personal interno con la cuenta SUSPENDIDO
Cuando inicia sesión con la clave correcta
Entonces se responde AP-CU04-02 y no se abre sesión

Dada una cuenta suspendida
Cuando se intenta entrar con una clave equivocada
Entonces se responde AP-CU04-01 sin revelar su estado

Dada una cuenta PENDIENTE_VERIFICACION
Cuando inicia sesión con la clave correcta
Entonces no se la rechaza por su estado

Dada una cuenta suspendida con una sesión viva
Cuando renueva su refresh
Entonces no se renueva y la sesión queda revocada
Y reactivar la cuenta no resucita esa sesión

Dado un interno con un bloqueo_cuenta vigente
Cuando un operador lo desbloquea
Entonces el login ya no ve un bloqueo vigente
Y queda registrado quién lo liberó

Dado un operador sin actividad hace 16 min
Cuando refresca
Entonces se niega y la sesion queda revocada por INACTIVIDAD

Dado un operador con actividad hace 14 min
Cuando refresca
Entonces renueva y su actividad se actualiza

Dado un participante sin actividad hace 16 min
Cuando refresca
Entonces renueva: el corte es solo del backoffice

Dado un teléfono registrado y otro libre
Cuando se ingresa con clave equivocada
Entonces la respuesta es idéntica (AP-CU04-01) y se pagó una verificación Argon2 en cada caso

Dado un usuario sin credencial guardada
Cuando se ingresa
Entonces también se paga la verificación y se rechaza igual

Dada una sucesión de ingresos con clave mala
Cuando se compara existente contra inexistente
Entonces el tiempo medio difiere menos que el margen declarado

Dadas 12 peticiones paralelas con clave errónea y tope 5
Cuando terminan
Entonces se miran 5 claves, el resto espera y la cuenta no se bloquea

Dado un refresh emitido antes del HMAC (SHA-256 sin pepper)
Cuando se canjea
Entonces se emite el siguiente con HMAC

Dado un valor que se parece al hash de un refresh
Cuando se presenta como refresh
Entonces se rechaza

Dado un operador del departamento COMERCIAL con el rol ANUNCIANTE
Cuando abre sesion
Entonces su rol de sesion es OPERADOR y no ve datos de otro participante

Dado un operador del departamento CUMPLIMIENTO
Cuando abre sesion
Entonces su rol de sesion es BACKOFFICE y ve al participante

Dado un participante ajeno
Cuando lo consultan sesiones con rol BACKOFFICE, CUMPLIMIENTO, AUDITOR, OPERADOR y PARTICIPANTE
Entonces solo las tres primeras lo ven

Dado un operador con un rol GLOBAL vencido
Cuando se calcula su perfil de acceso
Entonces ya no es operador

Dado un TOTP confirmado
Cuando rota con un código vigente y confirma el nuevo
Entonces el anterior sigue activo hasta confirmar y después queda un solo TOTP activo, el nuevo

Dado una rotación ya iniciada con un código
Cuando se reusa ese mismo código
Entonces se rechaza con AP-CU04-04

Dado un titular sin TOTP
Cuando intenta rotar
Entonces se rechaza con AP-CU04-06

Dado un factor reinscrito por recuperación asistida hace una hora
Cuando intenta rotar con un código vigente
Entonces se rechaza con AP-CU04-11 y no se crea pendiente

Dado un TOTP confirmado
Cuando cinco rotaciones presentan códigos incorrectos y revierten
Entonces los intentos persisten y la cuenta queda bloqueada sin crear factores

Dado una sesion abierta antes del SUPER_ADMIN
Cuando refresca
Entonces se revoca y no hay token

Dado un SUPER_ADMIN que abrio la sesion ya con el rol
Cuando refresca
Entonces renueva con el rol

Dado un SUPER_ADMIN otorgado despues de la sesion y ya revocado
Cuando refresca
Entonces renueva sin el rol

Dado un SUPER_ADMIN otorgado despues de la sesion pero ya vencido
Cuando refresca
Entonces renueva sin el rol

Dado una sesion de otra persona
Cuando a alguien mas le otorgan SUPER_ADMIN
Entonces esa sesion sigue renovando

Dado un origen que probo una clave en 100 cuentas
Cuando acierta en la siguiente desde un telefono nuevo
Entonces no entra, y se le contesta lo mismo que a una clave mala

# El tope por origen no encierra a la duena
Dado un origen que llego a su tope
Cuando la duena entra desde otra red, desde su telefono conocido o una hora despues
Entonces entra

Dada una cuenta solo con celular y muchas claves malas ajenas
Cuando la duena entra
Entonces el codigo llega por WhatsApp

Dado el techo pasado
Cuando quien no sabe la clave prueba claves o codigos
Entonces no sale nada y no entra

Dado el codigo del ingreso
Cuando se comprueba
Entonces la pasarela se consulta sin transaccion abierta

Dado el alta agotada por otros, tambien con su numero
Cuando quien solo tiene celular entra
Entonces su codigo sale y sirve

Dada la parte del ingreso tambien gastada
Cuando quien solo tiene celular entra
Entonces se cuenta para la alarma
```

### L2 · Rotación del TOTP desde «Mi perfil» (2026-12-12)

El titular cambia su autenticador probando un código vigente del actual (step-up en línea,
`POST /sesion/factores/totp/rotacion`). El actual sigue valiendo hasta que el nuevo se confirma;
ahí se desactiva en la misma transacción. Mientras corre el enfriamiento de una reinscripción
asistida (ADR-038 §5) no se puede rotar. En el backoffice, un operador sin TOTP confirmado no
pasa del enrolamiento con QR (`/ingreso/autenticador`).

Sus criterios están en el bloque gherkin de arriba (el que lee `scripts/verificar_criterios.py`).


## Ver también

[[CU-08 Asignar y revocar roles de operador]] · [[CU-09 Cambiar credenciales y solicitar la baja]] · [[CU-11 Retirar saldo]] · [[CU-55 Gestionar un incidente de seguridad]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[Seguridad]] · [[Restricciones]] · [[CU-135 Crear, editar y retirar roles personalizados con step-up y cuatro ojos]] · [[CU-194 Activar el primer autenticador desde el ingreso]] · [[CU-195 Usar y regenerar códigos de respaldo]] · [[CU-196 Recuperar el autenticador sin abrir un atajo]]

El avance de los tutoriales de quien ya ingresó (backoffice y app) se guarda en [[progreso_tutorial]]; no es evidencia de autenticación, es el estado de ayuda de la sesión (ADR-045, supuesto a confirmar con Pablo).

### Rotación del autenticador: intentos persistentes



La rotación comparte la política configurada de intentos máximos, duración de bloqueo y la ventana de conteo del ingreso. Serializa por usuario y confirma el intento en transacción propia antes de devolver un rechazo; el bloqueo deja su evento en el outbox. El ejemplo de cinco intentos corresponde a la configuración sintética de la prueba, no a un tope nuevo en código. Una cuenta bloqueada no vuelve a comprobar códigos ni genera factores pendientes. El gateway limita también `/sesion` (MFA y refresco), con el mismo límite por IP de las rutas sensibles existentes.

### Triple factor en el refresco (2026-12-25)

Los permisos se calculan al firmar el token (ADR-024). Una sesión abierta antes de que su titular
recibiera SUPER_ADMIN nunca acreditó clave + código de correo + TOTP como SUPER_ADMIN: en
`POST /sesion/refrescar` se revoca (motivo `TRIPLE_FACTOR_REQUERIDO`) y responde 401, y
`EmitirAcceso` no firma un token sobre ella. El titular vuelve a ingresar por `POST /sesiones`,
que exige los tres factores. Sus criterios están en el bloque gherkin de arriba.
