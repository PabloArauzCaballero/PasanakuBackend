---
tags:
  - caso-uso
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
codigo: CU-34
criticidad: alta
actores: [Producto, Directorio, Sistema]
normas: [ASFI Consumidor Financiero — transparencia y preaviso]
---

# CU-34 — Publicar un tarifario nuevo con preaviso

> **Objetivo.** Cambiar precios **sin desplegar código** y sin sorprender a nadie:
> versión nueva, simulación, aprobación, preaviso, publicación y entrada en
> vigencia; con el precio de los grupos en curso intacto.

## Actores y disparador

- **Actores:** producto (propone), Directorio o comité (aprueba), sistema (publica
  y notifica).
- **Disparador:** decisión comercial o cambio normativo.

## Precondiciones

1. Existe un [[tarifario]] `VIGENTE` que será sustituido.

## Flujo principal

1. Se clona el tarifario vigente como versión N+1 en estado `BORRADOR` y se editan
   los [[concepto_tarifa]] y [[regla_tarifa]] necesarios.
2. Se corre [[CU-30 Cotizar la comisión antes de operar]] en modo simulación sobre
   la historia real: se guarda [[simulacion_tarifa]] con
   `delta_ingreso_estimado` y `usuarios_impactados`.
3. Se aprueba en comité: [[acta_comite]] y `tarifario.aprobado_por` +
   `acta_aprobacion`.
4. Se crea [[cambio_tarifario]] con `tipo_cambio`. Si es `INCREMENTO` o
   `NUEVO_CONCEPTO`, `requiere_preaviso=true` y `dias_preaviso` conforme a la
   norma (`R-TAR-08`).
5. El tarifario pasa a `EN_PREAVISO`; se notifica por los canales registrados y se
   guardan `fecha_aviso`, `canal_aviso`, `usuarios_notificados` y `precios_avisados`: los
   precios, tramos, impuestos, moneda y redondeo que se avisaron. Desde ahí la versión no
   se edita (`R-TAR-02`), y la fecha, el tipo y los días del aviso tampoco (`R-TAR-08`).

   Con `TARIFAS_PREAVISO_DESDE_CONSTANCIA` encendido (apagado hasta que `notificaciones` envíe el aviso), publicar no es
   haber avisado: `fecha_aviso` y `usuarios_notificados` se anotan cuando consta que el aviso quedó en la bandeja de la
   última persona, el plazo se cuenta desde esa hora y la vigencia solo se corre hacia más tarde.
6. Se publica el documento: [[documento_publicado]] `tipo='TARIFARIO'` con
   `url_publica`, `hash_documento` y `vigente_desde`.
7. Cumplido el preaviso, el tarifario pasa a `VIGENTE` y el anterior a
   `SUSTITUIDO` **sin borrarse** (`R-TAR-01`, `R-TAR-02`). Lo pone en vigencia **otra persona** que quien lo
   publicó, y queda escrito quién fue (`R-TAR-30`).
8. Los grupos con [[tarifa_congelada_grupo]] siguen con su snapshot (`R-TAR-07`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 4a | Se intenta activar sin cumplir el preaviso | La transición a `VIGENTE` se rechaza |
| 5b | El envío falla, no llegó a todos o no tuvo a quién llegar | El preaviso no empieza: el tarifario nuevo no puede pasar a `VIGENTE` |
| 4c | Lo intenta poner en vigencia quien lo publicó | Se rechaza y el tarifario sigue en preaviso (`R-TAR-30`) |
| 4b | Reducción de comisiones | Puede entrar en vigencia sin preaviso, pero igual se publica y se registra |
| 4c | Se publicó sin preaviso y cobra más, o algo nuevo, respecto de la versión que rige (por ejemplo, rebaja una versión que todavía no entró) | `AP-CU34-01`: se publica como `INCREMENTO`, con su preaviso, o espera a que entre la anterior |
| 4d | Hay que corregir una versión ya avisada | Vuelve a `BORRADOR`, pierde su aviso, se corrige y se avisa otra vez: el plazo arranca de nuevo. Pasos en `docs/operacion/corregir-tarifario-en-preaviso.md` |
| 4e | Lo que va a entrar cobra más de lo que se avisó (por ejemplo, subió un impuesto que se suma) | `AP-CU34-01`: hace falta un aviso nuevo |
| 4f | Se edita una versión a la vez que se la avisa o se la pone en vigencia | La segunda operación espera a la primera y se resuelve con lo que ella dejó |
| 5a | El cambio habilita rescisión sin costo | `permite_rescision_sin_costo=true`; el usuario puede cerrar su cuenta sin cargos ([[CU-16 Cerrar billetera y devolver saldo]]) |
| 7a | Se detecta un error después de publicar | No se edita: se emite la versión N+2 con la corrección |

## Postcondiciones

- Nunca hay dos tarifarios vigentes solapados para el mismo ámbito.
- Se puede probar qué se cobraba en cualquier fecha pasada y que se avisó.

## Contrato · `openapi/tarifas.yaml`

```ts
export const EntradaCU34 = z.object({
  tarifarioBaseId: z.string().uuid(),
  cambios: z.array(z.object({ conceptoCodigo: z.string(), campo: z.string(), valor: z.string() })),
  tipoCambio: z.enum(['INCREMENTO','REDUCCION','NUEVO_CONCEPTO','ELIMINACION']),
  diasPreaviso: z.number().int().min(0).max(90),
  aprobadoPor: z.string().uuid(),
  actaComiteId: z.string().uuid(),
}).strict()

export const SalidaCU34 = z.object({
  tarifarioNuevoId: z.string().uuid(),
  version: z.number().int(),
  estado: z.enum(['BORRADOR','EN_PREAVISO','VIGENTE']),
  simulacion: z.object({ deltaIngreso: MontoSchema, usuariosImpactados: z.number().int() }),
  entraEnVigencia: z.string().datetime(),
}).strict()

export const ErroresCU34 = {
  PREAVISO_NO_CUMPLIDO: 'AP-CU34-01',
  TARIFARIO_VIGENTE_INMUTABLE: 'AP-CU34-02',
  SIN_ACTA_DE_APROBACION: 'AP-CU34-03',
  VIGENCIAS_SOLAPADAS: 'AP-CU34-04',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU34-05',
  APROBADOR_EN_EL_CUERPO: 'AP-CU34-06',
  VERSION_SIGUIENTE_EXISTENTE: 'AP-CU34-07',
  VERSION_INCOMPLETA: 'AP-CU34-08',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PREAVISO_NO_CUMPLIDO` | Falta el plazo de aviso para un incremento, o cobra más que la que rige sin aviso, o más de lo que se avisó (R-TAR-08). Otra moneda cuenta como suba; un concepto nuevo gratuito, no |
| `TARIFARIO_VIGENTE_INMUTABLE` | Se intentó editar uno ya vigente (R-TAR-02) |
| `SIN_ACTA_DE_APROBACION` | Falta el acta del comité (R-LIC-03) |
| `VIGENCIAS_SOLAPADAS` | Ya hay un tarifario vigente en ese rango (R-TAR-01) |
| `FILTRO_DE_LISTADO_INVALIDO` | El historial recibió un estado desconocido, o `antesDe` sin `antesDeId` (o al revés) |
| `APROBADOR_EN_EL_CUERPO` | Reservado: desde la 2.0.0 el aprobador inventado en el cuerpo es 400 AP-VAL-02 |
| `VERSION_SIGUIENTE_EXISTENTE` | La versión base ya tiene una posterior: se publica desde la última |
| `VERSION_INCOMPLETA` | A la versión que va a regir le falta la tarifa de una operación que hoy la tiene, o de algún importe: sigue rigiendo la de antes |
| `MISMA_PERSONA` (`AP-CU34-09`, en el contrato) | Quien publicó el tarifario intenta ponerlo en vigencia (R-TAR-30) |

**Historial de tarifarios (backoffice carril A · A6).** `GET /tarifas/tarifarios` (`listarTarifarios`,
`TARIFARIO_PUBLICAR` o `AUDITORIA_LEER`) lista las versiones de los tarifarios —filtrables por `codigo` y
`estados`, sin filtro todos los estados— con su vigencia, días de preaviso, el expediente del cambio que
las publicó y la última simulación de impacto. El delta de la simulación viaja **sin moneda** porque
`simulacion_tarifa` no la modela; no se infiere de `moneda_base`. No devuelve el escenario ni el
resultado JSON de la simulación. Pagina por `(vigenteDesde, id)` de la más reciente a la más antigua.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `simularSobreHistoria` | Recalcula la historia con el tarifario nuevo; puro |
| Átomo | `calcularEntradaEnVigencia` | Fecha de aviso más días de preaviso |
| Molécula | `TarifarioRepositorio` | Versión nueva y cierre de la anterior |
| Molécula | `CambioTarifarioRepositorio` | Expediente del cambio y su aviso |
| Molécula | `DocumentoPublicadoRepositorio` | Publicación con hash y vigencia |
| Organismo | `CU34PublicarTarifario` | Transacción: versión, cambio, publicación y programación del aviso |
| Página | `POST /tarifarios` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `tarifario.en_preaviso` | Notificación masiva a los usuarios alcanzados | `TARIFARIO_PUBLICAR` |
| `tarifario.vigente` | Entrada en vigencia y sustitución del anterior | — |

## Interfaz

- **App:** Aviso del cambio con la fecha desde la que rige y qué se puede hacer.
- **Backoffice:** Editor de tarifario con simulación obligatoria antes de aprobar.

## Restricciones aplicables

`R-TAR-01` · `R-TAR-02` · `R-TAR-07` · `R-TAR-08` · `R-TAR-21` · `R-TAR-30` · `R-TAR-31` · `R-CON-07` · `R-LIC-03`

## Evidencia que deja

[[tarifario]] (N y N+1) · [[cambio_tarifario]] · [[simulacion_tarifa]] ·
[[documento_publicado]] · [[acta_comite]] · [[envio_notificacion]]

## Criterios de aceptación

```gherkin
Dado un incremento de comisión aprobado
Cuando se intenta poner VIGENTE antes de cumplir los días de preaviso
Entonces la operación se rechaza

Dado un tarifario que pasa a VIGENTE
Cuando se consulta el anterior
Entonces existe en estado SUSTITUIDO con su vigencia cerrada

Dado un grupo con tarifa congelada de la versión anterior
Cuando se liquida una entrega tras el cambio
Entonces la comisión se calcula con el snapshot congelado

# Historial de tarifarios (backoffice carril A)
Dado un tarifario VIGENTE y su versión siguiente publicada con preaviso
Cuando Plataforma abre el historial de ese código
Entonces ve las dos versiones, la nueva primero, con su cambio y su simulación

Dado un tarifario con dos versiones
Cuando Plataforma recorre el historial de a una
Entonces ve cada versión una sola vez, de la más reciente a la más antigua, y la última página cierra sin cursor

# Moneda del delta de ingreso estimado (EJEC-7b, B-10, regla 91.1.2; contrato 1.1.0)
Dado un tarifario base en una moneda
Cuando se publica la versión siguiente sin indicar moneda
Entonces se publica y la simulación queda en la moneda del tarifario base

Dado un tarifario base en USD
Cuando se publica la versión siguiente con el delta en USD
Entonces se publica con el delta en USD

Dado un tarifario base en USD
Cuando se publica la versión siguiente con el delta en BOB
Entonces se rechaza la moneda y no se publica nada

# Continuacion del backoffice: contratos y escenarios ya implementados
Dado un tarifario vigente sin sucesor
Cuando se publica la version siguiente
Entonces queda v+1 EN_PREAVISO

Dado una version siguiente ya publicada
Cuando se reintenta con la MISMA clave
Entonces devuelve la misma version

Dado una version siguiente ya publicada
Cuando se publica otra desde la misma base con OTRA clave
Entonces AP-CU34-07 y nada se escribe

Dado una base ya SUSTITUIDA por una version vigente
Cuando se publica desde la base vieja
Entonces AP-CU34-07

Dado una version en preaviso sin la tarifa de una operacion que hoy se cobra
Cuando se la quiere poner en vigencia
Entonces AP-CU34-08, sigue rigiendo la de antes y dice cual falta

Dado un incremento con el preaviso sin cumplir y encima una rebaja que sigue mas cara que la que rige
Cuando se pone en vigencia la rebaja
Entonces AP-CU34-01 y sigue rigiendo la de antes

Dado un incremento con su preaviso cumplido y una rebaja publicada encima
Cuando entran una despues de la otra
Entonces rige la rebaja

Dado una rebaja respecto de la version que rige con un incremento sin entrar en el medio
Cuando se la pone en vigencia
Entonces entra sin preaviso

Dado un incremento ya avisado
Cuando se cambian sus precios durante el preaviso
Entonces la base lo rechaza, y corregirlo pide un aviso nuevo con su plazo entero

Dado un escalonado al que la version nueva le saca un tramo
Cuando se la pone en vigencia
Entonces AP-CU34-08 y sigue rigiendo la de antes

Dado un tarifario que no reemplaza a ninguno
Cuando se lo pone en vigencia
Entonces entra sin preaviso

# Dos personas para poner en vigencia (R-TAR-30)
Dado un tarifario publicado por una persona
Cuando esa misma persona lo pone en vigencia
Entonces AP-CU34-09 y el tarifario sigue en preaviso

Dado un tarifario publicado por una persona
Cuando otra persona lo pone en vigencia
Entonces rige y queda escrito quién lo publicó y quién lo puso en vigencia

# Proponer y publicar son dos personas (R-TAR-31)
Dado una propuesta sin resolver
Cuando se la mira
Entonces no hay version nueva: nada rige

Dado una propuesta
Cuando quien la hizo la quiere publicar o devolver
Entonces AP-CU34-11

Dado una propuesta
Cuando otra persona la publica, dos veces
Entonces nace una sola version en preaviso

Dado una propuesta devuelta con motivo
Cuando se la quiere publicar
Entonces AP-CU34-10 y queda el motivo

Dado un reintento con la misma clave
Cuando se propone otra vez
Entonces es la misma propuesta
```

## Ver también

[[CU-05 Aceptar contrato de adhesión y tarifario]] · [[CU-20 Crear grupo y congelar tarifario]] · [[CU-30 Cotizar la comisión antes de operar]] · [[CU-36 Segmentar comercialmente y aplicar precio diferenciado]] · [[CU-132 Registrar, aprobar y congelar parámetros financieros]]
