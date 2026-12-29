---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-100
criticidad: alta
actores: [Sistema, Contabilidad]
normas: [Ley 393 (libros y conservación), Código de Comercio, NIIF]
---

# CU-100 — Abrir y cerrar el período contable

> **Objetivo.** Que cada mes contable tenga un principio y un fin verificables, y
> que una vez cerrado, nada pueda asentarse retroactivamente en él.

## Actores y disparador

- **Actor principal:** Contabilidad, con ejecución de cierre por el sistema.
- **Disparadores:** alta de un [[ejercicio_fiscal]] al inicio del año; fin de mes
  calendario para el cierre de un [[periodo_contable]].

## Precondiciones

1. Existe un [[ejercicio_fiscal]] en estado `ABIERTO` que contiene el mes a cerrar.
2. El [[periodo_contable]] a cerrar está en estado `ABIERTO` y es el más antiguo
   sin cerrar del ejercicio (no se puede cerrar marzo con febrero todavía abierto).
3. El último día del período ya pasó, en America/La_Paz.

## Flujo principal

1. Al crear un `ejercicio_fiscal`, el sistema genera sus doce [[periodo_contable]]
   en estado `ABIERTO`, uno por mes.
2. Contabilidad solicita el cierre del período vigente.
3. El sistema toma el período: queda `EN_CIERRE`, con el identificador de este intento, y desde
   ahí no recibe asientos (`R-CTB-17`). Recién entonces calcula `SUM(debe)` y `SUM(haber)` de todos los [[movimiento_contable]]
   cuyo `asiento_contable.periodo_contable_id` sea ese período.
   Los totales los da el libro, por contrato y fuera de toda transacción.
4. **En la misma transacción**, y solo si este intento sigue teniendo el período: se crea [[cierre_periodo_contable]] con esos
   totales, se marca `periodo_contable.estado = 'CERRADO'`, y se emite
   `evento_dominio`.
5. Si el período cerrado era el último del ejercicio, `ejercicio_fiscal.estado`
   pasa a `CERRADO`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El cuadre da `total_debe ≠ total_haber` | El cierre se rechaza: significa que hay un asiento descuadrado, lo que `R-AUD-05` ya debería impedir; se trata como incidente, no como cierre válido |
| 1a | Se intenta cerrar un período que no es el más antiguo abierto | Se rechaza: los períodos se cierran en orden estricto |
| 2a | El período todavía no terminó | Se rechaza: puede tener operaciones de sus últimos días |
| 3b | El libro no responde, no cuadra o tiene más de una moneda | El período vuelve a `ABIERTO` y no se sella nada |
| 3c | El servicio se corta a la mitad | El período queda `EN_CIERRE`: no recibe asientos y se vuelve a pedir el cierre |
| 4a | Otro cierre del mismo período se adelantó | Se rechaza: los totales leídos pueden estar vencidos |
| — | Se intenta registrar un [[asiento_contable]] contra un período `CERRADO` | El modelo lo rechaza; la corrección va en el período siguiente, con glosa que referencia el período corregido |
| — | Se intenta "reabrir" un período cerrado | No existe ese caso de uso: `cierre_periodo_contable` es append-only y el cierre es irreversible por diseño |

## Postcondiciones

- Todo asiento con fecha dentro de un período cerrado quedó fijo para siempre.
- `cierre_periodo_contable` prueba, con fecha y responsable, que el período cuadraba
  al momento del cierre.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU100 = z.object({
  periodoContableId: z.string().uuid(),
}).strict()

export const SalidaCU100 = z.object({
  cierreId: z.string().uuid(),
  totalDebe: MontoSchema,
  totalHaber: MontoSchema,
  cerradoEn: z.string().datetime(),
}).strict()

export const ErroresCU100 = {
  PERIODO_YA_CERRADO: 'AP-CU100-01',
  PERIODO_NO_ES_EL_MAS_ANTIGUO: 'AP-CU100-02',
  DESCUADRE_DETECTADO: 'AP-CU100-03',
  SIN_PERIODO_VIGENTE: 'AP-CU100-04',
  EJERCICIO_INEXISTENTE: 'AP-CU100-05',
  LIBRO_NO_DISPONIBLE: 'AP-CU100-06',
  MONEDAS_MEZCLADAS: 'AP-CU100-07',
  SOLO_SERVICIO: 'AP-CU100-08',
  CIERRE_DESPLAZADO: 'AP-CU100-09',
  ASIENTOS_SIN_PERIODO: 'AP-CU100-10',
  PERIODO_SIN_TERMINAR: 'AP-CU100-11',
  SALDOS_DISTINTOS_DEL_MAYOR: 'AP-CU100-12',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_YA_CERRADO` | El período ya tiene un `cierre_periodo_contable` |
| `PERIODO_NO_ES_EL_MAS_ANTIGUO` | Hay un período anterior del mismo ejercicio todavía abierto |
| `DESCUADRE_DETECTADO` | `total_debe ≠ total_haber` al momento de cerrar |
| `SIN_PERIODO_VIGENTE` | Ningún período contiene la fecha de hoy (America/La_Paz): no se elige uno en su lugar |
| `EJERCICIO_INEXISTENTE` | Se piden los períodos de un ejercicio que no existe |
| `LIBRO_NO_DISPONIBLE` | El núcleo financiero no entregó los totales del período |
| `MONEDAS_MEZCLADAS` | El período tiene asientos en más de una moneda |
| `SOLO_SERVICIO` | Lo devuelve `nucleo-financiero`: los totales del libro solo los pide otro servicio |
| `CIERRE_DESPLAZADO` | Otro cierre del mismo período se adelantó mientras se leían los totales |
| `ASIENTOS_SIN_PERIODO` | El libro tiene asientos del ejercicio que ningún período contiene; el mes vuelve a `ABIERTO` |
| `PERIODO_SIN_TERMINAR` | Todavía no pasó el último día del período |
| `SALDOS_DISTINTOS_DEL_MAYOR` | Una cuenta del plan tiene guardado un saldo distinto del que da el libro (`R-CTB-22`); el mes vuelve a `ABIERTO` |
| `NOTAS_SIN_ASENTAR` | El mes tiene correcciones de publicidad sin su nota de crédito, o notas sin asiento (`R-CTB-61`) |

**Lecturas para elegir período (backoffice carril A).** `GET /erp/ejercicios`
(`listarEjerciciosFiscales`) devuelve los ejercicios del más reciente al más antiguo, con sus
períodos, paginados por año. `GET /erp/periodos/vigente` (`consultarPeriodoVigente`) devuelve el
período que contiene hoy en America/La_Paz, con su estado aunque esté `CERRADO`. Ambas aceptan
cualquiera de los permisos que abren la sección Contabilidad (`CONTABILIDAD_ERP_REPORTES` y los otros
siete `CONTABILIDAD_ERP_*`): elegir período lo necesita toda pantalla de la sección.
`GET /erp/ejercicios/{ejercicioId}/periodos` (`listarPeriodosDelEjercicio`) devuelve los doce
períodos con su cierre; los totales son los **sellados** en `cierre_periodo_contable` y un período
abierto los trae vacíos (no se suma el libro en vivo para listar). Cada período dice además cuántas
facturas de proveedor emitidas en él siguen sin aprobar: no frenan el cierre, pero se ven antes de cerrar.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularCuadrePeriodo` | Suma debe/haber del período; puro, con pruebas de propiedad |
| Molécula | `PeriodoContableRepositorio` | Lee/actualiza estado del período y del ejercicio |
| Molécula | `CierrePeriodoRepositorio` | Alta append-only de `cierre_periodo_contable` |
| Organismo | `CU100CerrarPeriodo` | Abre la transacción, valida orden y cuadre, cierra |
| Página | `apps/backoffice` — pantalla de cierre contable | Botón de cierre con doble confirmación, muestra el cuadre antes de confirmar |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `periodo_contable.cerrado` | Bloquea nuevas escrituras contra ese período | `CONTABILIDAD_ERP_CERRAR` |
| `ejercicio_fiscal.cerrado` | Habilita la generación del estado financiero anual | `CONTABILIDAD_ERP_CERRAR` |
| — (lectura de ejercicios y período vigente) | — | `CONTABILIDAD_ERP_REPORTES` o cualquier otro `CONTABILIDAD_ERP_*` |

## Interfaz

- **App:** No tiene pantalla: es un proceso interno de la operación de la empresa.
- **Backoffice:** Pantalla de cierre contable con el cuadre del mes, historial de
  cierres anteriores y confirmación explícita antes de un acto irreversible.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-05` · `R-AUD-06` · `R-CTB-01` · `R-CTB-17` · `R-CTB-20` · `R-CTB-61`

El asiento automático no conoce el período: se lo pone la base por su fecha de Bolivia. Si ese mes ya cerró, va al
primer período abierto. Los asientos que nacieron sin período se suman en el de su fecha, y no se cierra un mes
mientras quede alguno que ningún período contiene.

## Evidencia que deja

[[ejercicio_fiscal]] · [[periodo_contable]] · [[cierre_periodo_contable]]

## Criterios de aceptación

```gherkin
Dado un período contable abierto con todos sus asientos cuadrados
Cuando Contabilidad solicita el cierre
Entonces se crea cierre_periodo_contable con total_debe = total_haber y el período pasa a CERRADO

Dado un período contable ya cerrado
Cuando se intenta registrar un asiento_contable nuevo contra ese período
Entonces el sistema lo rechaza

Dados dos períodos abiertos consecutivos del mismo ejercicio
Cuando se intenta cerrar el segundo antes que el primero
Entonces el sistema devuelve PERIODO_NO_ES_EL_MAS_ANTIGUO

Dado un período que se está cerrando
Cuando llega un asiento mientras se leen los totales
Entonces la base lo rechaza y lo sellado es lo que tiene el libro

Dado un período que todavía no terminó
Cuando Contabilidad solicita el cierre
Entonces el sistema devuelve PERIODO_SIN_TERMINAR y el período sigue abierto

# Elegir el período (backoffice carril A)
Dado un ejercicio abierto y el reloj en la noche del 31 de marzo en La Paz
Cuando se consulta el periodo vigente
Entonces es marzo, aunque en UTC ya sea primero de abril

Dados tres ejercicios
Cuando Contabilidad los recorre de a dos
Entonces van del mas reciente al mas antiguo, cada uno con sus doce periodos, sin repetir ninguno

Dado un dia que ningun periodo contiene
Cuando se consulta el periodo vigente
Entonces responde SIN_PERIODO_VIGENTE y no elige uno cualquiera

Dado un periodo vigente ya cerrado
Cuando se consulta el periodo vigente
Entonces vuelve con estado CERRADO: el estado se informa, no se salta al mes siguiente

Dado un ejercicio con enero cerrado
Cuando Contabilidad pide sus periodos
Entonces ve los doce en orden, enero con su cierre y totales sellados, y los abiertos sin totales
```

## Ver también

[[CU-101 Presupuestar por centro de costo]] · [[CU-105 Depreciar un activo fijo]] · [[CU-106 Generar el estado financiero del período]] · [[CU-230 Controlar el libro contable todos los días]]
