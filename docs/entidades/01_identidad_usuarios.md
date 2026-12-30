# Módulo 1 — Identidad, Usuarios y Seguridad de Acceso

> **Pregunta de negocio que responde este módulo:**
> *¿A quién le estoy confiando la plata del grupo, y cómo pruebo que la persona
> que está operando en la app es realmente esa persona?*

En un pasanaku presencial la identidad se resuelve sola: todos se conocen, son
del barrio, del trabajo o de la familia. En un pasanaku digital esa garantía
desaparece. Alguien puede entrar con un número prestado, cobrar su turno y
desaparecer; o peor, alguien puede tomar control de la cuenta de un participante
justo antes de su turno y desviar la bolsa. Todo este módulo existe para cerrar
esas dos puertas.

---

## Paquete: Núcleo de Identidad

### `Usuario` / `usuario` — Raíz de agregado

**Qué es.** La persona real detrás de la cuenta. Una sola por número de teléfono.

**Para qué sirve (negocio).** Es el sujeto de todo lo demás: quien aporta, quien
cobra, quien organiza, quien debe y quien tiene reputación. Su ciclo de vida
(`PRE_REGISTRO → PENDIENTE_VERIFICACION → ACTIVO`) modela el onboarding real: en
Bolivia la gente se baja la app porque un amigo le mandó un enlace de WhatsApp,
no porque haya decidido "registrarse en una fintech". Por eso existe el estado
`PRE_REGISTRO`: hay que poder guardar un teléfono e invitarlo a un grupo **antes**
de que la persona complete su perfil, sin obligarla a un formulario largo cuando
todavía no entiende qué es la plataforma.

El campo `codigoPublico` existe porque nadie debería mostrar un UUID en pantalla
ni tener que dictar su número de teléfono para que lo agreguen a un grupo. Es el
identificador que la persona lee en voz alta.

`idioma` con quechua y aymara no es decorativo: buena parte del mercado real de
pasanakus está en poblaciones donde el español es segunda lengua, y un
recordatorio de cobro que no se entiende es un recordatorio que no cobra.

`nivelKYC` está en el usuario (y no solo en la tabla de verificaciones) porque es
la variable que decide, en tiempo de operación y sin joins, cuánto puede mover
esa persona. `limiteOperativoVigente()` es la función que impide que alguien sin
documento verificado entre a un grupo de Bs 5.000 mensuales.

**Por qué debe existir.** Es el ancla de todo el sistema. Sin ella no hay
reputación portable entre grupos, que es justamente la propuesta de valor: que tu
buen historial en un pasanaku te sirva para entrar al siguiente.

**A nivel de sistema.** `telefono_e164` es `UNIQUE` — implementa RN-01 (teléfono
único). `estado` va indexado porque casi toda consulta operativa filtra por
usuarios activos. Lleva `version` para bloqueo optimista y `eliminado_en` para
borrado lógico: un usuario con obligaciones abiertas jamás se borra físicamente.

---

### `Telefono` — Objeto de valor

**Qué es.** El número de teléfono normalizado a formato internacional E.164.

**Para qué sirve (negocio).** El teléfono es la identidad primaria del sistema:
es el canal de cobro (WhatsApp), el de verificación (OTP) y el de invitación. Que
sea un objeto de valor y no un `VARCHAR` suelto resuelve un problema muy concreto
y muy caro: la misma persona escribe su número de cinco maneras distintas
(`70123456`, `+591 70123456`, `591-70-12-34-56`). Si no se normaliza en un solo
lugar, se crean cuentas duplicadas, se envían invitaciones a números que "no
existen" y una persona termina figurando dos veces en el mismo grupo.

`enmascarar()` existe por una razón de negocio, no técnica: cuando el sistema
dice "te enviamos un código al +591 7\*\*\*4321", el usuario confirma que es su
número sin que la pantalla exponga el número completo a quien esté mirando.

**Por qué debe existir.** Concentra la validación y la normalización. Sin él, esa
lógica se repite en el registro, en la invitación, en la notificación y en la
cobranza — y se desincroniza.

**A nivel de sistema.** Se persiste embebido en `usuario.telefono_e164`. La
operadora se guarda porque el costo y la tasa de entrega de un SMS varían por
operadora, dato que el módulo 5 usa para decidir por dónde mandar.

---

### `CorreoElectronico` — Objeto de valor

**Qué es.** El correo, opcional, normalizado y enmascarable.

**Para qué sirve (negocio).** Es el canal de respaldo cuando WhatsApp y SMS
fallan, y el canal por el que se entregan documentos formales: constancias,
certificados de reputación, estados de cuenta. Es **opcional a propósito**: exigir
correo en el registro expulsa a una porción importante del público objetivo, que
opera solo con teléfono.

**Por qué debe existir.** Separar el correo del `Usuario` permite validarlo y
enmascararlo con las mismas reglas en todos lados, y deja explícito que la
plataforma no depende del correo para funcionar.

**A nivel de sistema.** `UNIQUE` pero `NULL`-able: dos usuarios sin correo no
colisionan.

---

### `Direccion` / `direccion_usuario` — Objeto de valor

**Qué es.** Dónde vive o trabaja la persona, con coordenadas opcionales.

**Para qué sirve (negocio).** Tres usos reales. Primero, el **emparejamiento
automático** (RF-19): los pasanakus funcionan mejor entre gente de la misma zona,
porque la presión social es lo que hace que la gente pague; agrupar desconocidos
de ciudades distintas sube la morosidad. Segundo, la **cobranza**: la etapa
prejudicial del módulo 8 contempla visita domiciliaria, y sin dirección no hay
visita. Tercero, **cumplimiento**: la normativa de prevención de lavado exige
domicilio declarado a partir de ciertos montos.

**Por qué debe existir.** Si la dirección viviera dentro de `usuario`, cinco
campos más engordarían la tabla más consultada del sistema para un dato que se
usa esporádicamente. Además la relación 1-a-1 opcional deja claro que un usuario
puede operar sin dirección hasta cierto nivel de KYC.

**A nivel de sistema.** `usuario_id` es `UNIQUE`: una dirección por usuario.
Latitud/longitud en `DECIMAL(9,6)`, precisión de metros, suficiente para
agrupamiento por zona.

---

### `PerfilFinanciero` / `perfil_financiero`

**Qué es.** Lo que la persona declara sobre su capacidad económica: ocupación,
ingreso mensual, cuánto puede aportar, de dónde sale la plata, y si es PEP
(persona expuesta políticamente).

**Para qué sirve (negocio).** Aquí se previene el fracaso más común y más
silencioso del pasanaku digital: **gente que se compromete a un aporte que no
puede sostener**. En el pasanaku de oficina esto lo filtra el sentido común
colectivo ("¿vos vas a poder con Bs 1.000 al mes?"); en una plataforma que
empareja desconocidos, ese filtro hay que construirlo.
`validarCapacidad(montoAporte)` es la función que le advierte a la persona —y al
grupo— que el compromiso no cierra con lo que ella misma declaró.

`esPEP` y `fuenteIngresos` son requisitos de cumplimiento antilavado: una
plataforma que mueve aportes recurrentes de muchas personas es exactamente el
vehículo que un regulador vigila.

**Por qué debe existir.** Es información autodeclarada y de baja frecuencia de
cambio, con implicaciones legales distintas a las de los datos de contacto. Se
mantiene separada para poder auditar cuándo se declaró qué, y para poder
retenerla o anonimizarla con reglas propias (M9).

**A nivel de sistema.** 1-a-1 con usuario. `actualizado_en` explícito porque un
ingreso declarado hace tres años no sirve para autorizar un límite hoy.

---

### `SolicitudBaja` / `solicitud_baja`

**Qué es.** El pedido formal de un usuario de dejar la plataforma.

**Para qué sirve (negocio).** Traduce un derecho (irse cuando quiera) a un
proceso que no puede atropellar a terceros. El campo clave es
`bloqueadaPorObligaciones`: **nadie puede darse de baja para escapar de una deuda
o de un grupo en curso**. Si el usuario tiene aportes pendientes, deuda con el
fondo de garantía o un turno por cobrar, la baja queda registrada pero con fecha
efectiva condicionada. Esto protege a los otros diez participantes que siguen
poniendo su plata contando con él.

También sirve para separar la baja de la eliminación de datos: irse de la
plataforma no es lo mismo que ejercer el derecho de cancelación de datos
personales, que se tramita en el módulo 9 y tiene sus propias excepciones
legales.

**Por qué debe existir.** Sin esta entidad, la baja es un `UPDATE` de estado y se
pierde la razón, la fecha de solicitud y el motivo del bloqueo. Ante un reclamo
("pedí darme de baja y me siguieron cobrando"), esto es la prueba.

**A nivel de sistema.** `verificarObligacionesAbiertas()` cruza contra M2
(participaciones activas), M3 (obligaciones pendientes) y M8 (deuda vigente).

---

### `ProgresoDeTutorial` / `progreso_tutorial`

**Qué es.** El avance de una persona en cada tutorial guiado: estado, paso actual, repeticiones y
última interacción. Una fila por (usuario, tutorial).

**Para qué sirve (negocio).** Que quien empieza un tutorial en un navegador lo retome desde otro sin
repetirlo, y que reiniciarlo lo deje como si nunca se hubiera empezado. Es estado de ayuda, no
evidencia de nada regulatorio: no mueve dinero ni cambia permisos.

**Por qué debe existir.** Sin esta entidad el avance vive solo en el navegador y se pierde al cambiar
de equipo (ADR-045; supuesto a confirmar con Pablo). Reiniciar deja la fila en `pendiente` y no la
borra porque el rol del servicio no tiene `DELETE`.

**A nivel de sistema.** Solo el titular lee y escribe su fila (RLS por titular); `identidad` expone
tres operaciones: listar, guardar y reiniciar.

---

## Paquete: Tokens de Verificación y Credenciales

> **Por qué los tokens son un agregado propio y no tres campos en `usuario`.**
> Este es probablemente el diseño menos obvio del módulo. La tentación es guardar
> `codigo_otp`, `expira_en` e `intentos` directamente en el usuario. El problema:
> el mismo mecanismo se necesita para verificar el teléfono, para recuperar
> contraseña, para invitar a un grupo por WhatsApp, para el enlace de pago en un
> toque, para confirmar la recepción de una entrega y para firmar el reglamento.
> Son seis flujos con TTLs, canales y políticas de seguridad completamente
> distintos. Modelarlos una sola vez, bien, evita seis implementaciones que se
> desincronizan.

### `TokenVerificacion` / `token_verificacion` — Raíz de agregado (abstracta)

**Qué es.** Cualquier credencial de un solo uso y vida corta que el sistema emite
para probar que alguien controla un canal (teléfono, correo) o para autorizar una
acción puntual.

**Para qué sirve (negocio).** Es el mecanismo con el que la plataforma
**convierte "dice que es él" en "probó que es él"** sin exigir contraseña en cada
paso. Concretamente habilita:

- el registro sin fricción (código por WhatsApp en vez de formulario largo);
- la invitación a un grupo por enlace (RF-19, M2);
- el **pago en un toque** desde el recordatorio de WhatsApp (RF-16, M5) — el
  participante toca el enlace y llega directo al QR de su aporte, sin login;
- la confirmación de que el beneficiario recibió su bolsa (M4);
- la firma del reglamento del grupo con sello de tiempo (M2);
- la aceptación de un aval solidario (M8), que es un compromiso económico real y
  necesita constancia de quién aceptó y cuándo.

**Por qué debe existir.** Porque el punto de ataque número uno de una app de
dinero es el flujo de recuperación de cuenta. Los campos `intentosFallidos`,
`maxIntentos`, `reenvios`, `ipOrigen` y `dispositivoId` no son burocracia: son
lo que impide que alguien pruebe códigos de 6 dígitos hasta entrar a la cuenta de
un participante la semana de su turno.

`claveIdempotencia` resuelve un problema cotidiano y no de seguridad: el usuario
toca dos veces "Enviar código" porque la red va lenta. Sin idempotencia se emiten
dos códigos, el primero se invalida, la persona recibe el primero por SMS y
escribe ese — y el sistema lo rechaza. Es una de las causas más frecuentes de
abandono en el registro.

**A nivel de sistema.** Herencia por tabla única (STI) con discriminador
`tipo_token`. `hash_token` es `UNIQUE`: una colisión es literalmente un intento de
replay. **Nunca se persiste el valor plano**, solo su hash con *pepper* del
servidor. Índice parcial recomendado:
`UNIQUE (usuario_id, proposito) WHERE estado IN ('EMITIDO','ENVIADO')` — garantiza
un solo token vigente por propósito.

---

### `TokenOTP`

**Qué es.** El código numérico de 6 dígitos que llega por SMS o WhatsApp.

**Para qué sirve (negocio).** Es el verificador universal para el público que la
plataforma atiende: no requiere app adicional, no requiere correo, funciona en
cualquier teléfono. `permiteAutollenado` (SMS Retriever / WebOTP) existe porque
cada dígito que el usuario tiene que copiar a mano es un porcentaje de abandono
en el registro.

**Por qué debe existir.** Separarlo permite que el OTP tenga su longitud y su
formato propios sin contaminar el diseño de los enlaces firmados.

---

### `TokenEnlaceFirmado`

**Qué es.** Un enlace de un solo uso, firmado con HMAC, que ejecuta una acción sin
que el usuario inicie sesión.

**Para qué sirve (negocio).** Es la pieza que hace posible la promesa central del
módulo 5: **cobrar por WhatsApp**. El participante recibe "Tu aporte de Bs 500
vence mañana — [Pagar]" y con un toque llega a su QR ya generado. Cada paso extra
(abrir la app, recordar la contraseña, buscar el grupo) baja la tasa de pago
puntual. `clicks` y `primerClickEn` permiten medir exactamente eso: cuánta gente
abre el enlace y cuánta termina pagando.

**Por qué debe existir.** Un enlace con parámetros en la URL sin firma es un
agujero: cualquiera podría cambiar el ID y ver o pagar la obligación de otro. La
firma HMAC y el uso único son lo que hace que el enlace sea seguro para mandar por
un canal que no controlamos.

---

### `TokenRefresco`

**Qué es.** La credencial de sesión larga que evita que el usuario tenga que
iniciar sesión todos los días.

**Para qué sirve (negocio).** Comodidad con red de seguridad. `familiaId`,
`generacion` y `detectarReuso()` implementan rotación con detección de robo: si
un token ya usado vuelve a aparecer, significa que alguien copió la sesión, y el
sistema revoca **toda la familia** — cierra la sesión del atacante y la del
usuario legítimo, que vuelve a autenticarse. Es preferible molestar a un usuario
que dejar entrar a un intruso a una cuenta con plata.

**Por qué debe existir.** Sin rotación con detección de reuso, un token robado
vale para siempre.

---

### `SolicitudCambioRol` / `solicitud_cambio_rol`

**Qué es.** La propuesta de crear, editar o retirar un rol personalizado cuando el rol toca permisos de riesgo `ALTO` o `CRITICO` del catálogo: queda pendiente hasta que **otra persona** la aprueba o la rechaza (cuatro ojos).

**Para qué sirve (negocio).** Que un solo operador no pueda darse ni darle a otro un rol que mueve plata o decide sobre la identidad de terceros. Lo propone uno, lo confirma otro, y los dos quedan escritos con su motivo.

**Por qué debe existir.** Un rol personalizado con `ENTREGA_AUTORIZAR` aprobado por quien lo escribió es el mismo riesgo que autoasignarse el permiso. Sin la solicitud, el cuatro ojos viviría en la memoria del proceso y se perdería con un reinicio.

**A nivel de sistema.** `propuesta` guarda el código, nombre, descripción y permisos propuestos; `propuesta_por` y `resuelta_por` son personas distintas (lo exige la base, `ck_solicitud_cambio_rol_cuatro_ojos`). El permiso de riesgo se evalúa contra `permiso.nivel_riesgo` en el momento de proponer. Un rol `es_sistema` nunca es objeto de una solicitud.

*Fuente: GU-16 (decisión de Pablo, P-9), CU-135.*

### `ExcepcionSegregacion` / `excepcion_segregacion`

**Qué es.** El pedido de que una persona reúna por un plazo corto un rol que completa un par incompatible que admite excepción.

**Para qué sirve (negocio).** Cubrir una ausencia o una urgencia sin apagar la segregación de funciones: lo pide una persona, lo aprueba otra y vence solo.

**Por qué debe existir.** Sin esta fila, la única salida ante una urgencia sería tocar los accesos a mano, sin plazo ni segunda firma.

**A nivel de sistema.** Quien aprueba no es quien pidió ni quien recibe, y el plazo no pasa de 24 horas (valor provisorio, D-4). La base solo deja escribir la asignación que forma el par si hay una fila `APROBADA` y vigente para esa persona y ese rol, y la asignación no dura más que ella. Los pares con `admite_excepcion = false` no se juntan nunca.

*Fuente: ADR-095, E13 H1.S2.M4.*

### `RevisionDeAcceso` / `revision_de_acceso`

**Qué es.** La constancia de que una persona revisó quién tiene acceso a qué: quién, cuándo y cuántos accesos vivos y sin uso había.

**Para qué sirve (negocio).** Demostrar que los accesos se miran cada cierto tiempo, y quién los miró.

**Por qué debe existir.** Sin esta fila, una revisión periódica no deja rastro y no se distingue de una que nunca se hizo.

**A nivel de sistema.** Los números los cuenta el servidor al firmar. Solo se agrega (R-AUD-01) y la firma quien tiene la sesión (R-SEG-37). No revoca ni suspende. El plazo de 30 días sin uso y la revisión trimestral son provisorios (D-6).

*Fuente: E13 H4.S1.M1, CU-08.*

### `SolicitudDeFicha` / `solicitud_de_ficha`

**Qué es.** El pedido de cargar la ficha laboral a una cuenta que tiene un cargo interno y no la tiene.

**Para qué sirve (negocio).** Que esas cuentas vuelvan a gestionarse desde el backoffice sin tocar la base a mano: una persona propone y otra aprueba.

**Por qué debe existir.** Sin ficha la cuenta no se puede suspender ni dar de baja por la vía normal, y cargarla sola sería una puerta sin segunda firma.

**A nivel de sistema.** Nadie la pide ni la aprueba sobre sí mismo, quien aprueba no es quien pidió y lo resuelto no cambia (R-SEG-38). Aprobar crea la fila de `usuario_interno`.

*Fuente: E13 H4.S1.M11, CU-08.*

### `DecisionDeAcceso` / `decision_de_acceso`

**Qué es.** La marca de que una decisión del dueño sobre quién hace qué ya se aplicó en esta base.

**Para qué sirve (negocio).** Que una tarea quitada a un cargo no vuelva sola con la siguiente siembra, aunque después falte gente en el cargo que la recibió.

**Por qué debe existir.** La siembra vuelve a declarar las concesiones en cada corrida; sin recordar que la decisión se aplicó, las devolvería.

**A nivel de sistema.** La escribe solo la siembra, una fila por decisión. Con la fila puesta, la base ignora la concesión que la siembra intente reponer y rechaza cualquier otra. No se borra: deshacer una decisión es un procedimiento manual de `docs/operacion`.

*Fuente: decisión del dueño, 2026-12-27.*

### `CuentaServicio` / `cuenta_servicio`

**Qué es.** El gobierno de una identidad de servicio: la cuenta de usuario que porta un rol `SERVICIO_*`, con su vencimiento, el momento en que se rotó su credencial por última vez y, si se revocó, quién y por qué.

**Para qué sirve (negocio).** Que las credenciales con las que un servicio le habla a otro dejen de ser un secreto aprovisionado a mano y sin dueño: se dan de alta, se rotan y se revocan desde el backoffice, con su rastro.

**Por qué debe existir.** Hasta ahora la cuenta de servicio solo existía como un usuario más y un rol de catálogo; nadie podía decir quién la creó, cuándo vence ni cuándo cambió su clave (GU-18).

**A nivel de sistema.** Nunca guarda la credencial: la clave vive solo como hash en `credencial_acceso` y se entrega una vez al crearla o rotarla. `vence_en` es obligatorio. Una cuenta `REVOCADA` no vuelve a `ACTIVA`: se crea otra. Un usuario es a lo sumo una cuenta de servicio (`uq_cuenta_servicio_usuario_id`).

*Fuente: GU-18 (decisión de Pablo, P-10), CU-136.*
### `EvidenciaStepUpConsumida` / `evidencia_step_up_consumida`

**Qué es.** La marca de que una evidencia de segundo factor (el `jti` del JWT de step-up con propósito `ADMIN`) ya se usó para un acto de gobierno de accesos: asignar o revocar un rol, dar de alta, suspender, reactivar, dar de baja o desbloquear a un operador.

**Para qué sirve (negocio).** Que cada cambio de quién puede tocar la plata y los datos de terceros lo confirme quien lo hace con su segundo factor, una vez por acto: quien robe esa evidencia no puede reusarla para otro cambio de acceso.

**Por qué debe existir.** El JWT de evidencia vale hasta que vence (minutos). Guardar su consumo en memoria dejaba usarlo una vez por réplica o de nuevo tras un reinicio; Pablo decidió (2026-11-24, GU-11) que el consumo viva en la base, compartido por todas las instancias.

**A nivel de sistema.** `jti` único: el `INSERT ... ON CONFLICT (jti) DO NOTHING` es la barrera, y de dos actos simultáneos con el mismo `jti` solo uno gana. `vence_en` es el `exp` de la evidencia. Append-only (`tg_evidencia_step_up_consumida_append_only`); `svc_identidad` solo inserta y lee. El consumo va en la transacción del acto: si el acto revierte, la evidencia no se gastó.

*Fuente: CU-08, GU-11; `servicios/identidad/.../EvidenciaStepUpConsumidaRepositorio.java`.*

### `DesafioStepUp` / `desafio_step_up`

**Qué es.** El desafío de segundo factor abierto para UNA operación sensible (retiro, cambio de cuenta o acto de operador), con lo que la evidencia que salga de él va a confirmar: el acto, el recurso y el monto atados (step-up v2) y, en un retiro, la huella de la cuenta, el destino, el monto, la moneda y la clave de idempotencia (la ligadura).

**Para qué sirve (negocio).** Que el titular pueda abrir el desafío en una réplica de identidad y presentar el código en otra, y que la evidencia confirme exactamente el retiro que se le mostró: ni otro monto, ni otro destino.

**Por qué debe existir.** El estado vivía en un mapa en memoria: con varias réplicas, un desafío abierto en una no existía en la otra y el step-up fallaba al azar (F1.L4.M16). Ahora vive en la base, compartido por todas las instancias.

**A nivel de sistema.** `id` es el `desafioId` que recibe el cliente. Un solo uso, acierte o no: `consumido_en` se escribe con `UPDATE ... WHERE consumido_en IS NULL AND expira_en > ahora`, así que de dos presentaciones simultáneas solo una gana. El código que viaja por correo no se guarda acá sino como hash con pepper en `token_verificacion` (propósito `SEGUNDO_FACTOR`); esta fila nunca contiene un código ni una evidencia. El código lleva en `proposito_operacion` y `huella_operacion` para qué se pidió, y confirma solo eso. Sin `UPDATE` más que `consumido_en`; `svc_identidad` no lo borra (no tiene `DELETE`): vence y se depura por mantenimiento con el resto del estado transitorio.

*Fuente: F1.L4.M16/M17, CU-04; `servicios/identidad/.../DesafiosDeStepUpRepositorio.java`.*

### `TopeDeConsulta` / `tope_de_consulta`

**Qué es.** El contador de cuántas veces un actor hizo una consulta sensible dentro de una ventana de una hora: hoy, la búsqueda de una persona por su teléfono.

**Para qué sirve (negocio).** Que nadie pueda recorrer números de teléfono para averiguar quién tiene cuenta: pasado el tope por hora, la búsqueda se rechaza sin consultar nada.

**Por qué debe existir.** Un tope en memoria vale por réplica y se reinicia con cada despliegue: con varias réplicas el tope real es el tope por el número de réplicas. En la base lo comparten todas y sobrevive al reinicio (F1.L4.M16, F1.L4.M19).

**A nivel de sistema.** Una fila por `(usuario_id, operacion, ventana_desde)`; `cantidad` sube con un `INSERT ... ON CONFLICT DO UPDATE ... WHERE cantidad < tope` atómico, así que dos búsquedas simultáneas nunca superan el tope. `usuario_id` es el actor (la cuenta de servicio que llama). No guarda el teléfono buscado ni a quién se encontró: eso lo deja el rastro de acceso. Las filas de ventanas vencidas se depuran por mantenimiento.

*Fuente: F1.L4.M19; `servicios/identidad/.../BuscarPorTelefono.java`.*

### `EnvioDeCorreo` / `envio_de_correo`

**Qué es.** Un lugar ocupado en el cupo de correos que identidad manda directo por la casilla compartida: el código del alta, el de recuperar la clave, el de ingreso, el que confirma una operación de dinero y las invitaciones.

**Para qué sirve (negocio).** Que nadie pueda gastar los correos del día de todos. Pasado su tope se frena esa parte. Confirmar dinero tiene la suya, que no usa nada más, y los códigos del personal y las invitaciones tienen un lugar reservado. Una sola cuenta no puede gastar la parte de todos.

**Por qué debe existir.** La casilla admite un número fijo de correos cada 24 horas corridas; si se pasa, deja de mandar todos. Un tope por destinatario no alcanza, y uno en memoria vale por réplica.

**A nivel de sistema.** Una fila por correo pedido, con `reservado_en`. Se cuentan las de las últimas 24 horas bajo un candado de base, así que dos réplicas a la vez no se pasan. `devuelto_en` se escribe si el correo no salió: ese lugar no cuenta. `usuario_id` está vacío en el alta, porque todavía no hay cuenta; `huella_de_red` es un HMAC de la red, nunca la IP, y solo la lleva el alta. `negocio_id` es el socio comercial que pidió una invitación para su portal (referencia lógica a publicidad): sirve para que un negocio no gaste lo de los otros. No guarda destinatario ni contenido. Las filas viejas se depuran por mantenimiento.

*Fuente: CU-01, CU-04, CU-09, CU-197; `servicios/identidad/.../CupoDeCorreosEnBase.java`.*

### `PoliticaToken` / `politica_token` — Política configurable

**Qué es.** Los parámetros de seguridad de cada tipo de token: cuánto dura,
cuántos intentos, cuántos reenvíos por hora, por qué canales puede salir.

**Para qué sirve (negocio).** Permite **endurecer la seguridad sin desplegar
código**. Un OTP para autorizar un pago debe durar 5 minutos; una invitación a un
grupo debe durar 72 horas porque la gente contesta WhatsApp cuando puede. Si esos
números están hardcodeados, cada ajuste operativo —y se ajustan seguido, sobre
todo cuando aparece un patrón de fraude— es un release.

`maxReenviosPorHora` y `maxEmisionesPorDia` tienen además un efecto directo en
costos: cada SMS se paga. Un bucle de reenvíos mal controlado es una factura
inesperada.

**Por qué debe existir.** Convierte decisiones de seguridad en configuración
auditable y versionada (`vigenteDesde`), en lugar de constantes enterradas.

---

### `IntentoValidacionToken` / `intento_validacion_token`

**Qué es.** El registro de cada vez que alguien intentó usar un código, con el
resultado.

**Para qué sirve (negocio).** Es el detector de ataques y, sobre todo, la
**evidencia** cuando hay un reclamo del tipo "a mí me sacaron la plata de la
cuenta". Con esta tabla se puede decir: hubo 47 intentos fallidos desde una IP de
otro país entre las 2 y las 3 de la mañana. Sin ella, solo se sabe que el token
quedó bloqueado, y no por qué.

**Por qué debe existir.** El contador `intentosFallidos` del token dice *cuántos*;
esta tabla dice *quién, desde dónde y con qué patrón*. Solo lo segundo sirve para
investigar.

**A nivel de sistema.** Alto volumen; candidata a retención acotada por
`politica_retencion` (M9).

---

### `ServicioVerificacion` — Servicio de dominio

**Qué es.** El único lugar del sistema autorizado a emitir, reenviar y validar
tokens.

**Para qué sirve (negocio).** Garantiza que las reglas (invalidar los anteriores,
respetar el cooldown, aplicar la política del propósito) se cumplan siempre, sin
importar si el token lo pidió el registro, la invitación o el flujo de pago.

**Por qué debe existir.** Si cada módulo emite sus propios tokens, cada módulo
implementa su propia versión —incompleta— de las reglas de seguridad.

---

### `CredencialAcceso` / `credencial_acceso`

**Qué es.** La contraseña, guardada como hash con Argon2id/bcrypt.

**Para qué sirve (negocio).** Es el segundo factor de posesión para las
operaciones sensibles y la alternativa cuando el usuario cambia de teléfono. En
una plataforma pensada para operar por OTP, la contraseña no es el mecanismo
principal, pero sí el que protege el panel administrativo y las acciones de alto
impacto.

**Por qué debe existir.** `requiereCambio`, `expiraEn` y `estaComprometida()`
permiten reaccionar cuando aparece una filtración de credenciales de terceros:
forzar cambio a los usuarios afectados sin tocar a los demás.

**A nivel de sistema.** `parametrosKDF` en JSON permite migrar el costo del hash
con el tiempo sin invalidar las credenciales existentes.

---

### `HistorialCredencial` / `historial_credencial`

**Qué es.** Los hashes de las contraseñas anteriores.

**Para qué sirve (negocio).** Impide el ciclo clásico de "cambiar la contraseña y
volver a poner la misma de siempre" cuando se fuerza una rotación por incidente.
Si hubo un compromiso y se obliga a cambiar, reutilizar la contraseña filtrada
deja al usuario igual de expuesto.

**Por qué debe existir.** Sin historial, la política de no reutilización no se
puede aplicar.

---

### `FactorMFA` / `factor_mfa`

**Qué es.** El segundo factor: TOTP, SMS, WhatsApp o códigos de respaldo.

**Para qué sirve (negocio).** Se exige selectivamente, no siempre: para
administradores, para organizadores que administran carteras grandes, y para
acciones críticas como cambiar la cuenta bancaria de cobro o autorizar un
desembolso. Ese es el punto de `Permiso.requiereMFA`.

**Por qué debe existir.** Los `codigosRespaldo` resuelven el caso real de "perdí
el teléfono justo antes de mi turno". Sin ellos, la única salida es soporte
manual, que es a la vez lento y un vector de ingeniería social.

---

## Paquete: Sesiones, Dispositivos y Defensa

### `Sesion` / `sesion`

**Qué es.** Una sesión activa: usuario, dispositivo, desde cuándo, desde dónde.

**Para qué sirve (negocio).** Le da al usuario la pantalla de "dispositivos
conectados" y el botón de "cerrar todas las sesiones". Es la primera reacción de
alguien que sospecha que le entraron a la cuenta, y es también lo que ejecuta el
soporte cuando se reporta un robo de teléfono.

**Por qué debe existir.** Sin sesiones materializadas solo hay tokens: se pueden
revocar, pero no mostrar ni explicar al usuario. La revocación deja de ser una
acción que el usuario puede tomar por sí mismo.

**A nivel de sistema.** `revocada_en` + `motivo_revocacion` en vez de borrado: una
sesión revocada por sospecha de fraude es evidencia.

---

### `Dispositivo` / `dispositivo`

**Qué es.** Cada teléfono o navegador desde el que se ha usado la cuenta.

**Para qué sirve (negocio).** Tres funciones distintas. **Seguridad**: un login
desde un dispositivo nunca visto puede exigir verificación adicional
(`esConfiable`, `PoliticaToken.exigeDispositivoConocido`). **Notificaciones**:
`tokenPush` es la dirección a la que llegan los avisos push del módulo 5.
**Detección de fraude**: varias cuentas operando desde la misma huella de
dispositivo es el patrón típico de participantes ficticios en un grupo, algo que
el módulo 9 vigila.

**Por qué debe existir.** Sin identidad de dispositivo, no se puede distinguir
"el usuario de siempre desde su teléfono de siempre" de "alguien con la
contraseña correcta desde un equipo desconocido".

---

### `IntentoAutenticacion` / `intento_autenticacion`

**Qué es.** El log de cada intento de inicio de sesión, exitoso o no, con un
puntaje de riesgo.

**Para qué sirve (negocio).** Alimenta el bloqueo automático por fuerza bruta y
las alertas de seguridad. `usuarioId` puede ser nulo a propósito: hay que
registrar también los intentos contra identificadores que no existen, porque eso
es exactamente la firma de un ataque de enumeración de usuarios.

**Por qué debe existir.** El `puntajeRiesgo` permite decidir de forma graduada:
no bloquear al usuario que se equivocó dos veces desde su casa, pero sí exigir
MFA al que acierta la contraseña desde una IP nueva en otro país.

---

### `BloqueoCuenta` / `bloqueo_cuenta`

**Qué es.** El bloqueo de acceso, temporal o indefinido, con su motivo.

**Para qué sirve (negocio).** Separa cuatro situaciones que un solo campo
`estado = BLOQUEADO` confunde: bloqueo automático por intentos fallidos (se libera
solo), bloqueo por sospecha de fraude (lo libera cumplimiento), bloqueo pedido por
el propio usuario (perdí el teléfono) y bloqueo por orden administrativa. Cada uno
tiene un responsable de liberación distinto y un discurso distinto hacia el
usuario.

**Por qué debe existir.** `liberadaPor` y `liberadaEn` responden la pregunta que
siempre aparece en la auditoría: *¿quién desbloqueó esta cuenta y con qué
autoridad?*

---

### `RestriccionUsuario` / `restriccion_usuario`

**Qué es.** Una limitación puntual sobre lo que el usuario puede hacer, sin
bloquearle el acceso: no crear grupos, no unirse a nuevos, no ser organizador, o
un tope de monto.

**Para qué sirve (negocio).** Es **la entidad bisagra entre el incumplimiento y
el resto de la plataforma**, y una de las más importantes de todo el modelo. El
escenario que resuelve: alguien abandona un pasanaku debiendo tres cuotas; se le
abre un expediente en M8; ese expediente crea aquí una restricción `NO_UNIRSE`.
Resultado: **no puede entrar limpio al siguiente grupo mientras tenga deuda
abierta**. Esa es, en la práctica, la sanción que más disuade — mucho más que un
puntaje que baja.

Y a diferencia del bloqueo, la persona sí puede seguir entrando: puede ver su
deuda, pagarla y regularizarse. Cerrarle la puerta del todo elimina la vía por la
que podría pagar.

**Por qué debe existir.** Sin ella, la consecuencia del incumplimiento se queda
encerrada en el módulo 8 y no afecta el comportamiento del sistema. La reputación
informa; la restricción impide.

**A nivel de sistema.** `referencia_origen_id` es polimórfica: apunta a
`registro_incumplimiento.id` (M8) cuando `origen = 'INCUMPLIMIENTO'`. Se valida
por aplicación o trigger, no por FK física, para no acoplar M1 con M8.
`vigenteDesde/Hasta` permite restricciones con vencimiento automático.

---

## Paquete: Verificación de Identidad (KYC)

### `DocumentoIdentidad` / `documento_identidad`

**Qué es.** La cédula, pasaporte o carnet de extranjería del usuario, con
imágenes.

**Para qué sirve (negocio).** Es lo que permite subir de nivel operativo. Un
grupo de Bs 200 mensuales entre compañeros de trabajo no necesita documento; un
grupo de USD 1.000 con desconocidos sí, y la normativa lo exige. Es también la
única forma de perseguir una deuda: sin documento, un moroso es un número de
teléfono que se descarta.

**Por qué debe existir.** `hash_numero` es la pieza clave: permite detectar que la
misma cédula está abriendo dos cuentas **sin necesidad de descifrar el número**.
Ese es el patrón de quien quiere volver a entrar después de haber sido restringido
por deuda, y es el que hace que la restricción del punto anterior no sea trivial
de esquivar.

**A nivel de sistema.** `numero_cifrado` con cifrado a nivel de columna
(pgcrypto/KMS); las imágenes en almacenamiento cifrado; `hash_archivo` para
detectar que dos usuarios subieron literalmente la misma foto.

**`url_anverso` y `hash_archivo` admiten nulos, y tienen que admitirlos.** La fila
del documento nace en el alta, con los datos que la persona escribe; las fotos
llegan **después**, en un paso aparte que puede cortarse, reintentarse o quedar a
medias. Mientras fueron `NOT NULL`, el registro tuvo que inventar una clave de
objeto que apuntaba a nada y un hash de sesenta y cuatro ceros sólo para poder
insertar la fila — y entonces la cola de verificación leía «la columna no es nula»
y anunciaba que **todo el mundo** tenía anverso cargado. Una columna obligatoria
que se llena con relleno no hace cumplir nada: sólo convierte «no sé» en una
mentira que el resto del sistema lee como verdad. Nulo significa «todavía no
llegó», y el expediente incompleto se ve como lo que es.

---

### `VerificacionKYC` / `verificacion_kyc`

**Qué es.** El proceso de validar ese documento: envío al proveedor, comparación
biométrica con selfie, resultado, y revisión manual si hace falta.

**Para qué sirve (negocio).** Un documento cargado no es un documento verificado.
Esta entidad separa el *dato* del *proceso*: guarda quién lo validó (proveedor
externo o revisor humano), con qué puntaje biométrico, cuándo, y hasta cuándo vale
esa verificación (`vigenteHasta` — los documentos vencen). Cuando un participante
reclama que le rechazaron el KYC, `motivoRechazo` y `revisadaPor` son la
respuesta.

**Por qué debe existir.** Sin historial de verificaciones no se puede reintentar
sin perder el rastro del rechazo anterior, ni auditar la tasa de aprobación del
proveedor, ni detectar a un revisor que aprueba todo sin mirar.

---

### `FotoExpediente` / `foto_expediente`

**Qué es.** Una foto entregada para una verificación: qué cara del documento o del
rostro es, dónde quedó guardada, su hash y cuándo se tomó. Es append-only.

**Para qué sirve (negocio).** Es la evidencia sobre la que una persona decide. Si
hace falta repetir una foto no se pisa la anterior: se abre una verificación nueva
con sus propias fotos, y la decisión vieja conserva exactamente lo que se miró.

**Por qué debe existir.** Con las fotos como columnas editables del expediente, una
imagen podía cambiar después de resuelta la verificación y nadie podía probar qué
vio el revisor. Guarda la clave del objeto y el hash, nunca la imagen ni una URL.

---

### `ReferenciaPersonal` / `referencia_personal`

**Qué es.** Un contacto de confianza declarado por el usuario, con la relación y
si acepta ser avalista.

**Para qué sirve (negocio).** Formaliza lo que en el pasanaku presencial es
implícito: **alguien responde por vos**. Cumple dos papeles. Primero, verificación
blanda de identidad para usuarios sin documento en regla: si tres personas
verificadas confirman conocerte, eso es señal. Segundo, y más importante, es la
puerta de entrada al **aval solidario del módulo 8**: `aceptaSerAvalista` marca a
quién se le puede pedir que garantice la deuda del avalado.

En la cobranza también es determinante: la etapa temprana del módulo 8 contempla
`AVISO_A_AVALISTA`, y la sola perspectiva de que le avisen a tu cuñado que no
estás pagando mueve más plata que tres recordatorios automáticos.

**Por qué debe existir.** Sin referencias, un moroso sin documento verificado es
inalcanzable. Con ellas, la red social que sostiene al pasanaku real se vuelve
parte del sistema.

---

## Paquete: Autorización (RBAC) y Cumplimiento

### `Rol` / `rol`

**Qué es.** Un conjunto nombrado de permisos: administrador, soporte, auditor,
organizador, participante, invitado.

**Para qué sirve (negocio).** Permite que la misma persona sea organizadora en un
grupo y simple participante en otro, que es lo normal: quien organiza el pasanaku
de la oficina probablemente participa en el de su familia sin organizarlo. El
`ambito` (GLOBAL / GRUPO / ORGANIZACION) es lo que hace posible esa doble vida.

El rol `AUDITOR` merece mención aparte: existe para que alguien pueda **leer todo
sin poder modificar nada**, que es el requisito de una revisión externa o de un
regulador.

**Por qué debe existir.** Sin roles con ámbito, el permiso "expulsar participante"
o se le da a todos los organizadores en todos los grupos, o no se le da a ninguno.

---

### `Permiso` / `permiso`

**Qué es.** Una acción concreta y autorizable: `grupo.crear`, `aporte.exonerar`,
`entrega.autorizar`.

**Para qué sirve (negocio).** Permite ajustar la política de autorización sin
tocar código, y sobre todo declarar **qué acciones exigen segundo factor**
(`requiereMFA`). Exonerar el aporte de alguien, autorizar un desembolso o cambiar
una cuenta bancaria son acciones con impacto económico directo: deben pedir MFA
aunque la sesión ya esté abierta.

**Por qué debe existir.** Sin permisos granulares, la única distinción posible es
"admin / no admin", y toda la operación termina hecha con cuentas de administrador
— que es exactamente lo que un auditor marca como hallazgo crítico.

---

### `AsignacionRol` / `asignacion_rol`

**Qué es.** El vínculo usuario–rol, acotado a un ámbito, con vigencia y rastro de
quién lo otorgó.

**Para qué sirve (negocio).** Responde: *¿quién le dio a esta persona el poder de
autorizar entregas en este grupo, cuándo, y hasta cuándo?* Es la tabla que se
revisa primero cuando algo salió mal y hay que entender cómo alguien pudo hacer lo
que hizo.

`vigenteHasta` habilita accesos temporales: darle a un analista de soporte acceso
al grupo por 48 horas para resolver un caso, y que caduque solo.

**Por qué debe existir.** Un campo `es_admin` en `usuario` no tiene ámbito, no
tiene vigencia, no tiene autor y no se puede revocar con motivo.

**A nivel de sistema.** `ambito_id` es polimórfico: apunta a `grupo.id` (M2)
cuando `ambito = 'GRUPO'`. Se valida por trigger.

---

### `rol_permiso` (tabla puente)

**Qué es.** La relación muchos-a-muchos entre roles y permisos.

**Para qué sirve (negocio).** Permite redefinir qué puede hacer un rol sin
reasignar usuarios uno por uno. Si mañana se decide que los organizadores ya no
pueden condonar mora unilateralmente, se quita el permiso de la tabla y el cambio
aplica a todos los organizadores del sistema.

---

### `par_incompatible` (catálogo)

**Qué es.** El catálogo de pares de permisos que una misma persona no puede reunir:
quien autoriza una entrega no la ejecuta, quien registra un bloqueo por autoridad no lo
levanta, quien da de alta anunciantes no aprueba campañas.

**Para qué sirve (negocio).** La segregación de funciones (R-SEG-04) deja de estar
escrita en el código y pasa a ser un dato que Cumplimiento puede auditar: cada fila apunta
a dos permisos reales (clave foránea a `permiso`), así que un código mal escrito no entra.
Cada par se guarda una sola vez, en orden canónico (R-SEG-19). Al asignar un rol o editar
los permisos de uno, el sistema lee esta tabla y rechaza la combinación que reúna un par.

---

### `Consentimiento` / `consentimiento`

**Qué es.** El registro de que el usuario aceptó un documento: términos,
privacidad, tratamiento de datos, marketing, reglamento del grupo — con la
**versión y el hash** del texto exacto que aceptó.

**Para qué sirve (negocio).** Es la prueba legal. Cuando un participante reclama
"yo nunca acepté que me cobren recargo por mora", la respuesta no es "sí
aceptaste": es *aceptaste la versión 2.1 del reglamento el 14 de marzo a las
19:42 desde la IP tal, y este es el hash del texto que estaba vigente ese día*.
Sin el hash del documento, el consentimiento no prueba nada, porque los términos
cambian con el tiempo.

`revocadoEn` cubre el otro lado: el usuario puede retirar el consentimiento de
marketing sin perder los servicios que sí contrató.

**Por qué debe existir.** Es requisito de la normativa de protección de datos y es
la única defensa ante una disputa sobre las condiciones pactadas.

---

### `PreferenciaNotificacion` / `preferencia_notificacion`

**Qué es.** Por dónde y cuándo quiere el usuario que le escriban.

**Para qué sirve (negocio).** Un cobro que llega por el canal equivocado no
cobra. Y un cobro que llega a las 2 de la mañana genera un opt-out, que es peor:
después ya no se le puede escribir ni siquiera para avisarle que su turno está
listo. El horario de no molestar y el canal preferido protegen la relación con el
usuario.

`estaEnHorarioSilencio()` tiene una excepción deliberada: los eventos
transaccionales (`EventoNotificable.esTransaccional`) la ignoran. Si tu pago fue
rechazado o tu entrega se acreditó, eso se avisa a la hora que sea.

**Por qué debe existir.** Además de la buena práctica, hay una razón económica y
regulatoria: WhatsApp exige opt-in y penaliza a los remitentes con quejas de spam.
Escribirle a quien no quiere ser escrito pone en riesgo el canal para todos los
demás usuarios.

---

## Paquete: Reputación (enlace al Módulo 6)

### `ReputacionUsuario` / `reputacion_usuario`

**Qué es.** La caché de lectura rápida del puntaje de reputación del usuario.

**Para qué sirve (negocio).** El puntaje se muestra en el perfil, en la lista de
candidatos de un grupo, al evaluar una solicitud de ingreso y en el emparejamiento
automático. Son consultas frecuentes y sensibles a latencia. Recalcular el score
desde los eventos (M6) en cada una de esas pantallas sería inviable.

**Por qué debe existir.** Es deliberadamente una **proyección**, no la fuente de
la verdad. La fuente es `evento_reputacion` + `puntaje_reputacion` en M6. Esta
tabla se mantiene sincronizada como espejo. Confundir ambas —y editar el número
aquí— rompería la trazabilidad de por qué alguien tiene el puntaje que tiene.

**A nivel de sistema.** `version_modelo` viaja con el puntaje: sin ella no se
puede explicar un score calculado con una versión anterior del modelo de scoring.

---

## Resumen: qué se cae si se quita cada bloque

| Bloque | Si no existe… |
| --- | --- |
| Núcleo de identidad | No hay reputación portable entre grupos: la propuesta de valor desaparece. |
| Tokens | El registro exige formulario largo, no hay pago en un toque por WhatsApp, y el flujo de recuperación es el agujero por donde entran. |
| Sesiones y dispositivos | El usuario no puede reaccionar ante un robo de cuenta; no se detectan cuentas ficticias. |
| KYC | No se puede operar montos altos, ni cumplir normativa, ni perseguir una deuda. |
| RBAC | Todo se opera con cuentas de administrador. |
| Consentimiento | No hay defensa ante un reclamo sobre las condiciones pactadas. |
| RestricciónUsuario | El incumplimiento del módulo 8 no tiene consecuencia práctica. |


---

## Tablas incorporadas después de la redacción original

> Fichas escritas para el catálogo de datos (trabajo `docs/trabajo/2026-10-16-tableros-por-rol`, H7). Cada
> afirmación sale de la fuente que se cita al pie de la ficha: no agregan reglas, las explican.

### `AlcanceInvitacion` / `alcance_invitacion`

**Qué es.** El alcance de un token de invitación: quién lo emitió, a qué grupo invita y a qué teléfono va dirigido.

**Para qué sirve (negocio).** Que una invitación sirva solo para lo que se emitió. Quien recibe el enlace entra al grupo que lo invitó, y nadie más puede usar ese enlace para entrar a otro grupo ni con otro número.

**Por qué debe existir.** El token (`token_verificacion`) solo prueba que el secreto es válido; no dice para qué. Sin el alcance, un enlace reenviado o filtrado abriría la puerta de cualquier grupo, y una segunda emisión no podría revocar la anterior de forma explícita.

**A nivel de sistema.** Una fila por token (`token_id` único). `clave_emision` hace idempotente la emisión y `huella_solicitud` detecta la misma clave reutilizada con otro pedido. `clave_consumo` y `consumidor_id` registran quién la usó. El límite diario de emisiones y la reemisión (`invalida_anteriores`) los decide la política vigente (`EmitirTokenDeInvitacion`). El secreto nunca se guarda (regla 90.2.9).

*Fuente: CU-69; `servicios/identidad/.../EmitirTokenDeInvitacion.java`.*

---

### `SolicitudRecuperacionAcceso` / `solicitud_recuperacion_acceso`

**Qué es.** El expediente con el que un operador del backoffice recupera su clave o reinscribe su segundo factor: quién lo pidió, quién lo decidió, cuándo termina el enfriamiento y qué invitación se emitió.

**Para qué sirve (negocio).** Que perder la clave o el teléfono no sea una forma de tomar la cuenta de otra persona. Nadie recupera su propio acceso: otra persona con permiso de seguridad lo aprueba, pasa un plazo de enfriamiento y solo entonces llega una invitación de un solo uso al correo institucional.

**Por qué debe existir.** ADR-038 §4 dejaba al aprobador solo en la bitácora, sin ninguna tabla que lo guardara, y por eso la base no podía rechazar una autoaprobación. Con esta tabla la restricción `R-SEG-16` la rechaza en el motor, aunque la aplicación se saltee la validación.

**A nivel de sistema.** Una fila por pedido; una sola viva por operador y alcance (`uq_recuperacion_viva`). `estado` recorre PENDIENTE → APROBADA → EMITIDA → COMPLETADA (o RECHAZADA / VENCIDA). `decidida_por` es siempre distinta de `usuario_id`; `enfriamiento_hasta` se guarda al aprobar y no se recalcula. `token_id` apunta al token de invitación; del token solo existe su hash con pepper (regla 90.2.9). `clave_idempotencia` evita duplicar un pedido reintentado.

*Fuente: CU-09 §10-§11; ADR-038 §4-§5; `docs/Restricciones.md` R-SEG-16.*

### `RecuperacionAsistida` / `recuperacion_asistida`

**Qué es.** El expediente con el que una persona que perdió el teléfono o el correo recupera su cuenta: qué correo nuevo confirmó, qué fotos mandó, quién verificó su identidad, quién lo aprobó y hasta cuándo dura la espera.

**Para qué sirve (negocio).** Que perder el teléfono no sea perder la plata, y que decir «perdí el teléfono» no alcance para quedarse con la cuenta de otra persona. Alguien del equipo compara las fotos con el expediente de identidad, otra persona aprueba, y durante la espera la dueña recibe el aviso por sus canales de siempre y puede frenarlo.

**Por qué debe existir.** El autoservicio pide un teléfono conocido y el correo verificado. Quien perdió uno de los dos no tiene cómo probar quién es sin una revisión humana, y esa revisión necesita quedar escrita con sus dos firmas.

**A nivel de sistema.** Una fila por pedido, exista o no la cuenta: `usuario_id` queda vacío si no coincide con ninguna, para que la respuesta y el recorrido sean los mismos. `estado` recorre CORREO_POR_CONFIRMAR → FOTOS_PENDIENTES → EN_REVISION → VERIFICADA → APROBADA → EMITIDA → COMPLETADA (o RECHAZADA / FRENADA / VENCIDA). `hash_codigo` y `hash_credencial` llevan pepper; los planos no se guardan. Las fotos son claves del almacén privado; `fotos_subidas` pone tope a cuántas se aceptan y `fotos_de_baja_en` dice cuándo se dieron de baja: al vencer el pedido, o pasado el plazo de conservación si terminó de otra forma. `perdio_autenticador` lo declara quien pide y lo ven las dos personas que firman: al completar, el autenticador anterior deja de servir. `en_vivo_desde` marca que el pedido ya se frenó dos veces desde una sesión de la cuenta: desde ahí solo lo resuelven dos personas que comprueban la identidad en vivo, cada una con su marca (`verificada_en_vivo`, `aprobada_en_vivo`); ese pedido no vence solo (salvo `en_vivo_heredado`: nació con la exigencia por otro anterior y nadie de la cuenta lo tocó), y `escalada_en` dice cuándo se avisó por última vez a quien supervisa que sigue sin resolver. La salida de plata se retiene solo mientras un pedido tiene la identidad comprobada por el equipo; `retenida_desde`, `retenida_segundos` y `retenida_hasta` llevan la cuenta para el tope por cuenta. Rechazar uno en vivo cierra la vía sin sesión para esa cuenta hasta que alguien la ve y la reabre (`canal_reabierto_en`, `canal_reabierto_por`). `huella_identificador` y `huella_dispositivo` son HMAC y solo sirven para los topes. `token_id` apunta al código que sale al correo nuevo.

*Fuente: CU-09 §4b; ADR-099 §7; `docs/Restricciones.md` R-SEG-30.*

---

### `UsuarioInterno` / `usuario_interno`

**Qué es.** El perfil laboral y operativo del usuario que desempeña funciones internas en la plataforma.

**Para qué sirve (negocio).** Separa al cliente o participante final del personal operativo de AportaYa. Asocia al empleado con su departamento corporativo (Sistemas, Operaciones, Riesgos, Cumplimiento, Finanzas, Comercial, Soporte, Auditoría), su cargo formal, si debe cambiar la contraseña provisional enviada por correo al ingresar por primera vez, y el bloqueo temporal administrativo con su motivo justificado.

**Por qué debe existir.** La segregación de responsabilidades y las directrices de control interno de ASFI e ISO/IEC 27001 exigen que los atributos laborales y las restricciones administrativas de los operadores no contaminen la entidad general de usuario ni se gestionen de manera informal.

**A nivel de sistema.** `usuario_id` es clave foránea única hacia `usuario(id)`, garantizando una relación 1 a 0..1. Lleva `bloqueado_hasta` y `motivo_bloqueo` auditables, y `debe_cambiar_contrasena` para exigir la rotación de credenciales temporales.

*Fuente: CU-08; `docs/trabajo/2026-10-18-backoffice-como-atlas/PLAN.md` (H6).*


---

## Gobierno del participante con debido proceso (CU-134)

### `PoliticaMedidaCuenta` / `politica_medida_cuenta`

**Qué es.** La política versionada que fija los plazos de una medida sobre la cuenta de un
participante: descargo, apelación, resolución de la apelación, prescripción y duración máxima
de la suspensión.

**Para qué sirve (negocio).** Que los plazos del debido proceso sean un dato con vigencia y
no un número escondido en el código: se cambian publicando una versión nueva, y cada expediente
sabe con qué versión se abrió. Los valores iniciales los aprobó Pablo el 2026-11-24 sin fuente
normativa (CU-134, D-3).

**Por qué debe existir.** Sancionar con una regla publicada después del hecho es retroactivo.
El expediente apunta a la versión vigente al abrirse, así que cambiar la política no mueve los
plazos de los expedientes en curso.

- `plazo_descargo_dias_habiles`: días hábiles que tiene la persona para presentar su descargo, contados desde la notificación entregada.
- `plazo_apelacion_dias_habiles`: días hábiles para apelar desde que se le comunica la decisión.
- `plazo_resolucion_apelacion_dias_habiles`: días hábiles que tiene la segunda instancia para resolver; vacío mientras no se decida, y entonces no hay resolución automática por vencimiento.
- `prescribe_en_meses`: meses desde la apertura tras los cuales un expediente sin decisión prescribe y no se reabre por el mismo hecho.
- `duracion_maxima_suspension_dias`: tope en días corridos de una suspensión temporal.
- `fuente`: de dónde salen los valores (decisión de negocio, norma o contrato), para que nadie los confunda con una cifra regulatoria.
- `aprobada_por`: quién aprobó la versión.

### `ExpedienteMedidaCuenta` / `expediente_medida_cuenta`

**Qué es.** El expediente de una medida de seguridad sobre la cuenta de un participante
(bloqueo cautelar o suspensión temporal), con su causal cerrada, sus plazos guardados y su
decisión motivada.

**Para qué sirve (negocio).** Que ninguna cuenta quede suspendida o bloqueada sin causal,
evidencia, notificación, descargo y decisión de otra persona, y que siempre se pueda mostrar
por qué y hasta cuándo.

**Por qué debe existir.** `usuario.estado` dice *que* la cuenta está suspendida; el expediente
dice *por qué*, *quién* lo propuso, *quién* lo decidió y *con qué plazos*. Sin él no hay debido
proceso que demostrar (regla 91.4).

- `causal`: motivo del catálogo cerrado; mora, orden de autoridad y sospecha de lavado van por otros casos de uso.
- `medida`: bloqueo cautelar inmediato o suspensión temporal.
- `cautelar`: si la medida se aplicó antes del descargo, cosa que solo admiten la cuenta comprometida y el fraude con evidencia.
- `estado_cuenta_previo`: estado de la cuenta antes de la medida, al que vuelve cuando la medida termina.
- `fecha_limite_descargo`: plazo de descargo calculado en días hábiles al notificar y guardado; no se recalcula.
- `fecha_limite_apelacion`: plazo de apelación calculado al decidir.
- `prescribe_en`: fecha en la que el expediente prescribe si nadie decidió.
- `vigente_hasta`: fin de la suspensión temporal.
- `entrega_liberada_por`: operador que liberó la entrega retenida por una medida firme, con su segundo factor (A-1, Pablo 2026-11-26); hasta entonces la entrega sigue retenida aunque la medida venza o se cierre.
- `entrega_liberada_en`: cuándo se liberó la entrega retenida.
- `fundamento_liberacion_entrega`: por qué se liberó la entrega retenida; al menos 20 caracteres.
- `clave_idempotencia`: el mismo pedido reenviado devuelve el mismo expediente.

### `TextoDeMedidaCuenta` / `texto_de_medida_cuenta`

**Qué es.** Lo que se le dice a la persona sobre la medida de su cuenta: los hechos de los que se tiene que defender y, si se confirma, las razones para poder apelar.

**Para qué sirve (negocio).** Que la persona pueda defenderse sin ver el expediente interno. Un analista lo escribe sabiendo que lo va a leer ella, y otra persona lo revisa antes de avisarle.

**Por qué debe existir.** El motivo, las evidencias y el fundamento son notas de trabajo: pueden nombrar a terceros. Mostrarlos expone a otros; no mostrar nada deja a la persona sin defensa.

**A nivel de sistema.** Una fila por texto. Un texto revisado no se edita: una aclaración es otra fila, con su revisión y su aviso, y el plazo de descargo vuelve a empezar. Si el caso tiene relación con Cumplimiento o no se sabe, `texto` queda vacío y la persona lee un texto neutro, el mismo que en un caso sin clasificar.

*Fuente: CU-134; `servicios/identidad/.../TextosParaLaPersona.java`.*

### `HechoDelAvisoDeMedida` / `hecho_del_aviso_de_medida`

**Qué es.** Lo que pasó con cada aviso de una medida: se mostró en la bandeja, el correo se aceptó o el correo se rechazó.

**Para qué sirve (negocio).** El plazo para defenderse corre desde que la persona fue avisada. Esta tabla prueba cómo y cuándo pasó, y si después un correo volvió.

**Por qué debe existir.** Sin el hecho guardado, un plazo vencido no se puede sostener ante un reclamo.

**A nivel de sistema.** La escribe `notificaciones` por la API, una fila por mensaje y hecho; no se edita ni se borra. Cuál de los avisos valió queda en `expediente_medida_cuenta.avisada_por`.

- `mensaje_id`: identificador del envío en `notificaciones`.
- `fuente`: de dónde salió un rechazo: el proveedor no lo aceptó, o volvió después.

*Fuente: CU-134; `servicios/identidad/.../CU134AvisarMedida.java`.*

### `EvidenciaMedidaCuenta` / `evidencia_medida_cuenta`

**Qué es.** Cada evidencia del expediente y cada descargo del afectado, una fila por aporte.

**Para qué sirve (negocio).** Que lo que aporta el sistema, el operador y el propio afectado
quede en el mismo lugar y distinguido por quién lo aportó.

**Por qué debe existir.** La evidencia de un expediente no se edita ni se borra: es
append-only, así nadie puede cambiar después lo que sustentó una decisión.

- `tipo`: evidencia del sistema, del operador, del afectado, o el descargo.
- `aportada_por`: quién la incorporó.

### `HistorialEstadoMedidaCuenta` / `historial_estado_medida_cuenta`

**Qué es.** Cada cambio de estado del expediente, con quién lo hizo y por qué.

**Para qué sirve (negocio).** Es la línea de tiempo que ve el operador y la que se muestra en
una auditoría o un reclamo.

**Por qué debe existir.** El estado vigente se puede pisar; el historial no: es append-only y
es la prueba de que cada paso del debido proceso ocurrió en orden.

### `ApelacionMedidaCuenta` / `apelacion_medida_cuenta`

**Qué es.** La apelación única de un expediente, presentada por el afectado y resuelta por una
persona que no propuso ni decidió la medida.

**Para qué sirve (negocio).** Que toda medida tenga segunda instancia y que, si la instancia no
resuelve a tiempo, la demora no la pague la persona.

**Por qué debe existir.** La unicidad sobre `expediente_medida_cuenta_id` garantiza en la base
una sola apelación por expediente.

- `estado`: presentada, aceptada, rechazada, o aceptada por vencimiento del plazo de la instancia.
- `resuelta_por`: tercera persona; la base impide que sea quien propuso o decidió.
