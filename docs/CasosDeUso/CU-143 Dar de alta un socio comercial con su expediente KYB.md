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
> expediente aprobado por una persona distinta de la que lo abrió (D11). Lista exacta y plazos a
> confirmar con legal (A2-1): los documentos obligatorios son configuración. Decisión de diseño en
> [[ADR-065 Socios · saldo por socio, roles y portal]].

## Actores y disparador

- **Actor principal:** un operador con `PUBLICIDAD_ANUNCIANTES` en el backoffice.
- **Actores secundarios:** un segundo operador que resuelve; el oficial de cumplimiento que
  resuelve una coincidencia; `identidad` (KYC del representante), `cumplimiento` (cribado) y
  `nucleo-financiero` (cuenta del negocio).
- **Disparador:** un comercio firmó con AportaYa y entregó su documentación.

## Precondiciones

1. El representante legal ya es un [[usuario]] con el KYC aprobado (CU-02, selfie y CI anverso y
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
4. Registra la cuenta del negocio en nucleo-financiero (`registrarCuentaBancariaDeSocio`, ver
   [[CU-149 Retirar el saldo del socio]]) y otro operador la verifica.
5. Pide el cribado (`solicitarCribadoDeSocio` → `cumplimiento.cribarContraparte`): queda un
   [[cribado_contraparte]] sin nombres ni documentos, y su resultado en el expediente.
6. Un operador distinto del que abrió resuelve (`resolverExpedienteDeSocio`, `APROBAR`): el
   servidor verifica documentos, KYC, cribado `SIN_COINCIDENCIA` o `DESCARTADA` y cuenta
   `VERIFICADO`; el expediente pasa a `APROBADO` y el socio a `ACTIVO` en la misma transacción.
   La base lo vuelve a exigir (R-PUB-12).
7. Se publica `publicidad.socio_comercial_activado` por outbox.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | NIT o matrícula ya registrados en otro socio | 409 `AP-CU143-01` |
| 1b | La misma `Idempotency-Key` con otro cuerpo | 422 `AP-CU143-02` |
| 2a | Archivo cuyo tipo real no es PDF, JPEG ni PNG (aunque diga `.pdf`) | 422 `AP-CU143-03`; nada se guarda |
| 2b | Archivo de más de 10 MB | 413 |
| 3a | El usuario no tiene el KYC aprobado | 409 `AP-CU143-04` |
| 3b | identidad, cumplimiento o nucleo-financiero no responden en su timeout | 503 `AP-CU143-08`; nada cambia (falla cerrado) |
| 5a | El cribado da `COINCIDENCIA_POTENCIAL` | El expediente queda `OBSERVADO`; el oficial resuelve con `resolverCribado` y el evento `cumplimiento.cribado_resuelto` lo actualiza |
| 5b | `cribarContraparte` pedido con un token de persona | 403 `AP-CU143-09` |
| 5c | El oficial resuelve dos veces la misma coincidencia | 409 `AP-CU143-10` |
| 5d | Se pide resolver un cribado sin coincidencia | 409 `AP-CU143-11` |
| 6a | Falta un documento, el KYC, el cribado limpio o la cuenta verificada | 409 `AP-CU143-05` con la lista de faltantes |
| 6b | Resuelve quien abrió el expediente | 403 `AP-CU143-06` (R-PUB-12) |
| 6c | El expediente ya está `APROBADO` o `RECHAZADO` | 409 `AP-CU143-07` |

## Postcondiciones

- Socio `ACTIVO` con expediente `APROBADO`, documentos con huella, representante con KYC, cribado
  limpio y cuenta del negocio verificada. Ningún dato de la persona viaja en la URL ni en los logs.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0, prefijo `/socios`: `abrirExpedienteDeSocio`, `listarExpedientesDeSocio`,
`verExpedienteDeSocio`, `subirDocumentoDeSocio`, `descargarDocumentoDeSocio`,
`designarRepresentanteLegal`, `solicitarCribadoDeSocio`, `resolverExpedienteDeSocio`
(`PUBLICIDAD_ANUNCIANTES`). Cumplimiento 1.2.0, prefijo `/cribados`: `cribarContraparte`
(`SERVICIO_PUBLICIDAD`), `consultarCribado`, `resolverCribado` (`OFICIAL_CUMPLIMIENTO`).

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
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DOCUMENTO_DEL_SOCIO_REPETIDO` | El NIT o la matrícula ya son de otro socio |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra operación |
| `ARCHIVO_NO_ADMITIDO` | El tipo real del archivo no es PDF, JPEG ni PNG |
| `REPRESENTANTE_SIN_KYC` | El representante no tiene el KYC aprobado |
| `EXPEDIENTE_INCOMPLETO` | Falta documento, KYC, cribado limpio o cuenta verificada para aprobar |
| `APRUEBA_QUIEN_ABRIO` | Quien abrió el expediente intenta resolverlo |
| `EXPEDIENTE_YA_RESUELTO` | El expediente ya está aprobado o rechazado |
| `DEPENDENCIA_NO_DISPONIBLE` | identidad, cumplimiento o nucleo-financiero no respondieron |
| `SOLO_SERVICIO` | `cribarContraparte` con un token que no es de servicio |
| `CRIBADO_YA_RESUELTO` | La coincidencia ya fue resuelta |
| `NADA_QUE_RESOLVER` | El cribado no tiene una coincidencia potencial |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `TipoRealDeArchivo` | Decide el tipo por los primeros bytes |
| Átomo | `FaltantesDelExpediente` | Lista qué falta para aprobar, con códigos estables |
| Molécula | `ExpedienteKybRepositorio` | Escribe con precondición en la escritura (estado y cuatro ojos) |
| Molécula | `KycPorHttp`, `CribadoPorHttp`, `CuentaDelNegocioPorHttp` | Clientes con timeout y circuit breaker; fallan cerrado |
| Organismo | `CU143AltaDeSocioConKyb` | Orquesta, en una transacción por paso, el expediente y la activación |
| Página | Backoffice «Socios · expedientes» | Bandeja, ficha, documentos, cribado y decisión |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.socio_comercial_activado` (outbox) · `cumplimiento.cribado_resuelto` (outbox, lo consume publicidad idempotente) | Alerta de cumplimiento ante coincidencia (CU-44) | `PUBLICIDAD_ANUNCIANTES` · `SERVICIO_PUBLICIDAD` · `OFICIAL_CUMPLIMIENTO` |

## Interfaz

- **Backoffice:** bandeja de expedientes con su estado y faltantes; ficha con documentos (subida
  con progreso, tipo real), representante, cribado, cuenta y la decisión; el botón «Aprobar» se
  bloquea mientras haya faltantes, y el servidor igual lo rechaza. Errores asociados al campo.

## Restricciones aplicables

`R-PUB-12` (activo solo con expediente aprobado, cuatro ojos) · `R-PUB-13` (un documento vigente
por tipo) · `R-UIF-14` (cribado resuelto con autor y fecha).

## Evidencia que deja

[[expediente_kyb_socio]] · [[documento_socio_comercial]] · [[cribado_contraparte]] ·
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
```

## Ver también

[[CU-144 Cargar el catálogo de un socio]] · [[CU-145 Invitar y administrar a los usuarios del socio]] ·
[[CU-149 Retirar el saldo del socio]]
