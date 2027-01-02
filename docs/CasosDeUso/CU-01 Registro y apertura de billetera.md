---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
  - modulo/10-billetera-custodia-y-dinero-electronico
  - modulo/12-cumplimiento-regulatorio-y-consumidor-financiero
codigo: CU-01
criticidad: alta
actores: [Usuario, Sistema]
normas: [ASFI Res. 540/2025, UIF EBR, ASFI Consumidor Financiero]
---

# CU-01 — Registro y apertura de billetera

> **Objetivo.** Que una persona pueda abrir cuenta en minutos, con la debida
> diligencia mínima, y quede habilitada a operar **solo dentro de los límites que
> le corresponden por ese nivel de conocimiento**.

## Actores y disparador

- **Actor principal:** persona natural que descarga la app.
- **Disparador:** solicitud de registro con teléfono y documento.
- **Actores secundarios:** proveedor de verificación de identidad, motor de listas.

## Precondiciones

1. Existe una [[licencia_regulatoria]] con `estado='OTORGADA'` cuyo
   `alcance_autorizado` incluya el servicio de billetera → ver [[CU-46 Verificar el alcance de la licencia]].
2. Existe [[contrato_adhesion]] vigente de tipo `BILLETERA` y un [[tarifario]] en
   estado `VIGENTE` publicado.
3. Hay filas activas de [[limite_operativo_billetera]] para el nivel
   `SIMPLIFICADA`.

## Flujo principal

1. El usuario ingresa teléfono; el sistema emite un [[token_verificacion]] de
   propósito `VERIFICACION_TELEFONO` (nunca se guarda el valor plano, solo su hash
   con *pepper*).
2. Validado el token, se crea [[usuario]] con `estado='PENDIENTE_VERIFICACION'` y
   se registran [[dispositivo]] y [[sesion]].
3. El usuario captura su documento; se crea [[documento_identidad]] y se dispara
   [[verificacion_kyc]] contra el proveedor.
4. **En la misma transacción** que aprueba el KYC:
   - se crea [[debida_diligencia]] con `tipo='SIMPLIFICADA'` y `estado='COMPLETA'`;
   - se evalúan los factores de [[matriz_riesgo_lft]] y se escriben
     [[factor_riesgo_evaluado]];
   - se crea [[calificacion_riesgo_cliente]] vigente con `nivel` y
     `nivel_dd_requerido`, y `proxima_revision` según la periodicidad del nivel;
   - se crea [[expediente_cliente]] con `retencion_hasta` calculada.
5. Se cotejan nombre y documento contra [[lista_restrictiva_externa]]; toda
   coincidencia genera [[coincidencia_lista]] en estado `PENDIENTE_REVISION` y
   **bloquea la apertura** hasta su descarte.
6. El usuario declara su condición PEP → [[CU-03 Declaración PEP y beneficiario final]].
7. El usuario declara su [[perfil_transaccional]] (`tipo='DECLARADO'`: monto
   mensual estimado, actividad económica, origen de fondos).
8. El usuario acepta contrato y tarifario → [[CU-05 Aceptar contrato de adhesión y tarifario]].
9. Se crea [[cuenta_billetera]] con `tipo='USUARIO'`, `estado='ACTIVA'`,
   `nivel_debida_diligencia='SIMPLIFICADA'`, saldos en cero, y su
   [[cuenta_contable]] espejo.
10. Se escribe `evento_dominio` `USUARIO_REGISTRADO` en la misma transacción.

> **Quién abre la billetera ([[ADR-052 Decisiones adoptadas por delegación del dueño|ADR-052]] DD-8; pendiente de
> ratificación).** Los pasos 4 a 9 cruzan servicios: `identidad` crea al usuario (`PENDIENTE_VERIFICACION`, no opera) y
> emite `identidad.usuario_registrado`; `cumplimiento` hace la diligencia; y la `cuenta_billetera` (paso 9) y su
> `cuenta_contable` espejo **las abre `nucleo-financiero` al consumir el evento**, en su propio esquema y transacción.
> Ningún servicio abre una billetera ajena ni la crea al primer uso. El consumidor está en implementación en otro carril; hasta verificarlo contra Kafka real, no hay billeteras reales.

> **Cómo se confirma hoy ([[ADR-100 Código del celular por WhatsApp con OpenWA-OTP|ADR-100]]).** El alta confirma **un**
> contacto antes de crear la cuenta: el correo o, con `IDENTIDAD_WHATSAPP_HABILITADO`, el celular por WhatsApp
> (`canalVerificacion=WHATSAPP`). Por WhatsApp no se pide correo: la cuenta queda sin correo, con
> `usuario.telefono_verificado_en`. Los canales disponibles los dice `GET /usuarios/verificaciones/canales`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 4 | El documento está vencido (`documento_identidad.fecha_expiracion` anterior a hoy en La Paz) | No se abre cuenta: `AP-CU01-07`. La persona escribe el vencimiento en el alta; el servidor lo compara con su propio reloj |
| 4b | Revisión manual del expediente (sin proveedor de KYC contratado) | Una persona del portal de riesgo mira las cinco capturas y decide: `verificacion_kyc.estado` pasa a `APROBADA` o `RECHAZADA` con `revisada_por` y, si rechaza, `motivo_rechazo`. **El servidor** no aprueba un expediente ya resuelto (`AP-CU01-08`), sin las cinco fotos (`AP-CU01-09`), sin vencimiento del documento (`AP-CU01-10`) ni con el documento vencido (`AP-CU01-11`); rechazar sí se puede, con motivo. La fila se bloquea (`FOR UPDATE`) para que dos revisores no decidan el mismo expediente. Abrir una foto pide `DOCUMENTO_IDENTIDAD_VER` (solo Cumplimiento) y un motivo de lista cerrada, que queda en [[registro_acceso_datos]]; «revisión del alta» no vale sobre un expediente ya resuelto (`AP-CU01-14`, en `kyc.yaml`). Sin ese permiso la cola llega con el titular ofuscado |
| 0a | Desde la misma red ya se pidieron los códigos de correo de las últimas 24 horas | No sale otro: `AP-CU01-15`, con la hora desde la que se puede volver a pedir. Otra red sigue pudiendo. Una red de celular la comparten muchas personas: el tope es configurable |
| 0b | Entre todas las altas ya se usaron los correos de las últimas 24 horas | Se frena el alta y nada más: `AP-CU01-16`, con la hora. Los códigos de ingreso del personal y las invitaciones tienen un lugar reservado (`envio_de_correo`). La respuesta es la misma tenga o no cuenta el correo |
| 4a | El proveedor de KYC rechaza el documento | `verificacion_kyc.estado='RECHAZADA'`; la cuenta no se crea; el usuario puede reintentar con límite de intentos ([[intento_validacion_token]]) |
| 5a | Coincidencia en lista restrictiva confirmada | No se abre cuenta. Se abre [[caso_investigacion_lft]] con `origen='REVISION_PERIODICA'` y se evalúa reporte |
| 6a | El usuario declara ser PEP | La apertura exige debida diligencia reforzada y aprobación de nivel superior antes de activar la cuenta |
| 8a | El usuario no acepta el contrato | Queda en `PENDIENTE_VERIFICACION`; sin aceptación no hay cuenta |
| 9a | Ya existe cuenta activa del mismo titular y moneda | Se rechaza por `R-BIL-04`; se ofrece recuperar acceso |

## Postcondiciones

- Existe exactamente una [[cuenta_billetera]] activa por (usuario, moneda, tipo).
- El usuario tiene calificación de riesgo vigente y límites aplicables resueltos.
- El expediente del cliente queda abierto con su fecha de conservación.

## Contrato · `openapi/identidad.yaml`

```ts
export const EntradaCU01 = z.object({
  claveIdempotencia: z.string().uuid(),
  telefonoE164:      z.string().regex(/^\+591\d{8}$/),
  nombres:           z.string().min(2).max(60),
  apellidos:         z.string().min(2).max(60),
  fechaNacimiento:   z.string().date(),
  documento:         z.object({ tipo: z.enum(['CI','CEX','PASAPORTE']), numero: z.string(),
                       fechaExpiracion: z.string().date().optional() }),
  aceptaContratos:   z.array(z.string().uuid()).min(1),
}).strict()

export const SalidaCU01 = z.object({
  usuarioId:         z.string().uuid(),
  cuentaBilleteraId: z.string().uuid(),
  nivelDiligencia:   z.enum(['SIMPLIFICADA','ESTANDAR','AMPLIADA','REFORZADA']),
  limites:           z.array(z.object({ concepto: z.string(), ventana: z.string(), monto: MontoSchema })),
}).strict()

export const ErroresCU01 = {
  KYC_RECHAZADO: 'AP-CU01-01',
  COINCIDENCIA_EN_LISTA: 'AP-CU01-02',
  CUENTA_YA_EXISTE: 'AP-CU01-03',
  CONTRATO_NO_ACEPTADO: 'AP-CU01-04',
  SERVICIO_NO_AUTORIZADO: 'AP-CU01-05',
  CLAVE_RECHAZADA: 'AP-CU01-06',
  DOCUMENTO_VENCIDO: 'AP-CU01-07',
  // 4b · al decidir el expediente (POST /identidad/verificaciones/{id}/decision)
  EXPEDIENTE_YA_RESUELTO: 'AP-CU01-08',
  FOTOS_INCOMPLETAS: 'AP-CU01-09',
  DOCUMENTO_SIN_VENCIMIENTO: 'AP-CU01-10',
  DOCUMENTO_VENCIDO_AL_APROBAR: 'AP-CU01-11',
  // Alta sin documento · al enviar el documento (POST /usuarios/{usuarioId}/verificacion); ya lo usaba el contrato
  VERIFICACION_YA_INICIADA: 'AP-CU01-12',
  // H4.S3.M4 · el alta cruza identidad y kyc: si el otro no responde, 422 controlado y no un 500
  DEPENDIENTE_NO_DISPONIBLE: 'AP-CU01-13',
  // D31 · el tope de personas del piloto (POST /usuarios); ya lo usaba el contrato
  LIMITE_DEL_PILOTO: 'AP-CU01-14',
  // El codigo de correo del alta (POST /usuarios/verificaciones/correo); los dos traen `detalle.desde`
  CODIGOS_DE_LA_RED_AL_TOPE: 'AP-CU01-15',
  CODIGOS_DEL_ALTA_AL_TOPE: 'AP-CU01-16',
  // Antes de mirar ninguna cuenta; los tres traen `detalle.campo` (R-SEG-31)
  FECHA_DE_NACIMIENTO_INVALIDA: 'AP-CU01-17',
  MENOR_DE_EDAD: 'AP-CU01-18',
  NOMBRE_INVALIDO: 'AP-CU01-19',
  NIVEL_COMPLETO_NO_DISPONIBLE:  'AP-CU01-20',
  VERIFICACION_BASE_REQUERIDA:   'AP-CU01-21',
  NADIE_DECIDE_LO_PROPIO:        'AP-CU01-22',
  // ADR-100 · el codigo del celular por WhatsApp (POST /usuarios/verificaciones/telefono) y su alta
  WHATSAPP_NO_DISPONIBLE:        'AP-CU01-23',
  NUMERO_SIN_WHATSAPP:           'AP-CU01-24',
  ESPERA_PARA_OTRO_CODIGO:       'AP-CU01-25',
  CODIGO_INCORRECTO:             'AP-CU01-26',
  CODIGO_YA_NO_SIRVE:            'AP-CU01-27',
  CELULAR_SIN_CONFIRMAR:         'AP-CU01-28',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `KYC_RECHAZADO` | El proveedor no pudo validar el documento |
| `COINCIDENCIA_EN_LISTA` | Coincidencia confirmada en lista restrictiva: no se abre cuenta |
| `CUENTA_YA_EXISTE` | Ya hay cuenta activa para ese titular y moneda (R-BIL-04). Desde F1.L4.M13 el alta y el código de correo NO lo devuelven: un teléfono, correo o documento ya registrado recibe la misma respuesta que uno libre y a su dueño se le avisa; lo sigue usando `POST /usuarios/{id}/verificacion` |
| `CONTRATO_NO_ACEPTADO` | Falta aceptar el contrato de adhesión vigente (R-CON-06) |
| `SERVICIO_NO_AUTORIZADO` | La licencia no habilita billetera (R-LIC-01) |
| `CLAVE_RECHAZADA` | La contraseña no cumple la política: es corta o contiene el teléfono o el documento |
| `DOCUMENTO_VENCIDO` | La fecha de vencimiento del documento ya pasó: no se abre cuenta |
| `EXPEDIENTE_YA_RESUELTO` | Otra persona ya decidió ese expediente: no se decide dos veces |
| `FOTOS_INCOMPLETAS` | Se intentó aprobar sin las cinco capturas |
| `DOCUMENTO_SIN_VENCIMIENTO` | Se intentó aprobar sin fecha de vencimiento: no se puede comprobar la vigencia |
| `DOCUMENTO_VENCIDO_AL_APROBAR` | Se intentó aprobar con el documento vencido a la fecha de la decisión |
| `VERIFICACION_YA_INICIADA` | La cuenta ya tiene su verificación abierta: no se abre una segunda |
| `DEPENDIENTE_NO_DISPONIBLE` | kyc o identidad no respondieron a tiempo o su circuito está abierto: el alta no se completa y nada queda a medias; se reintenta |
| `LIMITE_DEL_PILOTO` | Ya están ocupadas las plazas del piloto: por ahora no se abren cuentas nuevas |
| `CODIGOS_DE_LA_RED_AL_TOPE` | Desde esa red ya se pidieron los códigos de las últimas 24 horas; dice desde cuándo volver a pedir |
| `CODIGOS_DEL_ALTA_AL_TOPE` | Entre todas las altas ya salieron los códigos de las últimas 24 horas; dice desde cuándo volver a pedir |
| `FECHA_DE_NACIMIENTO_INVALIDA` | La fecha falta, es futura o de hace más de 120 años |
| `MENOR_DE_EDAD` | No tiene los años que pide `aportaya.identidad.edad-minima` (18, y nunca menos) |
| `NOMBRE_INVALIDO` | Nombre o apellido vacío, o sin ninguna letra |
| `NIVEL_COMPLETO_NO_DISPONIBLE` | El pedido del nivel completo esta apagado |
| `VERIFICACION_BASE_REQUERIDA` | Pide el nivel completo sin identidad aprobada y vigente |
| `NADIE_DECIDE_LO_PROPIO` | Quien revisa intenta decidir su propio expediente |
| `WHATSAPP_NO_DISPONIBLE` | El interruptor está apagado o la pasarela no respondió: queda el correo y nada se da por confirmado |
| `NUMERO_SIN_WHATSAPP` | El número no está registrado en WhatsApp |
| `ESPERA_PARA_OTRO_CODIGO` | Tope por número, por red o total; `detalle.segundos` dice cuánto |
| `CODIGO_INCORRECTO` | El código no coincide; gasta un intento |
| `CODIGO_YA_NO_SIRVE` | Vencido, usado, de otro número, sin intentos o perdido en un reinicio de la pasarela |
| `CELULAR_SIN_CONFIRMAR` | El alta por WhatsApp sin una confirmación vigente de ese número, o con un correo |

## Contrato · `openapi/kyc.yaml`

Desde H4.S3.M4 (lote F) el expediente de identidad vive en `kyc`: guardar el documento y abrir la verificación
(`POST /usuarios/{usuarioId}/verificacion`), subir las fotos (`POST /usuarios/{usuarioId}/documentos`), la fecha de
vencimiento, el borrador del alta y la decisión del backoffice (`/identidad/verificaciones*`). **Las rutas públicas no
cambian**: Kong envía esas subrutas a `kyc` y el resto de `/usuarios` sigue en `identidad`. Los códigos de error son los
mismos de `ErroresCU01` (los que corresponden al expediente se declaran en `kyc.yaml`). El alta con documento sigue
entrando por `identidad`, que se lo reenvía a `kyc` con una llamada sincrónica idempotente (AMB-F11); `kyc` avisa por
evento (`kyc.verificacion_iniciada`, `kyc.verificacion_resuelta`) y `identidad`, dueña de la cuenta, cambia su estado.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `evaluarMatrizRiesgo` | Puntúa los factores y devuelve nivel y diligencia exigida; puro |
| Átomo | `calcularRetencionLegal` | Fecha hasta la que hay que conservar el expediente |
| Molécula | `VerificacionKycAdaptador` | Proveedor externo de identidad, detrás de una interfaz |
| Molécula | `ListaRestrictivaRepositorio` | Cotejo contra listas vigentes |
| Molécula | `CuentaBilleteraRepositorio` | Alta de la cuenta y su espejo contable |
| Organismo | `CU01RegistrarUsuario` | Una transacción: usuario, KYC, diligencia, calificación, expediente y cuenta |
| Página | `POST /usuarios` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `usuario.registrado` | Notificación de bienvenida y alta en bandeja | Ninguno: ruta pública |
| `billetera.abierta` | Cálculo inicial de límites por nivel | — |

## Interfaz

- **App:** Alta guiada en cuatro pasos con la cámara para el documento; al terminar muestra los topes que le corresponden.
- **Backoffice:** Cola de altas con KYC observado, para revisión manual.

## Restricciones aplicables

`R-BIL-04` · `R-BIL-05` · `R-UIF-09` · `R-UIF-10` · `R-UIF-11` · `R-CON-06` ·
`R-SEG-01` · `R-LIC-01` · `R-AUD-04`

## Evidencia que deja

[[usuario]] · [[documento_identidad]] · [[verificacion_kyc]] ·
[[debida_diligencia]] · [[calificacion_riesgo_cliente]] · [[expediente_cliente]] ·
[[perfil_transaccional]] · [[aceptacion_contrato]] · [[cuenta_billetera]] ·
[[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un usuario con documento válido y sin coincidencias en listas
Cuando completa el registro
Entonces existe una cuenta_billetera ACTIVA con nivel SIMPLIFICADA
Y existe una calificacion_riesgo_cliente vigente
Y existe una aceptacion_contrato con hash_evidencia no nulo

Dado un usuario con coincidencia confirmada en lista restrictiva
Cuando intenta completar el registro
Entonces no se crea cuenta_billetera
Y queda una coincidencia_lista en estado CONFIRMADA

Dado un usuario que ya tiene cuenta ACTIVA en BOB
Cuando intenta abrir otra cuenta USUARIO en BOB
Entonces la operación falla por violación de unicidad (R-BIL-04)

Dado un alta válida
Cuando se registra
Entonces queda una credencial con la que se puede entrar

Dado un alta válida
Cuando se registra
Entonces la credencial guarda con qué KDF se calculó

Dada una clave más corta que la política
Cuando se registra
Entonces no se crea el usuario

Dada una clave que contiene el teléfono
Cuando se registra
Entonces se rechaza

Dado un correo al que ya se le emitió un código de verificación
Cuando se confirma con un código incorrecto y después con el correcto
Entonces el incorrecto no confirma y suma un intento fallido
Y el correcto consume la verificación y habilita exactamente un alta con ese correo
Y pedir otro código para otro correo con la misma clave de idempotencia se rechaza
Y reutilizar la verificación para dar de alta otro correo se rechaza sin crear usuario

Dado un documento con fecha de vencimiento futura
Cuando se registra
Entonces la fecha queda guardada

Dado un documento vencido
Cuando se registra
Entonces AP-CU01-07 y no se crea nada

Dado un alta sin documento
Cuando se crea
Entonces la cuenta queda INCOMPLETO_KYC, con credencial y sin documento ni verificacion

Dado un alta con documento
Cuando se registra
Entonces la cuenta queda PENDIENTE_VERIFICACION y el documento queda registrado en kyc

# H4.S3.M4: el envio del carnet cruza dos servicios. kyc abre la verificacion y avisa
# (kyc.verificacion_iniciada); identidad, al recibir el aviso, pasa la cuenta. Cada criterio
# de abajo es la mitad de un servicio; juntos dicen lo mismo que antes del corte: sin aviso,
# la cuenta no se mueve de INCOMPLETO_KYC.
Dada una cuenta sin documento
Cuando envia su carnet vigente
Entonces abre una verificacion EN_REVISION y avisa a identidad una vez

Dada una cuenta sin documento
Cuando kyc avisa que abrio su verificacion
Entonces pasa a PENDIENTE_VERIFICACION

Dada una verificacion ya iniciada
Cuando se envia otra vez
Entonces AP-CU01-12 y sigue habiendo una sola

Dado un carnet que ya tiene otra cuenta
Cuando se envia
Entonces AP-CU01-03 campo documento y no se abre nada

Dado un carnet vencido o sin fecha
Cuando se envia
Entonces se rechaza (AP-CU01-07 / AP-CU01-10) sin escribir nada

Dado un carnet que vence hoy
Cuando se envia
Entonces abre la verificacion porque el ultimo dia todavia vale

Dado un telefono que ya tiene cuenta
Cuando otra persona se registra con ese telefono
Entonces recibe la respuesta de un alta libre, no se crea nada y el dueño recibe su aviso

Dado un correo que ya tiene cuenta
Cuando otra persona se registra con ese correo
Entonces recibe la respuesta de un alta libre y el dueño recibe su aviso

Dado un documento que ya tiene cuenta
Cuando otra persona se registra con ese documento
Entonces recibe la respuesta de un alta libre y el dueño del documento recibe su aviso

Dado un dueño al que ya se le avisó el tope del día
Cuando se insiste con su teléfono
Entonces no recibe más avisos y la respuesta es la misma

Dado un telefono ya registrado
Cuando la clave es corta o falta el contrato o la licencia
Entonces fallan igual que con un dato libre, para que el error no delate la cuenta

Dado que kyc no responde
Cuando llega un documento libre o ya registrado
Entonces AP-CU01-13 en los dos casos y no se adivina el dato

Dado un dato ya registrado y uno libre
Cuando se mide el tiempo de la respuesta del alta
Entonces tardan lo mismo, dentro de 250 ms

Dado un correo que ya tiene cuenta
Cuando se pide el código para ese correo
Entonces la respuesta es la de un correo libre (mismo estado y forma)
Y no se envía ningún correo a quien escribe
Y el dueño recibe su aviso
Y el código que se preparó no se puede confirmar

Dado un dueño al que ya se le avisó el tope del día
Cuando alguien pide más códigos para su correo
Entonces no recibe más avisos y la respuesta de quien escribe sigue igual

Dado un documento que ya tiene otra cuenta
Cuando otra persona se registra con ese documento
Entonces no se crea nada ni se reenvía nada a kyc

Dado un código de verificación pedido por otra persona para otro correo
Cuando se intenta confirmar con mi correo y el código que me llegó a mí
Entonces se rechaza y el código ajeno no se consume

Dado el codigo correcto
Cuando se crea la cuenta
Entonces el telefono queda confirmado y sin correo

Dado un alta por WhatsApp
Cuando falta la confirmacion, es de otro numero o trae correo
Entonces se rechaza

Dado un numero con cuenta
Cuando pide el codigo y repite el alta
Entonces la respuesta es la de un numero libre

Dado un codigo malo cinco veces
Cuando se prueba el bueno
Entonces ya no sirve y la pasarela no se consulta

Dado un codigo usado, vencido, de otro numero o perdido en un reinicio
Cuando se confirma
Entonces no sirve

Dada la pasarela caida o un numero sin WhatsApp
Cuando se pide o confirma
Entonces nada queda confirmado

Dado un pedido recien hecho
Cuando se repite o se pide otro
Entonces no sale un segundo mensaje

Dada una red que ya pidio su tope
Cuando pide para otro numero
Entonces espera y no sale nada

Dados diez pedidos a la vez del mismo numero
Cuando corren
Entonces sale un solo mensaje

Dados veinte intentos a la vez
Cuando corren
Entonces la pasarela recibe como mucho cinco

Dado el interruptor apagado
Cuando se pide, confirma o crea por WhatsApp
Entonces se rechaza

Dado el interruptor encendido
Cuando la app pregunta los canales
Entonces ofrece correo y WhatsApp

Dada una red que gasto sus confirmaciones
Cuando prueba otro codigo
Entonces la pasarela no se consulta y otra red confirma

Dado un numero con demasiados intentos desde varias redes
Cuando se prueba otro codigo suyo
Entonces espera

Dada una red que agota lo suyo
Cuando despues se gasta la parte del alta
Entonces solo lo segundo se cuenta para la alarma

Dadas muchas redes adivinando en el alta
Cuando se llega a su parte
Entonces la pasarela no recibe mas de treinta y cinco

Dada una red IPv6
Cuando cambia de direccion dentro de su /64
Entonces cuenta como la misma red

Dada la parte del alta en la hora o en el dia
Cuando se agota
Entonces el canal no esta disponible y se ofrece el correo

Dada una pasarela lenta
Cuando no contesta a tiempo
Entonces el codigo que llega sirve y el anterior no se invalida
```

## Ver también

[[CU-02 Elevar nivel de debida diligencia]] · [[CU-03 Declaración PEP y beneficiario final]] · [[CU-05 Aceptar contrato de adhesión y tarifario]] · [[CU-46 Verificar el alcance de la licencia]] · [[CU-69 Invitar a un contacto y registrar sus referencias]] · [[_CasosDeUso]] · [[Restricciones]] · [[Cumplimiento]]
