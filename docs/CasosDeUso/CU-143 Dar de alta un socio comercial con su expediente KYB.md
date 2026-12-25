---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-143
criticidad: alta
actores: [Operaciones, Oficial de cumplimiento, Sistema]
normas: [UIF debida diligencia (KYB/KYP), Regla 90.5 (identidad y listas), Regla 91.3.3 (cuenta verificada), D11]
---

# CU-143 — Dar de alta un socio comercial con su expediente KYB

> **Objetivo.** Que Operaciones dé de alta a un socio (un comercio) con el paquete estándar de
> Bolivia —NIT, matrícula SEPREC, razón social, domicilio legal, poder y CI del representante,
> cuenta bancaria del negocio y control en listas— y que el socio quede `ACTIVO` **solo** con el
> expediente aprobado por una persona que no cargó nada en él (D11, R-PUB-30). Lista exacta y plazos a
> confirmar con legal (A2-1): los documentos obligatorios son configuración. Decisión de diseño en
> [[ADR-065 Socios · saldo por socio, roles y portal]].

## Actores y disparador

- **Actor principal:** un operador con `PUBLICIDAD_ANUNCIANTES` en el backoffice.
- **Actores secundarios:** un segundo operador que resuelve; el oficial de cumplimiento que
  resuelve una coincidencia; `identidad` (KYC del representante), `cumplimiento` (cribado) y
  `nucleo-financiero` (cuenta del negocio).
- **Disparador:** un comercio firmó con AportaYa y entregó su documentación.

## Precondiciones

1. El representante legal ya es un [[usuario]] —se lo busca por su correo— con el KYC aprobado (CU-02, selfie y CI anverso y
   reverso por el flujo existente de identidad).
2. Los documentos obligatorios están configurados en `aportaya.socios.kyb.documentos-obligatorios`.

## Flujo principal

1. El operador abre el expediente (`abrirExpedienteDeSocio`): nace el [[socio_comercial]]
   `POSTULADO` con NIT, matrícula, razón social y domicilio legal, y su [[expediente_kyb_socio]]
   `BORRADOR` con `abierto_por`.
2. Sube los documentos (`subirDocumentoDeSocio`): cada [[documento_socio_comercial]] va al almacén
   privado (ADR-034) con su tipo real por los primeros bytes y su huella SHA-256; uno vigente por
   tipo (R-PUB-13).
3. Designa al representante legal (`designarRepresentanteLegal`): publicidad consulta a identidad
   `consultarNivelKyc`; con KYC aprobado guarda `representante_legal_id` y
   `kyc_representante_aprobado`.
4. Declara a los beneficiarios finales (`declararBeneficiariosFinales`) en el orden del D.S. 4904,
   art. 17: quien tiene al menos el umbral de participación (configurable, 20 %); si nadie, quien
   controla; si nadie, el máximo cargo gerencial. La base valida la suma (R-PUB-34).
5. Registra la cuenta del negocio en nucleo-financiero (`registrarCuentaBancariaDeSocio`, ver
   [[CU-149 Retirar el saldo del socio]]) y otro operador la verifica.
6. Pide el cribado (`solicitarCribadoDeSocio` → `cumplimiento.cribarContraparte`) de la empresa con su
   representante y de cada beneficiario: quedan [[cribado_contraparte]] sin nombres ni documentos.
7. Avisa que está listo (`enviarExpedienteARevision`): si falta algo de la carga, el servidor lo lista.
8. Un operador que no cargó nada del expediente resuelve (`resolverExpedienteDeSocio`, `APROBAR`) sobre
   la versión que está mirando: el servidor verifica documentos, KYC, cribados limpios, beneficiarios y
   cuenta `VERIFICADO`; el expediente pasa a `APROBADO` y el socio a `ACTIVO` en la misma transacción.
   La base lo vuelve a exigir (R-PUB-12, R-PUB-30).
9. Se publica `publicidad.socio_comercial_activado` por outbox y sigue el paso de paquete
   ([[CU-175 Definir paquetes y habilitárselos a un socio]]).

En cualquier momento antes de resolver se corrigen los datos (`editarExpedienteDeSocio`). Cambiar la
razón social o el NIT anula los cribados: cubrían a otra empresa.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | NIT o matrícula ya registrados en otro socio | 409 `AP-CU143-01` |
| 1b | La misma `Idempotency-Key` con otro cuerpo | 422 `AP-CU143-02` |
| 2a | Archivo cuyo tipo real no es PDF, JPEG ni PNG (aunque diga `.pdf`) | 422 `AP-CU143-03`; nada se guarda |
| 2b | Archivo de más de 10 MB | 413 |
| 2c | El operador quiere bajar el poder o un documento suelto | 403 `AP-CU143-18`: ve que está presentado y su estado. Lo abre el oficial de Cumplimiento, con motivo y rastro (`abrirDocumentoReservadoDeSocio`). El NIT y la matrícula sí los baja |
| 3a | El usuario no tiene el KYC aprobado | 409 `AP-CU143-04` |
| 3b | identidad, cumplimiento o nucleo-financiero no responden en su timeout | 503 `AP-CU143-08`; nada cambia (falla cerrado) |
| 4a | La declaración no respeta el orden, el umbral o suma más de 100 | 422 `AP-CU143-14` |
| 6a | El cribado da `COINCIDENCIA_POTENCIAL` | El expediente queda `OBSERVADO`; el oficial la ve en su bandeja, mira el alta y la descarta o la confirma con motivo y evidencia (`resolverCribado`); el evento `cumplimiento.cribado_resuelto` lo actualiza |
| 6a.1 | Al oficial no le alcanza lo que hay | Pide datos de una lista cerrada (`pedirDatosDeCribado`): la coincidencia sigue pendiente y el expediente queda `OBSERVADO` diciendo qué falta, nunca por qué |
| 6a.2 | El oficial abrió, cargó o envió ese expediente, o es dueño, representante o usuario activo del negocio | 403 `AP-CU143-15`; la resuelve otra persona. Si no se puede saber quién intervino, 503 y nada cambia |
| 6a.3 | El oficial la confirma | El negocio queda frenado (R-PUB-35): no se aprueba ni vende. Cambiar al dueño, al representante o los datos no la borra: el control nuevo se suma y quien aprueba ve los dos |
| 6a.4 | El oficial levanta el freno (`liberarCribado`) | Con motivo y evidencia, y otra persona que la que la confirmó (si no, 403 `AP-CU143-15`); la coincidencia sigue confirmada y liberada, con quién y cuándo. Sin segunda persona, el negocio sigue frenado. Sin confirmar, o ya liberada por otro, 409 `AP-CU143-16` |
| 6a.10 | El aviso de Cumplimiento llega antes de que publicidad anote ese control | No se da por atendido: se reintenta y, si el control nunca aparece, queda en la cola de fallos con su alarma. No se inventa un control. Si el control ya no es el vigente, se atiende sin tocar el expediente |
| 6a.11 | Ese aviso es una confirmación | El negocio queda frenado en el acto con una marca «por aclarar» ([[coincidencia_por_aclarar]]), visible en la bandeja de Cumplimiento. Se levanta sola si aparece el control y su resultado, pedido después, es negativo; si aparece confirmado, frena el control. A mano la libera otra persona de Cumplimiento |
| 6a.12 | nucleo-financiero pregunta si puede salir plata de un negocio que acá figura libre | Se confirma en el momento con cumplimiento (`consultarFrenoDeContraparte`); si dice otra cosa o no contesta, 503 `AP-CU143-08` y no sale nada hasta poder confirmarlo |
| 6a.5 | Quien va a decidir se llama igual que un dueño declarado (sin contar tildes, orden ni partículas) | No decide todavía: 403, y se abre un caso (`posible_vinculo_negocio`) que resuelve otra persona de Cumplimiento con el documento (`resolverPosibleVinculo`). Si es otra persona, puede decidir; si es la misma, no decide nada de ningún negocio que declare ese documento |
| 6a.6 | Se llama parecido (un nombre y un apellido, con errores de tipeo) | Puede decidir y se abre el caso para revisarlo |
| 6a.7 | Dos personas del equipo se llaman como la dueña | Dos casos: el de una no resuelve ni bloquea el de la otra. Cada una ve el suyo |
| 6a.8 | El caso lo intenta resolver su propia persona, quien cargó el alta, alguien del negocio o quien tiene un caso propio ahí | 403 `AP-CU143-15`. Si no queda un oficial libre, lo resuelve el supervisor de Cumplimiento |
| 6a.9 | El caso ya lo resolvió otra persona | 409 `AP-CU143-17` |
| 6b | `cribarContraparte` pedido con un token de persona | 403 `AP-CU143-09` |
| 6c | El oficial resuelve dos veces la misma coincidencia | 409 `AP-CU143-10` |
| 6d | Se pide resolver un cribado sin coincidencia | 409 `AP-CU143-11` |
| 8a | Falta un documento, el KYC, los beneficiarios, un cribado limpio o la cuenta verificada | 409 `AP-CU143-05` con la lista de faltantes |
| 8b | Resuelve quien abrió el expediente o cargó algo en él, quien es parte del negocio, o quien resolvió o liberó una coincidencia suya | 403 `AP-CU143-06` (R-PUB-12, R-PUB-30, R-PUB-35) |
| 8c | El expediente ya está `APROBADO` o `RECHAZADO` | 409 `AP-CU143-07` |
| 8d | Otra persona cambió el expediente, o reemplazó un documento, mientras se editaba o se decidía | 409 `AP-CU143-13`; nada se pisa y la pantalla ofrece ver lo nuevo |

## Postcondiciones

- Socio `ACTIVO` con expediente `APROBADO`, documentos con huella, representante con KYC, cribado
  limpio y cuenta del negocio verificada. Ningún dato de la persona viaja en la URL ni en los logs.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0, prefijo `/socios`: `abrirExpedienteDeSocio`, `listarExpedientesDeSocio`,
`verExpedienteDeSocio`, `subirDocumentoDeSocio`, `descargarDocumentoDeSocio`,
`designarRepresentanteLegal`, `solicitarCribadoDeSocio`, `resolverExpedienteDeSocio`
(`PUBLICIDAD_ANUNCIANTES`). Publicidad 3.0.0 (E7) suma `editarExpedienteDeSocio`,
`declararBeneficiariosFinales` y `enviarExpedienteARevision`, todos con la `version` leída. `listarCoincidenciasDeSocios` y `verCoincidenciaDeSocio` (`OFICIAL_CUMPLIMIENTO`); `listarPosiblesVinculos` y `resolverPosibleVinculo` (también `SUPERVISOR_CUMPLIMIENTO`). `consultarFrenoDelSocio` (`SERVICIO_NUCLEO_FINANCIERO`).
Cumplimiento 3.0.0, prefijo `/cribados`: `cribarContraparte` (`SERVICIO_PUBLICIDAD`), `consultarCribado`,
`resolverCribado`, `pedirDatosDeCribado` y `liberarCribado` (`OFICIAL_CUMPLIMIENTO`). Sus pruebas viven en ese servicio (`CU143DecidirCoincidenciaTest`):
un oficial ajeno al expediente descarta y queda quién, cuándo, por qué y con qué evidencia; si pide datos, la
coincidencia sigue pendiente y viaja qué falta, no por qué.

```ts
export const EntradaCU143 = z.object({
  razonSocial: z.string().min(2).max(150),
  nit: z.string().regex(/^\d{5,15}$/),
  matriculaSeprec: z.string().min(3).max(30),
  domicilioLegal: z.string().min(5).max(250),
  rubro: z.string().max(60).nullable().optional(),
  categoriaPrincipal: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/).nullable().optional(),
  emailContacto: z.string().email().max(120),
  telefonoContacto: z.string().regex(/^\+?\d{7,15}$/).nullable().optional(),
}).strict()

export const ErroresCU143 = {
  DOCUMENTO_DEL_SOCIO_REPETIDO: 'AP-CU143-01',
  CLAVE_DE_OTRA_OPERACION: 'AP-CU143-02',
  ARCHIVO_NO_ADMITIDO: 'AP-CU143-03',
  REPRESENTANTE_SIN_KYC: 'AP-CU143-04',
  EXPEDIENTE_INCOMPLETO: 'AP-CU143-05',
  APRUEBA_QUIEN_ABRIO: 'AP-CU143-06',
  EXPEDIENTE_YA_RESUELTO: 'AP-CU143-07',
  DEPENDENCIA_NO_DISPONIBLE: 'AP-CU143-08',
  SOLO_SERVICIO: 'AP-CU143-09',
  CRIBADO_YA_RESUELTO: 'AP-CU143-10',
  NADA_QUE_RESOLVER: 'AP-CU143-11',
  REPRESENTANTE_SIN_NOMBRE: 'AP-CU143-12',
  VERSION_DESACTUALIZADA: 'AP-CU143-13',
  BENEFICIARIOS_INVALIDOS: 'AP-CU143-14',
  INTERVINO_EN_EL_EXPEDIENTE: 'AP-CU143-15',
  NADA_QUE_LIBERAR: 'AP-CU143-16',
  POSIBLE_VINCULO_YA_RESUELTO: 'AP-CU143-17',
  DOCUMENTO_RESERVADO: 'AP-CU143-18',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DOCUMENTO_DEL_SOCIO_REPETIDO` | El NIT o la matrícula ya son de otro socio |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra operación |
| `ARCHIVO_NO_ADMITIDO` | El tipo real del archivo no es PDF, JPEG ni PNG |
| `REPRESENTANTE_SIN_KYC` | El representante no tiene el KYC aprobado |
| `EXPEDIENTE_INCOMPLETO` | Falta documento, KYC, cribado limpio o cuenta verificada para aprobar |
| `APRUEBA_QUIEN_ABRIO` | Lo resuelve quien lo abrió o cargó, quien es parte del negocio o quien resolvió su coincidencia |
| `EXPEDIENTE_YA_RESUELTO` | El expediente ya está aprobado o rechazado |
| `DEPENDENCIA_NO_DISPONIBLE` | identidad, cumplimiento o nucleo-financiero no respondieron |
| `SOLO_SERVICIO` | `cribarContraparte` con un token que no es de servicio |
| `CRIBADO_YA_RESUELTO` | La coincidencia ya fue resuelta |
| `NADA_QUE_RESOLVER` | El cribado no tiene una coincidencia potencial |
| `REPRESENTANTE_SIN_NOMBRE` | cumplimiento recibió a una persona sin nombre: no se da por limpio a quien no se cotejó |
| `VERSION_DESACTUALIZADA` | Otra persona cambió el expediente mientras se editaba |
| `BENEFICIARIOS_INVALIDOS` | La declaración no cumple la cascada del D.S. 4904, art. 17 |
| `INTERVINO_EN_EL_EXPEDIENTE` | Quien abrió, cargó o envió el expediente, o es parte del negocio, intenta resolver o liberar su coincidencia |
| `NADA_QUE_LIBERAR` | La coincidencia no está confirmada o ya la liberó otra persona |
| `DOCUMENTO_RESERVADO` | El poder o un documento suelto puede traer la cédula de una persona: lo abre Cumplimiento, con motivo |
| `POSIBLE_VINCULO_YA_RESUELTO` | Otra persona ya dijo si quien es del equipo es la dueña declarada |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `TipoRealDeArchivo` | Decide el tipo por los primeros bytes |
| Átomo | `FaltantesDelExpediente` | Lista qué falta para aprobar, con códigos estables |
| Molécula | `ExpedienteKybRepositorio` | Escribe con precondición en la escritura (estado y cuatro ojos) |
| Molécula | `KycPorHttp`, `CribadoPorHttp`, `CuentaDelNegocioPorHttp` | Clientes con timeout y circuit breaker; fallan cerrado |
| Átomo | `BeneficiarioFinal`, `PasoDelAlta` | La cascada de beneficiarios y en qué paso está el alta |
| Organismo | `CU143AltaDeSocioConKyb` | Abre y resuelve, con la activación en la misma transacción |
| Átomo | `NombreDePersona` | Cuánto se parece un nombre al de un dueño declarado: igual, parecido o nada |
| Molécula | `ControlesEnListasRepositorio` | Todos los controles del negocio, no solo el vigente |
| Organismo | `PartesDelNegocio` | Si quien va a decidir es dueño, representante o usuario del negocio |
| Organismo | `PosiblesVinculos` | La bandeja y la resolución de quién del equipo es dueño de un negocio |
| Organismo | `CargarExpediente`, `CribarExpediente` | Editar, representante, beneficiarios, revisión y cribados |
| Página | Backoffice «Socios · expedientes» | Bandeja, ficha, documentos, cribado y decisión |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.socio_comercial_activado`, `publicidad.socio_frenado` y `publicidad.socio_liberado` (outbox) · `cumplimiento.cribado_resuelto`, `cumplimiento.cribado_liberado` y `cumplimiento.cribado_datos_pedidos` (outbox, los consume publicidad idempotente) | Alerta de cumplimiento ante coincidencia (CU-44) | `PUBLICIDAD_ANUNCIANTES` · `SERVICIO_PUBLICIDAD` · `OFICIAL_CUMPLIMIENTO` |

## Interfaz

- **Backoffice:** bandeja de expedientes con su paso y un asistente único: datos, documentos,
  representante y beneficiarios, cuenta y cribado, decisión, paquete y accesos. El avance vive en el
  servidor: se retoma desde otra máquina. «Aprobar» se bloquea mientras falte algo, y el servidor igual
  lo rechaza. Errores asociados al campo.

## Restricciones aplicables

`R-PUB-12` (activo solo con expediente aprobado, cuatro ojos) · `R-PUB-13` (un documento vigente
por tipo) · `R-PUB-30` (quien cargó no aprueba) · `R-PUB-34` (beneficiarios finales) · `R-PUB-35` (una confirmada frena al negocio; quien es parte no decide) · `R-UIF-14` (cribado resuelto con autor y fecha).

## Evidencia que deja

[[expediente_kyb_socio]] · [[actuacion_expediente_kyb]] · [[coincidencia_por_aclarar]] · [[representante_legal_anterior]] · [[beneficiario_final_socio]] · [[cribado_de_socio]] ·
[[posible_vinculo_negocio]] · [[documento_socio_comercial]] · [[cribado_contraparte]] ·
[[socio_comercial]] · [[representante_socio_comercial]].

## Criterios de aceptación

```gherkin
Dado un expediente con documentos, representante con KYC, cribado SIN_COINCIDENCIA y cuenta verificada
Cuando un operador distinto del que lo abrió lo aprueba
Entonces el expediente queda APROBADO y el socio ACTIVO

Dado un expediente cuyo cribado dio COINCIDENCIA_POTENCIAL
Cuando el operador intenta aprobarlo
Entonces recibe 409 AP-CU143-05 y el socio sigue POSTULADO

Dado un expediente abierto por un operador
Cuando ese mismo operador intenta aprobarlo
Entonces recibe 403 AP-CU143-06 y nada cambia

Dado un archivo PDF renombrado como imagen o una imagen renombrada como PDF con contenido ejecutable
Cuando el operador lo sube al expediente
Entonces recibe 422 AP-CU143-03 y no queda ningún documento

Dado un expediente que otra persona cambió después de abrirlo
Cuando guardo mis cambios sobre la versión vieja
Entonces recibo 409 AP-CU143-13 y lo de la otra persona no se pisa

Dado un operador que subió un documento de un expediente que abrió otra persona
Cuando intenta aprobarlo
Entonces recibe 403 AP-CU143-06, y un UPDATE directo lo rechaza la base (R-PUB-30)

Dado un expediente completo y cribado
Cuando el operador corrige la razón social o el NIT
Entonces hay que cribar de nuevo a la empresa y a sus beneficiarios; corregir el domicilio no lo pide

Dado un representante con cuenta
Cuando el operador lo designa por su correo
Entonces queda designado con su KYC, y si nadie tiene ese correo recibe 404

Dado un negocio y su beneficiaria con coincidencia
Cuando el oficial abre la bandeja
Entonces ve las dos, sin el documento entero

Dado una persona del equipo que se llama igual que la dueña declarada
Cuando consulta antes que la dueña verdadera
Entonces cada una tiene su propio caso y ninguna decide hasta que Cumplimiento lo resuelva
```

## Ver también

[[CU-144 Cargar el catálogo de un socio]] · [[CU-145 Invitar y administrar a los usuarios del socio]] ·
[[CU-149 Retirar el saldo del socio]] ·
[[CU-175 Definir paquetes y habilitárselos a un socio]]
