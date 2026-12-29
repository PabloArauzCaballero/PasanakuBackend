---
tags:
  - caso-uso
  - modulo/04-entregas-de-fondo
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-18
criticidad: alta
actores: [Usuario, Sistema, Soporte]
normas: [ASFI Seguridad de la Información, UIF titularidad, PCI-DSS por analogía]
---

# CU-18 — Registrar y verificar una cuenta bancaria de destino

> **Objetivo.** Que el dinero salga solamente hacia una cuenta que demostradamente
> es del titular, y que el número de esa cuenta nunca quede escrito en claro en
> ninguna parte del sistema.

## Actores y disparador

- **Actor principal:** usuario titular.
- **Disparadores:** primer retiro; primera entrega de fondo que cobra por banco;
  cambio de banco; cuenta rechazada por el proveedor.

## Precondiciones

1. El usuario tiene [[debida_diligencia]] vigente con nombre y documento
   verificados ([[CU-01 Registro y apertura de billetera]]).
2. Existe [[politica_billetera]] con la ventana de enfriamiento aplicable a los
   instrumentos nuevos.

## Flujo principal

1. El usuario informa `tipo_cuenta`, `entidad_financiera`, número de cuenta,
   `titular_nombre`, `titular_documento` y `moneda`.
2. **El número se cifra antes de tocar disco**: se guarda `numero_cuenta_cifrado`,
   el `hash_numero_cuenta` para poder detectar duplicados sin descifrar, y
   `numero_enmascarado` para mostrar. **El número en claro no se persiste, no se
   registra en bitácora y no viaja en ninguna notificación** (`R-SEG-01`).
3. Se compara `titular_documento` contra el documento del titular de la billetera.
   **Si no coinciden, no se registra**: no se transfiere a cuentas de terceros desde
   una billetera personal, y esa regla existe por lavado, no por comodidad.
4. Se verifica la titularidad por uno de los métodos habilitados, que queda en
   `metodo_verificacion`:
   - **micro-depósito**: se acredita un importe pequeño y aleatorio y el usuario lo
     informa; se compara contra lo enviado;
   - **consulta al proveedor**: el banco o la pasarela confirma nombre y documento;
   - **comprobante documental**: extracto o certificado, revisado por soporte con
     evidencia archivada.
5. Verificada, se escribe `estado_verificacion = 'VERIFICADA'` y `verificada_en`. La
   cuenta queda `bloqueada_hasta` el fin de la ventana de enfriamiento: **una cuenta
   recién agregada no cobra ese mismo minuto**.
6. La primera cuenta verificada queda `es_principal = true`. Al designar otra como
   principal, **en la misma transacción** la anterior deja de serlo: nunca hay dos.
7. Todo alta, verificación o baja de cuenta se notifica por los canales verificados
   y se registra en [[bitacora_evento]].

> **Quién verifica la titularidad ([[ADR-052 Decisiones adoptadas por delegación del dueño|ADR-052]] DD-4; pendiente de
> ratificación de Seguridad).** `entregas` no lee la base de identidad: pregunta a `identidad` con su credencial de
> servicio (`SERVICIO_ENTREGAS`) y recibe **solo un sí/no**, sin ningún dato del titular. Hay un **límite de consultas** por
> servicio y por usuario consultado, cada consulta deja rastro y ante cualquier fallo la respuesta es «no». El límite
> todavía no está implementado y sus cifras las fija Seguridad.

## Confirmación con segundo factor (6.0.0)

Registrar la cuenta donde se cobra, o elegir la principal, se confirma **siempre** con el segundo factor de la persona: quien solo
tiene su sesión no puede desviar el cobro.

1. La app pide qué se confirma (`POST /cuentas-bancarias/confirmacion` o `POST /cuentas-bancarias/{cuentaId}/principal/confirmacion`)
   y lo muestra, con la cuenta enmascarada.
2. Copia esos datos en el desafío de [[CU-04 Autenticar con MFA y registrar dispositivo]], con el propósito `CUENTA_DESTINO`.
3. La evidencia sirve para esa cuenta y ese acto, una vez: vencida, ajena o de otra cuenta se rechaza (`AP-CU18-18`).

Repetir una cuenta que ya está, o elegir la que ya es principal, no cambia nada y no la pide. Una app anterior recibe `AP-CU18-17`
con un mensaje que le pide actualizarse.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3b | `entregas` consulta la titularidad más veces por minuto que el tope de su credencial de servicio | `identidad` responde 429 con `Retry-After` (`AP-LIM-01`) y no toca el expediente; `entregas` lo lee como «no coincide» (falla cerrado). La verificación contesta solo sí/no, y un sí/no repetido es un oráculo del titular |
| 3a | El documento del titular de la cuenta no coincide | Rechazo `TITULAR_NO_COINCIDE`. Si insiste, se registra como señal para [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]] |
| 2a | La cuenta ya está registrada por otro usuario | Se detecta por `hash_numero_cuenta` sin descifrar nada. Puede ser legítimo (cuenta conjunta) o no: queda en revisión manual con evidencia |
| 4a | El micro-depósito se informa mal tres veces | La verificación se cancela y hay que empezarla de nuevo; el importe enviado se recupera |
| 4b | El proveedor no responde | La cuenta queda `PENDIENTE`; se reintenta con espera creciente y el usuario ve el estado real, no un "listo" prematuro |
| 5a | Se intenta retirar antes de que termine el enfriamiento | Rechazo con el tiempo restante ([[CU-11 Retirar saldo]]) |
| 6a | Se da de baja la cuenta principal existiendo otra verificada | La otra pasa a principal en la misma transacción |
| — | El proveedor rechaza la cuenta al desembolsar | Pasa a `RECHAZADA` con el motivo y se pide otra; la entrega no se pierde, se reintenta ([[CU-28 Emitir la orden de desembolso y ejecutar el intento]]) |
| — | Cambio de nombre del titular por matrimonio o rectificación | Se revalida contra el documento actualizado; no se edita a mano el nombre guardado |

## Postcondiciones

- Todo destino de dinero externo tiene titularidad verificada, con método y fecha.
- Ningún número de cuenta existe en claro en base, registro ni respaldo.

## Contrato · `openapi/entregas.yaml`

```ts
export const EntradaCU18 = z.object({
  tipoCuenta:        z.enum(['CAJA_AHORRO', 'CORRIENTE', 'BILLETERA_EXTERNA']),
  entidadFinanciera: z.string().min(2).max(60),
  numeroCuenta:      z.string().min(6).max(34),   // nunca se persiste así
  titularNombre:     z.string().min(3).max(120),
  titularDocumento:  z.string().min(5).max(30),
  moneda:            z.enum(['BOB', 'USD']),
  esPrincipal:       z.boolean().default(false),
}).strict()

export const EntradaVerificarCU18 = z.object({
  cuentaId: z.string().uuid(),
  metodo:   z.enum(['MICRODEPOSITO', 'CONSULTA_PROVEEDOR', 'COMPROBANTE']),
  montoInformado: MontoSchema.optional(),
}).strict()

export const SalidaCU18 = z.object({
  cuentaId:           z.string().uuid(),
  numeroEnmascarado:  z.string(),
  estadoVerificacion: z.enum(['PENDIENTE', 'VERIFICADA', 'RECHAZADA']),
  esPrincipal:        z.boolean(),
  bloqueadaHasta:     z.string().datetime().nullable(),
}).strict()

export const ErroresCU18 = {
  TITULAR_NO_COINCIDE:   'AP-CU18-01',
  CUENTA_YA_REGISTRADA:  'AP-CU18-02',
  ENTIDAD_NO_SOPORTADA:  'AP-CU18-03',
  VERIFICACION_FALLIDA:  'AP-CU18-04',
  MONEDA_INCOMPATIBLE:   'AP-CU18-05',
  LIMITE_DE_CUENTAS:     'AP-CU18-06',
  METODO_NO_DEFINIDO:    'AP-CU18-07',
  STEP_UP_REQUERIDO:     'AP-CU18-08',
  STEP_UP_INVALIDO:      'AP-CU18-09',
  TITULAR_NO_DECIDE:     'AP-CU18-10',
  SOLO_OPERADOR:         'AP-CU18-11',
  CUENTA_YA_DECIDIDA:    'AP-CU18-12',
  DECISION_INVALIDA:     'AP-CU18-13',
  CLAVE_DE_OTRA_CUENTA:  'AP-CU18-14',
  MISMO_OPERADOR_REVISA: 'AP-CU18-15',
  CLAVE_DE_OTRO_PEDIDO:  'AP-CU18-16',
  SEGUNDO_FACTOR_REQUERIDO: 'AP-CU18-17',
  SEGUNDO_FACTOR_INVALIDO:  'AP-CU18-18',
  CUENTA_CON_OTROS_DATOS:   'AP-CU18-19',
  CUENTA_CAMBIADA:          'AP-CU18-20',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TITULAR_NO_COINCIDE` | El documento del titular de la cuenta no es el del titular de la billetera |
| `CUENTA_YA_REGISTRADA` | El mismo `hash_numero_cuenta` ya existe para ese usuario (`R-BIL-17`) |
| `ENTIDAD_NO_SOPORTADA` | Ningún [[proveedor_pago]] activo desembolsa a esa entidad |
| `VERIFICACION_FALLIDA` | Se agotaron los intentos del método elegido |
| `MONEDA_INCOMPATIBLE` | La moneda de la cuenta no corresponde a la de la billetera de origen |
| `LIMITE_DE_CUENTAS` | Supera el máximo de cuentas activas que fija la política |
| `METODO_NO_DEFINIDO` | El método de verificación no es uno de los tres |
| `STEP_UP_REQUERIDO` | El operador decide sin segundo factor |
| `STEP_UP_INVALIDO` | La evidencia del operador no vale para esta cuenta o ya se usó |
| `TITULAR_NO_DECIDE` | El titular no decide la verificación de su propia cuenta |
| `SOLO_OPERADOR` | Decide un operador, nunca una sesión de participante |
| `CUENTA_YA_DECIDIDA` | La cuenta ya fue verificada o rechazada |
| `DECISION_INVALIDA` | Decisión, motivo o clave fuera del contrato |
| `CLAVE_DE_OTRA_CUENTA` | La clave ya se usó para decidir otra cuenta |
| `MISMO_OPERADOR_REVISA` | Quien rechazó no revisa |
| `CLAVE_DE_OTRO_PEDIDO` | La clave ya se usó con otro operador u otra decisión |
| `SEGUNDO_FACTOR_REQUERIDO` | Registrar la cuenta donde se cobra, o elegir la principal, sin confirmarlo |
| `SEGUNDO_FACTOR_INVALIDO` | La confirmación venció, es de otra persona, de otra cuenta o de otro acto. No se cambia nada |
| `CUENTA_CON_OTROS_DATOS` | Ese número ya está registrado con otro banco, tipo o moneda, y no está rechazado. No se cambia nada |
| `CUENTA_CAMBIADA` | La cuenta cambió desde que el operador la miró. No se decide nada |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `enmascarar(numero)` | Deja visibles los últimos cuatro dígitos; puro |
| Átomo | `coincideTitularidad(cuenta, titular)` | Compara documento y nombre normalizados; puro |
| Molécula | `CifradorDeInstrumentos` | Cifra, descifra bajo demanda justificada y calcula el hash |
| Molécula | `CuentaBeneficiariaRepositorio` | Persistencia, unicidad por hash y principal única |
| Molécula | `VerificadorDeTitularidad` | Un adaptador por método, con la misma interfaz |
| Organismo | `CU18RegistrarCuenta` · `CU18VerificarCuenta` | Transacción: escribe, marca principal, bitácora y evento |
| Página | `POST /cuentas-bancarias` · `POST /cuentas-bancarias/:id/verificacion` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `cuenta_beneficiaria.registrada` | Aviso por canales verificados | `BILLETERA_OPERAR` |
| `cuenta_beneficiaria.verificada` | Habilita retiro y desembolso pasado el enfriamiento | — |
| `cuenta_beneficiaria.rechazada` | Aviso con el motivo y pedido de otra cuenta | — |
| — | Trabajo que concilia los micro-depósitos enviados y no informados | — |

> **Quién verifica la titularidad (carril I).** El paso 3 lo contesta `identidad` (`POST /usuarios/{id}/titularidad/verificacion`, solo
> sí/no, nunca el dato). `entregas` firma esa pregunta con la credencial de SERVICIO `SERVICIO_ENTREGAS`, no con el token del
> participante: el participante no tiene `DATOS_SENSIBLES_LEER` y su 403 se leía como «no coincide», con lo que nadie podía registrar
> su cuenta. Sin credencial de servicio la respuesta es «no coincide» (falla cerrado). Qué otros roles pueden verificar es una decisión
> del modelo de roles que corresponde a Seguridad.

## Interfaz

- **App:** *Cobros → Mis cuentas*: lista con el número enmascarado, el banco, el
  estado de verificación y cuál es la principal. Agregar una cuenta explica desde el
  primer paso que tiene que estar a nombre del titular.
- **Backoffice:** revisión de verificaciones por comprobante, con la evidencia y sin
  exponer el número completo salvo justificación registrada (`R-SEG-02`).
- **Verificación por operador (P-25, decisión de Pablo del 2026-12-02; `entregas` 2.8.0).** La titularidad la decide un
  operador de backoffice con `VERIFICACION_RESOLVER` que **no es el titular** (`R-DES-08`, también en la base), con su
  segundo factor (acto `VERIFICAR_CUENTA_DESTINO`, atado a la cuenta, sin monto) y una `Idempotency-Key`
  (`POST /cuentas-bancarias/{cuentaId}/verificacion-operador`). Solo una cuenta PENDIENTE y una sola vez: VERIFICADA
  (no cobra hasta que pase el enfriamiento) o RECHAZADA. Queda la decisión (append-only), su fila en la bitácora y el
  evento `entregas.cuenta_destino_verificada|rechazada`.
- **Revisión de una RECHAZADA (P-25b, decisión de Pablo del 2026-12-02, R10-27; `entregas` 2.9.0).** El titular que
  vuelve a registrar la MISMA cuenta rechazada pide su revisión: la cuenta queda `EN_REVISION` (misma cuenta, bitácora y
  evento `entregas.cuenta_destino_revision_pedida`). Puede volver con el banco, el tipo o la moneda corregidos (`entregas`
  6.4.0): se guardan en la misma cuenta y los anteriores quedan en la bitácora. La decide un SEGUNDO operador, distinto del que rechazó (403
  AP-CU18-15, también en la base por `R-DES-08`) y del titular, por la misma operación y con el mismo acto step-up. La
  decisión nueva es otra fila con `revisa_a_id` = la rechazada, que queda intacta; dos revisiones a la vez dejan una.
- **Se decide lo que se vio (`entregas` 7.0.0).** El operador mira primero los datos de la cuenta
  (`GET /cuentas-bancarias/{cuentaId}/verificacion-operador`: banco, tipo, moneda y número enmascarado; la lectura queda
  registrada) y su decisión lleva la huella de lo que miró. Si la cuenta cambió desde entonces, 409 AP-CU18-20: no se decide
  nada y la mira de nuevo. El código con que el titular pide una revisión vale para ese rechazo: después de otro, uno nuevo.
  En una revisión ve además el motivo del rechazo y sobre qué banco, tipo y moneda fue, sin números completos. Lo que no puede
  decidir tampoco se le muestra por decidir: recibe el mismo error que recibiría al decidir.
- **Rechazada sin la decisión de un operador.** La que rechazó el verificador de prueba, o una anterior a guardar la decisión, no
  tiene qué revisar: al volver a registrarla queda `PENDIENTE` y se verifica como la primera vez. Si tiene decisiones y su
  referencia no es ninguna de ellas, queda `RECHAZADA` y la mira soporte: no se podría decidir de ninguna de las dos formas.
- **Aviso al titular (paso 7).** Cada vez que una cuenta rechazada se vuelve a pedir, su titular recibe el aviso
  `CUENTA_DE_COBRO_EN_REVISION`, sin datos de la cuenta y con la salida «¿No fuiste vos?».
- **Si no se puede comprobar el titular.** Cuando `kyc` no contesta, la cuenta no se registra y la respuesta es 503
  AP-CU18-21 (`TITULAR_SIN_COMPROBAR`), para reintentar: nunca `TITULAR_NO_COINCIDE`. Queda la métrica
  `entregas_titularidad_sin_comprobar_total` con su causa.
- **La cola del operador (condición 78, 2026-12-25; `entregas` 7.1.0).** `GET /cuentas-bancarias/por-verificar` lista las
  cuentas PENDIENTE y EN_REVISION, primero la que más espera (`en_espera_desde`: el registro o el pedido de revisión; las
  anteriores a guardar esa fecha no la tienen y salen primero). Trae el titular y el número enmascarado, nunca el documento
  ni el número completo. Las que esa persona no puede decidir también se ven, con el motivo. Cada titular mostrado deja su
  fila en [[registro_acceso_datos]].

## Restricciones aplicables

`R-SEG-01` · `R-SEG-02` · `R-BIL-09` · `R-BIL-17` · `R-AUD-01` · `R-AUD-04` · `R-DES-08`

## Evidencia que deja

[[cuenta_bancaria_beneficiario]] · [[bitacora_evento]] · [[registro_acceso_datos]] ·
`evento_dominio` · [[instrumento_fondeo]]

## Criterios de aceptación

```gherkin
Dado un usuario verificado
Cuando registra una cuenta a su propio nombre
Entonces se guarda numero_cuenta_cifrado y hash_numero_cuenta
Y no existe el número en claro en ninguna columna ni en la bitácora

Dado un usuario que registra una cuenta a nombre de otra persona
Cuando envía el formulario
Entonces se rechaza con TITULAR_NO_COINCIDE

Dada una persona con sesión que dice dónde cobra
Cuando registra una cuenta sin confirmarla con su segundo factor
Entonces se rechaza con AP-CU18-17 y no queda ninguna cuenta
Y confirmada, viendo cuál es, se registra

Dada una cuenta recién verificada
Cuando el usuario intenta retirar dentro de la ventana de enfriamiento
Entonces el retiro se rechaza indicando el tiempo restante

Dada una cuenta principal existente
Cuando se designa otra como principal
Entonces solo una queda con es_principal en true

Dada una cuenta destino PENDIENTE
Cuando un operador de backoffice que no es su titular la verifica con su segundo factor
Entonces la cuenta queda VERIFICADA con la referencia de esa decisión y no cobra hasta que pase el enfriamiento
Y la decisión queda en la bitácora y se anuncia sin datos de la cuenta

Dada una cuenta destino PENDIENTE
Cuando un operador de backoffice que no es su titular la rechaza con su segundo factor
Entonces la cuenta queda RECHAZADA sin enfriamiento y la decisión queda en la bitácora

Dada una cuenta RECHAZADA por un operador
Cuando su titular la vuelve a registrar
Entonces es la misma cuenta y queda EN_REVISION
Y el pedido queda en la bitácora y se anuncia sin datos de la cuenta

Dada una cuenta EN_REVISION que rechazó un operador
Cuando otro operador la verifica con su segundo factor
Entonces la cuenta queda VERIFICADA con enfriamiento
Y la decisión anterior sigue intacta en otra fila

Dada mi cuenta RECHAZADA con el banco mal escrito
Cuando la registro de nuevo con los datos corregidos y mi código
Entonces es la misma cuenta, con los datos nuevos y EN_REVISION
Y lo de antes queda en la bitácora

Dada una cuenta por decidir
Cuando un operador la mira
Entonces ve el banco, el tipo, la moneda y el número enmascarado
Y la lectura queda registrada
Y decide con lo que vio

Dada una cuenta rechazada que su titular corrigió
Cuando otro operador la mira
Entonces ve el motivo del rechazo y los datos que se habían rechazado
Y ningún número completo

Dada una cuenta que rechazó el verificador de prueba
Cuando su titular la corrige con su código
Entonces vuelve a PENDIENTE y el verificador de prueba la toma de nuevo

Dada una cuenta EN_REVISION sin decisión detrás
Cuando un operador la decide
Entonces es su primera decisión y, si la rechaza, el titular puede volver a pedirla

Dada una cuenta VERIFICADA principal y otra RECHAZADA del mismo titular
Cuando corrige la rechazada y otro operador la verifica
Entonces la principal queda igual y la corregida espera su enfriamiento

Dada una cuenta destino PENDIENTE en un ambiente de prueba
Cuando su titular la valida de forma simulada
Entonces la cuenta queda VERIFICADA y principal con el fin del enfriamiento guardado
Y no se escribe ninguna decisión de operador

Dada una cuenta ya validada de forma simulada
Cuando su titular la vuelve a validar
Entonces se devuelve el estado guardado sin una segunda fila en la bitácora

Dada una cuenta principal verificada
Cuando su titular registra otra y la valida de forma simulada
Entonces la nueva queda como única principal y espera su propio enfriamiento

Dada una cuenta destino PENDIENTE cuyo número termina en la terminación rechazada del doble
Cuando su titular la valida de forma simulada
Entonces la cuenta queda RECHAZADA sin enfriamiento y no es principal

Dada una cuenta por verificar
Cuando un operador abre la cola
Entonces queda una fila de lectura por titular mostrado, sin el número ni el nombre

Dado un usuario con una cuenta destino registrada
Cuando consulta su cuenta de cobro desde el perfil
Entonces ve solo el número enmascarado
Y la lectura queda registrada
```

## Ver también

[[CU-11 Retirar saldo]] · [[CU-22 Liquidar y entregar el fondo]] · [[CU-28 Emitir la orden de desembolso y ejecutar el intento]] · [[CU-99 Dar de alta un proveedor de pago y enrutar el cobro]]
