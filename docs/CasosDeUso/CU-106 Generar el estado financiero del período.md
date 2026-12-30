---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-106
criticidad: alta
actores: [Sistema, Contabilidad]
normas: [NIIF, Código de Comercio, Ley 393]
---

# CU-106 — Generar el estado financiero del período

> **Objetivo.** Que "el balance de marzo" sea una fotografía guardada,
> reproducible y demostrable — no un cálculo que puede dar distinto cada vez
> que alguien lo pide.

## Actores y disparador

- **Actor principal:** el sistema, con solicitud de Contabilidad.
- **Disparadores:** cierre de un [[periodo_contable]] (ver
  [[CU-100 Abrir y cerrar el período contable]]); necesidad de un asiento
  recurrente antes del cierre.

## Precondiciones

1. El [[periodo_contable]] a reportar existe y, para el estado financiero
   definitivo, está `CERRADO`.
2. Si se usa una [[asiento_plantilla]], está `activa` y tiene al menos una
   [[linea_plantilla_asiento]].

## Flujo principal

1. (Opcional, antes del cierre) Contabilidad genera un asiento recurrente desde
   una `asiento_plantilla`: el sistema crea el [[asiento_contable]] con las
   [[linea_plantilla_asiento]] como partidas, tomando `monto_referencial` o el
   monto que se indique.
2. Al cerrar el período, Contabilidad solicita el estado financiero.
3. El sistema recorre el [[cuenta_contable]] jerárquico (por `cuenta_padre_id`,
   sumarizando hacia arriba) y calcula los saldos de ese período.
4. Se crea [[estado_financiero_generado]] con `tipo` (`BALANCE_GENERAL` o
   `ESTADO_RESULTADOS`), los `datos` calculados en JSON, y `hash_contenido`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El período todavía está `ABIERTO` | Se puede generar un estado financiero **provisorio**, marcado `PROVISORIO` en `datos` y en el documento que se descarga. Tras el cierre se genera el `DEFINITIVO`; el provisorio queda como estaba |
| — | Ya existe un estado financiero de ese tipo, período y situación | No se regenera ni se edita (`R-CTB-08`, `R-AUD-01`): hay un solo definitivo y a lo sumo un provisorio. Un error posterior al cierre se corrige con un asiento en un mes abierto |
| 2b | El período cierra mientras se lee el libro | Se vuelve a leer y sale el definitivo: lo leído antes puede no ser lo del cierre |
| 1a | La plantilla referencia una cuenta contable inactiva o `es_cuenta_de_movimiento = false` | El asiento recurrente se rechaza antes de crearse |
| — | Se pide comparar dos estados financieros de períodos distintos | Se leen ambos snapshots ya guardados; no se recalculan |

## Postcondiciones

- Cada estado financiero generado es inmutable y verificable después con su
  `hash_contenido`, igual que [[registro_sellado]] en el módulo 09.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU106 = z.object({
  periodoContableId: z.string().uuid(),
  tipo: z.enum(['BALANCE_GENERAL', 'ESTADO_RESULTADOS']),
}).strict()

export const SalidaCU106 = z.object({
  estadoFinancieroId: z.string().uuid(),
  provisorio: z.boolean(),
  hashContenido: z.string(),
  generadoEn: z.string().datetime(),
}).strict()

export const ErroresCU106 = {
  YA_GENERADO_PARA_ESE_PERIODO: 'AP-CU106-01',
  CUENTA_PLANTILLA_INVALIDA: 'AP-CU106-02',
  ESTADO_FINANCIERO_INEXISTENTE: 'AP-CU106-03',
  INTEGRIDAD_DEL_DOCUMENTO: 'AP-CU106-04',
  LIBRO_NO_DISPONIBLE: 'AP-CU106-05',
  MONEDAS_MEZCLADAS: 'AP-CU106-06',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU106-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `YA_GENERADO_PARA_ESE_PERIODO` | Ya existe un `estado_financiero_generado` de ese `tipo` y esa situación para ese período |
| `CUENTA_PLANTILLA_INVALIDA` | Una `linea_plantilla_asiento` apunta a una cuenta inactiva o sumarizadora |
| `ESTADO_FINANCIERO_INEXISTENTE` | Se pide el documento de un estado financiero que no existe |
| `INTEGRIDAD_DEL_DOCUMENTO` | Lo guardado ya no da el hash sellado al generarlo: el documento no se entrega |
| `LIBRO_NO_DISPONIBLE` | El libro no entregó los saldos o las cuentas: no se genera |
| `MONEDAS_MEZCLADAS` | Los saldos están en más de una moneda: un estado no las suma |
| `FILTRO_DE_LISTADO_INVALIDO` | El listado de los generados llega con medio cursor |

**Descarga del documento sellado (backoffice carril A).** `GET /erp/estados-financieros/{id}/documento`
(`descargarEstadoFinanciero`, `CONTABILIDAD_ERP_REPORTES`): el servidor reconstruye el texto
canónico con la misma función que lo selló, recalcula el SHA-256 y solo entrega si coincide; la
cabecera `X-Hash-Contenido` repite el hash. El cliente compara, no recalcula.

**Quién.** Generar exige `CONTABILIDAD_ERP_ESTADOS_GENERAR` (Contabilidad). Auditoría conserva
`CONTABILIDAD_ERP_REPORTES`: descarga lo ya generado y no genera.

**Los ya generados.** `GET /erp/estados-financieros` (`listarEstadosFinancieros`, `CONTABILIDAD_ERP_REPORTES`): del más
nuevo al más viejo, por cursor, sin importes. Dice si cada uno es provisorio (se generó antes del cierre del mes). Quien
audita los encuentra y los descarga sin generarlos. Cada uno listado (`ACCESO_DATOS`) y cada descarga (`EXPORTACION`)
dejan su fila en [[bitacora_evento]], en la misma transacción.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `sumarizarPlanDeCuentas` | Suma saldos por rama del árbol de `cuenta_contable`; puro |
| Molécula | `AsientoPlantillaRepositorio` | Lee plantillas y sus líneas |
| Molécula | `EstadoFinancieroRepositorio` | Alta append-only del snapshot |
| Organismo | `CU106GenerarEstadoFinanciero` | Orquesta cálculo y sellado con hash |
| Página | `apps/backoffice` — estados financieros | Balance y resultados por período, con comparación entre períodos |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `estado_financiero.generado` | Disponible para consulta y exportación; `situacion` dice si es `PROVISORIO` o `DEFINITIVO` | `CONTABILIDAD_ERP_REPORTES` |
| `asiento_plantilla.aplicada` | Genera el asiento recurrente del período | `CONTABILIDAD_ERP_CERRAR` |

## Interfaz

- **App:** No tiene pantalla.
- **Backoffice:** Balance general y estado de resultados por período, con
  exportación registrada (mismo patrón que `web-backoffice`).

## Restricciones aplicables

`R-AUD-01` · `R-AUD-05` · `R-CTB-02` · `R-CTB-08`

## Evidencia que deja

[[asiento_plantilla]] · [[linea_plantilla_asiento]] · [[estado_financiero_generado]] ·
[[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un período contable cerrado sin estado financiero previo
Cuando Contabilidad solicita el BALANCE_GENERAL de ese período
Entonces se crea estado_financiero_generado con su hash_contenido

Dado un balance provisorio de un mes abierto
Cuando el mes cierra y se lo vuelve a pedir
Entonces se crea el definitivo, el provisorio queda intacto y cada documento dice cuál es

Dado un estado financiero ya generado para un período y tipo
Cuando se solicita generarlo de nuevo
Entonces el sistema devuelve YA_GENERADO_PARA_ESE_PERIODO

Dada una asiento_plantilla activa con dos líneas balanceadas
Cuando se aplica antes del cierre del período
Entonces se crea un asiento_contable cuadrado con esas partidas

# Descarga del documento sellado (backoffice carril A)
Dado un balance general generado sobre un mes cerrado
Cuando Contabilidad descarga su documento
Entonces el contenido entregado hashea al hash sellado al generarlo

Dados tres estados generados
Cuando Auditoría los lista de a dos
Entonces los ve una vez cada uno, del más nuevo al más viejo, y cada uno visto deja su rastro
```

## Ver también

[[CU-100 Abrir y cerrar el período contable]]

## Cruce con el banco

El extracto del banco de la empresa entra por archivo una sola vez (`R-CTB-62`). El cruce propone coincidencias con el mayor, los pagos y
los cobros; no asienta ni paga. La tolerancia de tres días es provisoria.
