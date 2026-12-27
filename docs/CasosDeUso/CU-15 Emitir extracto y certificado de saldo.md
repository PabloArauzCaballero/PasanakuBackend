---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-15
criticidad: media
actores: [Usuario, Sistema]
normas: [ASFI Consumidor Financiero]
---

# CU-15 — Emitir extracto y certificado de saldo

> **Objetivo.** Poner a disposición del titular la información de su cuenta, con
> integridad verificable, y **dejar constancia de que se puso a disposición**.

## Actores y disparador

- **Actor principal:** titular.
- **Disparadores:** cierre de período (mensual); solicitud del titular; trámite
  ante un tercero que exige certificado.

## Precondiciones

1. La cuenta existe y el solicitante es el titular o está autorizado.
2. El período termina, como mucho, hoy, y dura hasta 366 días.
3. Solo para el certificado: existe el [[saldo_diario_billetera]] de la fecha de corte.

## Flujo principal — extracto

1. Se arma el extracto desde [[movimiento_billetera]]: saldo inicial, cada movimiento
   con el saldo que deja, totales y saldo final. El día es el de La Paz.
2. El saldo es el total de la cuenta, disponible más retenido: una retención no es un
   movimiento. Si el período llega a hoy, el pie dice cuánto está retenido.
3. Se comprueba que inicial + créditos − débitos dé el final, que el libro entero dé el
   saldo que se ve en la app y que nada contradiga al `saldo_diario_billetera` del
   último día, **si existe**. Si algo no coincide, **no se emite** y se avisa.
4. El nombre del titular se le pide a `identidad` y se imprime; ningún otro dato suyo. El
   archivo sale en PDF o CSV, con la cuenta enmascarada, las recargas de prueba
   marcadas y un código de comprobación al azar, escrito y en QR.
5. Antes de entregarlo se crea [[estado_cuenta_billetera]] con los saldos, `hash_archivo`
   y la huella del código. El archivo no se guarda; la fila no se edita.
6. Si lo baja un operador, indica un motivo de una lista y se registra la exportación en
   [[registro_acceso_datos]], en la misma transacción.

## Flujo — comprobar un extracto

1. Quien recibe el documento escanea el QR o escribe el código, sin tener cuenta.
2. Se le dice si es auténtico, cuándo se emitió y de qué período. Nunca de quién es ni
   cuánto dice.
3. Con el archivo a mano, su navegador compara la huella y sabe si fue alterado.

## Flujo principal — certificado de saldo

1. Se toma el saldo a `fecha_corte` desde `saldo_diario_billetera` (no recalculado
   al vuelo).
2. Se crea [[certificado_saldo]] con `folio` único, `hash_documento` y
   `url_documento`.
3. El tercero receptor puede verificar folio + hash contra un endpoint público de
   verificación.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El extracto no cuadra con el saldo diario | Se bloquea la emisión, se abre [[descuadre_custodia]] o [[incidente_operativo]] |
| 1a | Período sin cierres diarios completos | Se emite igual, con la leyenda «incluye días que Contabilidad todavía no cerró»: el cierre lo corre una persona y no puede dejar a nadie sin su extracto (ADR-097; provisorio hasta que lo confirme el dueño) |
| 4b | `identidad` no contesta el nombre del titular | No se emite y se pide intentar más tarde: ningún extracto sale sin nombre |
| 1b | Todo el período es anterior a la apertura | No se emite y se dice qué día se abrió la cuenta, en hora de Bolivia |
| 1c | El período empieza antes de la apertura y termina después | Se emite, y el documento dice qué día se abrió |
| 4a | El período no entra en un PDF | Se rechaza y se sugiere pedirlo por mes o en CSV; nunca se corta |
| — | El código está mal escrito o es inventado | La misma respuesta en los dos casos: no es auténtico |
| — | Cuenta cerrada | El extracto histórico sigue disponible durante el período de conservación |
| 3a | El período pedido tiene reversas posteriores a su cierre | Se emite tal como quedó el período y la reversa figura en su fecha real: **un extracto no se reescribe hacia atrás** |
| — | Se pide el certificado para un trámite con tercero | Se emite a nombre del solicitante con folio y hash verificables en línea, sin exponer movimientos |

## Postcondiciones

- Queda la constancia con la huella del archivo: se puede probar qué se entregó.

## Contrato · `openapi/nucleo-financiero.yaml`

```ts
export const EntradaCU15 = z.object({
  cuentaBilleteraId: z.string().uuid(),
  tipo:   z.enum(['EXTRACTO','CERTIFICADO']),
  desde:  z.string().date().optional(),
  hasta:  z.string().date().optional(),
  fechaCorte: z.string().date().optional(),
}).strict()

export const SalidaCU15 = z.object({
  documentoId: z.string().uuid(),
  folio:  z.string().nullable(),
  urlArchivo: z.string().url(),
  hashArchivo: z.string().length(64),
  saldoFinal:  MontoSchema,
}).strict()

export const ErroresCU15 = {
  PERIODO_SIN_CIERRES: 'AP-CU15-01',
  EXTRACTO_NO_CUADRA: 'AP-CU15-02',
  SIN_PERMISO_SOBRE_LA_CUENTA: 'AP-CU15-03',
  RANGO_INVALIDO: 'AP-CU15-04',
  EXTRACTO_DEMASIADO_LARGO: 'AP-CU15-05',
  FALTA_EL_MOTIVO: 'AP-CU15-06',
  DEMASIADOS_A_LA_VEZ: 'AP-CU15-07',
  TITULAR_NO_DISPONIBLE: 'AP-CU15-08',
  SE_PIDE_A_SOPORTE: 'AP-CU15-09',
  TODAVIA_SIN_CUENTA: 'AP-CU15-10',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_SIN_CIERRES` | Falta el cierre de la fecha de corte del certificado |
| `EXTRACTO_NO_CUADRA` | El libro difiere del saldo de la cuenta o del cierre sellado |
| `SIN_PERMISO_SOBRE_LA_CUENTA` | El solicitante no es el titular ni backoffice |
| `RANGO_INVALIDO` | Fechas al revés, a futuro o más de 366 días |
| `EXTRACTO_DEMASIADO_LARGO` | No entra en un PDF, o tiene más de 50.000 movimientos |
| `FALTA_EL_MOTIVO` | Un operador no dijo por qué baja el extracto de otra persona |
| `DEMASIADOS_A_LA_VEZ` | Ya se están generando dos PDF; se reintenta en segundos |
| `TITULAR_NO_DISPONIBLE` | `identidad` no dio el nombre del titular; se reintenta más tarde |
| `SE_PIDE_A_SOPORTE` | La cuenta no está activa: la persona pide su extracto a soporte |
| `TODAVIA_SIN_CUENTA` | Todo el período es anterior a la apertura de la cuenta; a su dueño le dice qué día se abrió; a un operador, no |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `Extracto.componer` | Arma saldo corrido y totales desde los movimientos; puro |
| Átomo | `CodigoDeComprobacion` | Genera el código, lo lee como lo teclean y da su huella |
| Molécula | `ArmarExtracto` | Lee el libro y contrasta contra la cuenta y el cierre |
| Molécula | `SaldoDiarioRepositorio` | Cierres diarios encadenados |
| Molécula | `DocumentoDeExtracto` | Decide qué lleva el archivo; lo escribe `comun-documentos` |
| Organismo | `CU15EmitirExtracto` | El resumen en pantalla y el certificado |
| Organismo | `CU15DescargarExtracto` | Archivo, constancia y comprobación pública |
| Página | `POST /extractos` · `POST /extractos/comprobacion` | Traducen y delegan, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `extracto.emitido` | Entrega por el canal preferido y archivo con hash | `BILLETERA_VER` |
| `certificado.emitido` | Publicación del folio verificable | — |

## Interfaz

- **App:** *Movimientos → Descargar*: extracto por mes y certificado de saldo con folio.
- **Backoffice:** Emisión de certificados a pedido, con registro de acceso a datos.

## Restricciones aplicables

`R-CON-08` · `R-CTB-21` · `R-AUD-07` · `R-SEG-02`

## Evidencia que deja

[[estado_cuenta_billetera]] · [[certificado_saldo]] · [[registro_acceso_datos]]

## Criterios de aceptación

```gherkin
Dado un período con cierres diarios completos
Cuando se emite el extracto
Entonces saldo_final coincide con el saldo_diario_billetera de la fecha final
Y existe hash_archivo no nulo

Dado un período sin cierre diario
Cuando se emite el extracto
Entonces sale con el saldo que la persona ve en la app

Dado un extracto descargado
Cuando un tercero comprueba su código sin tener cuenta
Entonces sabe que es auténtico, cuándo se emitió y de qué período
Y no sabe de quién es ni cuánto dice

Dado un certificado emitido
Cuando un tercero verifica folio y hash
Entonces el sistema confirma su autenticidad

Dada una diferencia entre el extracto calculado y el saldo diario
Cuando se intenta emitir
Entonces la emisión se bloquea y se registra el descuadre

Dado un operador con permiso delegado de lectura de terceros
Cuando emite el extracto de otra persona
Entonces el servidor deja un rastro de lectura con su origen y sin importes
Y el titular que lee su propio extracto no deja rastro
```

## Ver también

[[CU-50 Conciliar la custodia y verificar el encaje]] · [[CU-52 Atender un reclamo en plazo]] · [[CU-58 Definir, programar y exportar un reporte]]
