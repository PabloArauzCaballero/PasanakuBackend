---
tags:
  - caso-uso
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
codigo: CU-30
criticidad: alta
actores: [Usuario, Sistema]
normas: [ASFI transparencia y consumidor financiero]
---

# CU-30 — Cotizar la comisión antes de operar

> **Objetivo.** Que el usuario vea el número final **antes** de aceptar, y que ese
> número quede guardado con su desglose. El reclamo típico no es "me cobraron de
> más": es "nadie me avisó".

## Actores y disparador

- **Actor principal:** usuario.
- **Disparadores:** va a cobrar su turno, retirar, recargar o unirse a un grupo.

## Precondiciones

1. Existe tarifario aplicable: [[tarifa_congelada_grupo]] si la operación pertenece
   a un grupo, o el resuelto por [[asignacion_tarifario]] en caso contrario.

## Flujo principal

1. Se resuelve el [[concepto_tarifa]] por `hecho_generador_id` y ámbito.
2. Se evalúan las [[regla_tarifa]] por `orden`; gana la primera cuya `condicion`
   coincide con el contexto (monto, tamaño del grupo, canal, nivel de diligencia).
3. Se calcula según `metodo_calculo` sobre `base_calculo`, se aplican
   `monto_minimo` y `monto_maximo`, y se redondea con [[politica_redondeo]].
4. Se calculan impuestos con [[impuesto]] vigente; si
   `precio_incluye_impuesto=true`, el importe mostrado ya es el final (`R-TAR-12`).
5. Se aplican [[campana_promocional]] vigentes con presupuesto disponible (la
   comisión no admite exenciones ni descuentos, D21).
6. Se crea [[cotizacion_comision]] con `monto_base`, `monto_comision`,
   `monto_impuesto`, `monto_total`, `desglose` JSON, `valida_hasta` y
   `clave_idempotencia`.
7. Se muestra al usuario en lenguaje llano y se marca `mostrada_al_usuario_en`; al
   confirmar, `aceptada_en`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | No hay concepto para el hecho | Le falta su tarifa: se rechaza (`AP-CU30-01`) y no se mueve plata. Lo gratuito tiene su concepto, con método `GRATUITO`, y se cotiza en cero |
| 5a | La campaña agotó `presupuesto_maximo` | No se aplica el descuento y la cotización lo refleja |
| 6a | La cotización expiró (`valida_hasta`) | Se recalcula antes de devengar; **nunca se cobra con una cotización vencida** |
| 7a | El usuario no acepta | No hay devengo ni operación |

## Postcondiciones

- Existe evidencia de qué se le mostró al usuario y cuándo.
- El devengo posterior usa exactamente esa cotización (`cotizacion_id`).

## Contrato · `openapi/tarifas.yaml`

```ts
export const EntradaCU30 = z.object({
  hechoGenerador: z.string().max(40),
  referencia: z.object({ tipo: z.string(), id: z.string().uuid() }),
  montoBase: MontoSchema,
  grupoId: z.string().uuid().optional(),
}).strict()

export const SalidaCU30 = z.object({
  cotizacionId: z.string().uuid(),
  montoBase: MontoSchema,
  montoComision: MontoSchema,
  montoImpuesto: MontoSchema,
  montoTotal: MontoSchema,
  desglose: z.array(z.object({ concepto: z.string(), detalle: z.string(), monto: MontoSchema })),
  validaHasta: z.string().datetime(),
}).strict()

export const ErroresCU30 = {
  SIN_CONCEPTO_APLICABLE: 'AP-CU30-01',
  TARIFARIO_NO_RESUELTO: 'AP-CU30-02',
  COTIZACION_VENCIDA: 'AP-CU30-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_CONCEPTO_APLICABLE` | A esa operación le falta su tarifa: no se cotiza ni se hace |
| `TARIFARIO_NO_RESUELTO` | No se pudo determinar el tarifario del ámbito |
| `COTIZACION_VENCIDA` | Se intentó devengar con una cotización expirada |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `resolverConcepto` | Elige el concepto por hecho y ámbito; puro |
| Átomo | `calcularComision` | Aplica método, escalones, piso, techo y redondeo; puro |
| Átomo | `calcularImpuestos` | IVA e IT sobre la base, según el concepto |
| Molécula | `TarifarioRepositorio` | Tarifario vigente o snapshot congelado del grupo |
| Molécula | `CotizacionRepositorio` | Guarda el cálculo con su desglose |
| Organismo | `CU30CotizarComision` | Calcula y persiste la cotización mostrada al usuario |
| Página | `POST /comisiones/cotizaciones` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `comision.cotizada` | Nada: es previa a la operación | `BILLETERA_VER` |

## Interfaz

- **App:** El costo aparece antes de confirmar, con impuestos incluidos y su desglose.
- **Backoffice:** Simulador de tarifas para atención al cliente.

## Restricciones aplicables

`R-TAR-01` · `R-TAR-03` · `R-TAR-07` · `R-TAR-12` · `R-TAR-21` · `R-TAR-23` · `R-TAR-28` · `R-TAR-29` · `R-TAR-32` · `R-CON-07`

## Evidencia que deja

[[cotizacion_comision]] · [[concepto_tarifa]] · [[regla_tarifa]] ·
[[aplicacion_promocion]] (si aplica)

## Criterios de aceptación

```gherkin
Dada una bolsa de Bs 6.000 y un concepto de 0,3% con piso 10 y techo 50
Cuando se cotiza
Entonces monto_comision es 18,00 redondeado según la política

Dada una bolsa de Bs 1.000 con el mismo concepto
Cuando se cotiza
Entonces monto_comision es 10,00 (piso aplicado)

Dada una operación sin su concepto en el tarifario
Cuando se cotiza
Entonces se rechaza con AP-CU30-01 y no se dice que sea gratuita
Y no queda ninguna cotización

Dada una cotización vencida
Cuando se intenta devengar con ella
Entonces se rechaza y se recalcula

# D29 · tipo de cambio oficial del BCB
Dada la cotización oficial del BCB descargada con su URL, fecha y hora
Cuando se cotiza un importe en dólares en un tarifario en bolivianos
Entonces se convierte con ese tipo de cambio y el desglose lo registra con su fecha y su fuente

Dada una cotización oficial vencida
Cuando se cotiza un importe en dólares
Entonces se rechaza con AP-CU30-05 y no se inventa un valor

# Condición 102 · carga manual de la cotización
Dado un día sin cotización oficial
Cuando una persona de Tesorería pide una con su fuente y otra la autoriza
Entonces queda cargada para ese día con las dos firmas

Dada una cotización manual ya cargada
Cuando llega la oficial del mismo día
Entonces entra igual y para cobrar comisiones se usa solo la oficial

Dada una cotización manual que se aparta mucho de la última oficial
Cuando otra persona la autoriza sin explicar por qué
Entonces se rechaza y no rige; con el motivo, queda guardado

Dada una cotización manual equivocada ya autorizada
Cuando una persona pide corregirla y otra la autoriza
Entonces rige la nueva y la anterior queda guardada como reemplazada

# Decisión del dueño 2026-12-30 · se retira la comisión del cobro por QR de la cuota
Dado un tarifario con un concepto porcentual sobre la cuota
Cuando se cotiza la cuota
Entonces aun con un concepto porcentual publicado sobre la cuota, la cotizacion sale en cero y sin impuesto
```

### Tipo de cambio oficial (D29)

Cuando el importe viene en otra moneda que la del tarifario se convierte con la cotización **oficial del BCB**
guardada en `catalogo.tipo_cambio` (`fuente = 'BCB'`), con su `fuente_url`, su `fecha` y la hora de la descarga
(`cargado_en`). La carga no es de este caso de uso: la hace la tarea diaria `CotizacionOficialDiaria` (08:00 y 12:00,
hora de La Paz) descargando la portada del BCB. Si la página no responde, cambia de forma o trae un valor que no es un
decimal simple, **no se inventa nada**: la tarea alerta (`ALERTA D29` en el log y
`aportaya.tarifas.tipo_cambio_bcb.alertas`) y la cotización anterior sigue valiendo hasta vencer
(`aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias`, valor propuesto, a confirmar). Sin cotización vigente la
conversión responde `AP-CU30-05`. Solo se carga el par que el BCB publica, USD → BOB: el inverso no es oficial y no
se deriva.

**Carga manual (condición 102, R-TAR-28).** Si un día falta la oficial, una persona de Tesorería pide cargar el valor
([[cotizacion_manual]]) con su fuente a la vista y otra lo autoriza o lo rechaza con motivo. Autorizado, queda en el catálogo con fuente `MANUAL` y sirve para
medir operaciones en bolivianos ([[CU-41 Detectar umbral y registrar formulario PCC-01]]). No sirve para cobrar comisiones. Si la
oficial llega después, conviven, rige la oficial y se vuelve a medir con ella. Rechazos: `AP-CU30-08` (ese día ya tiene la oficial), `AP-CU30-09` (fecha futura o
muy vieja), `AP-CU30-10` (la misma persona), `AP-CU30-11` (no existe o ya se resolvió), `AP-CU30-12` (ese día ya tiene un pedido) y `AP-CU30-13` (falta el motivo).

Si el valor se aparta de la última oficial más de lo configurado (`aportaya.tarifas.tipo-cambio.manual.desvio-maximo-porciento`, 10 %,
**provisorio** hasta que lo fije Cumplimiento), o si no hay ninguna oficial, quien autoriza tiene que escribir por qué es correcto. Una
manual equivocada **se corrige con otra**, también entre dos personas y con motivo: la anterior queda `REEMPLAZADA`, no se borra, y lo que
se midió con ella se vuelve a medir ([[CU-41 Detectar umbral y registrar formulario PCC-01]]). Se puede corregir aunque hayan pasado los días o haya llegado la oficial.

**De quién es la cotización (R-TAR-23, 2026-12-25).** Es de la cuenta que la pide. Con la misma referencia y la misma
clave, otra cuenta obtiene la suya: no recibe la ajena ni la traba. La misma cuenta que repite la clave con otro importe,
hecho o tarifario recibe 409 `AP-CU30-07`.

## Ver también

[[CU-31 Devengar y cobrar la comisión]] · [[CU-34 Publicar un tarifario nuevo con preaviso]] · [[CU-36 Segmentar comercialmente y aplicar precio diferenciado]]
