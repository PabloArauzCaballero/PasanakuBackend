---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-98
criticidad: media
actores: [Operaciones, Directorio, Riesgos, Sistema]
normas: [ASFI gobierno corporativo, control interno, protección de datos]
---

# CU-98 — Publicar el tablero de indicadores

> **Objetivo.** Que la dirección mire siempre los mismos números, calculados de la
> misma forma, con su meta al lado — para discutir qué hacer en vez de discutir de
> dónde salió la cifra.

## Actores y disparador

- **Actor principal:** el sistema, por período.
- **Disparadores:** cierre diario, mensual o trimestral; sesión de comité
  ([[CU-94 Elevar una decisión al comité de gobierno]]); pedido del supervisor.

## Precondiciones

1. Los cierres del período están cuadrados
   ([[CU-51 Ejecutar el cierre diario]], [[CU-35 Cerrar la liquidación mensual de ingresos]]).
   **Un indicador sobre datos sin cuadrar es una opinión.**
2. Cada indicador tiene [[definicion_indicador]] vigente: fórmula, fuente, familia,
   dueño, sentido de la meta y mínimo de casos para publicar.
3. Las metas del período están fijadas **antes** del período.

## Flujo principal

1. Se calcula cada [[indicador_kpi]] con `codigo`, `nombre`, `valor`, `unidad`,
   `dimension` —`GLOBAL`, `POR_GRUPO`, `POR_ORGANIZADOR`—, `dimension_id`, `periodo`,
   `meta`, `variacion_periodo_anterior`, `provisorio`, `casos` y la
   `definicion_indicador_id` con la que se calculó. La combinación de código,
   dimensión, identificador y período es única.
2. El cálculo corre **contra la réplica de lectura**, con la misma consulta que
   define el indicador: no hay una planilla aparte donde alguien recalcula a mano.
3. Los indicadores se agrupan por familia, y cada familia tiene un dueño con nombre:
   - **negocio** — grupos activos, participantes, volumen aportado, entregas;
   - **riesgo** — morosidad, coberturas consumidas, alertas abiertas;
   - **cumplimiento** — reportes en plazo, alertas sin conclusión, capacitación;
   - **operación** — cierres cuadrados, incidencias con SLA vencido, disponibilidad;
   - **finanzas** — ingresos devengados y cobrados, encaje, costo por proveedor.
4. Un indicador **que no cumple su meta no se maquilla**: se muestra en rojo con su
   variación, y el dueño escribe la explicación en el propio tablero.
5. Los indicadores que agregan datos de personas se publican **solo agregados**: por
   debajo del mínimo de casos, no se muestra el valor
   —un promedio de tres personas identifica a las tres.
6. El tablero es reproducible: cada indicador apunta a la [[definicion_indicador]]
   con la que se calculó, de modo que un número de hace un año se puede volver a
   obtener igual. Cuando la fórmula cambia se cierra la vigencia de esa versión y se
   abre otra: **la serie vieja conserva la suya**, y por eso el corte se puede señalar
   en el gráfico en vez de aparecer como una mejora que nadie explica.
7. Los indicadores alimentan las sesiones de comité y las evaluaciones de
   organizador ([[CU-92 Evaluar el desempeño del organizador]]), sin recalcularse por
   separado en cada lugar.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El período no está cerrado | El indicador se marca **provisorio** y así se muestra; nunca se presenta un provisorio como definitivo |
| 2a | Cambia la definición de un indicador | Se versiona y se recalcula la serie con la nueva, **manteniendo también la vieja**: los saltos de serie se explican, no se ocultan |
| 4a | Un indicador falla su meta sin explicación cargada | Aparece como pendiente del dueño en la sesión del comité |
| 5a | Muestra por debajo del mínimo de casos | Se suprime el valor con la leyenda correspondiente (`R-SEG-03`) |
| — | Indicador nuevo sin historia | Se muestra sin variación, no con cero: no hay comparación posible todavía |
| — | El período anterior falta, usa otra versión de la definición o no llega a su mínimo de casos | Se muestra sin variación. Un día, un mes y un año no se comparan entre sí |
| — | Dato corregido después de publicado | Se recalcula el período afectado y **queda registrado que se corrigió**, con la fecha |
| — | Pedido de un indicador a medida | Va por [[CU-58 Definir, programar y exportar un reporte]]; el tablero no se llena de excepciones |

## Postcondiciones

- Cada período tiene su juego de indicadores, con meta, variación y dueño.
- Todo número del tablero es reproducible desde su definición y su período.

## Contrato · `openapi/auditoria.yaml`

```ts
export const EntradaCU98 = z.object({
  periodo: z.string().regex(/^\d{4}(-\d{2})?(-\d{2})?$/),
  dimension: z.enum(['PLATAFORMA','GRUPO','ORGANIZADOR','PRODUCTO']),
  dimensionId: z.string().uuid().nullable(),
  familias: z.array(z.enum(['NEGOCIO','RIESGO','CUMPLIMIENTO','OPERACION','FINANZAS'])).min(1),
}).strict()

export const SalidaCU98 = z.object({
  periodo: z.string(),
  provisorio: z.boolean(),
  indicadores: z.array(z.object({
    codigo: z.string(), nombre: z.string(),
    valor: z.string().nullable(),          // null si se suprimió por mínimo de casos
    unidad: z.string(),
    meta: z.string().nullable(),
    cumpleMeta: z.boolean().nullable(),
    variacionPeriodoAnterior: z.string().nullable(),
    suprimidoPorPrivacidad: z.boolean(),
    duenoFamilia: z.string(),
    explicacion: z.string().nullable(),
    definicionVersion: z.string(),
  })),
}).strict()

export const ErroresCU98 = {
  PERIODO_NO_CERRADO:   'AP-CU98-01',
  SIN_DEFINICION:       'AP-CU98-02',
  SIN_META_DEL_PERIODO: 'AP-CU98-03',
  MUESTRA_INSUFICIENTE: 'AP-CU98-04',
  INDICADOR_DUPLICADO:  'AP-CU98-05',
  GENERACION_OCUPADA:   'AP-CU98-06',
  NO_ENTRA_EN_PDF:      'AP-CU98-07',
  PERIODO_YA_EMPEZADO:  'AP-CU98-08',
  INDICADOR_NO_DISPONIBLE: 'AP-CU98-09',
  META_INEXISTENTE:     'AP-CU98-10',
  APRUEBA_QUIEN_PROPUSO: 'AP-CU98-11',
  META_YA_APROBADA:     'AP-CU98-12',
  META_CAMBIO:          'AP-CU98-13',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_NO_CERRADO` | Se pide definitivo sobre un período abierto; se ofrece el provisorio |
| `SIN_DEFINICION` | El código de indicador no tiene definición vigente |
| `SIN_META_DEL_PERIODO` | No hay meta fijada; se calcula el valor pero sin semáforo |
| `MUESTRA_INSUFICIENTE` | La muestra no alcanza el mínimo para publicar sin identificar personas |
| `INDICADOR_DUPLICADO` | Ya existe ese código, dimensión, identificador y período |
| `GENERACION_OCUPADA` | Ya se está generando otro PDF |
| `NO_ENTRA_EN_PDF` | El tablero supera el máximo de páginas: se ofrece CSV |
| `PERIODO_YA_EMPEZADO` | Se propone o aprueba una meta de un período que ya empezó (422) |
| `INDICADOR_NO_DISPONIBLE` | Meta o umbral sobre un indicador que no existe o no se puede ver (422) |
| `META_INEXISTENTE` | La meta no existe o es de un indicador que no se puede ver (404) |
| `APRUEBA_QUIEN_PROPUSO` | Quien propuso la meta quiere aprobarla (403) |
| `META_YA_APROBADA` | Una meta aprobada no cambia (409) |
| `META_CAMBIO` | La propuesta cambió después de leerla (409) |

**Metas** (`/indicadores/metas`). Las aprueba **Dirección** (cargo `DIRECCION`, decisión del dueño del 2026-12-27).
Propone el dueño del área (`TABLERO_COMPARTIR`, sobre indicadores que ve); aprueba
otra persona (`TABLERO_META_APROBAR`, que también tiene que ver el indicador). Las dos cosas antes de que empiece el
período. Aprobada no cambia. Se arranca sin metas y el tablero muestra solo la aprobada.

**Umbrales** (`/indicadores/avisos`). Cada persona fija uno por indicador (`SOBRE` o `BAJO`, estricto). Al registrar un
valor se compara con el último **mensual que ven las áreas**; lo no publicado no avisa. Como máximo un aviso por persona,
indicador y día, y el mismo valor del mismo mes no se repite. Se ve en el backoffice y llega por correo con el código y
el nombre del indicador, sin valores (`auditoria.umbral_cruzado`, consumido por `notificaciones`). Antes de mandar,
`notificaciones` le pregunta a `identidad` si la persona todavía tiene un permiso o cargo que vea ese indicador: quien
perdió el área o el cargo no lo recibe, y, si conserva algún permiso de tablero, puede ver su aviso y apagarlo.

**Descarga** (`GET /indicadores/archivo?periodo&formato=CSV|PDF`). Mismo permiso, mismas áreas y misma regla de
publicación que la pantalla: lo oculto sale sin número y con su motivo. `NO_ENTRA_EN_PDF`: se ofrece CSV.
`GENERACION_OCUPADA`: ya se está generando otro PDF.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `variacion(actual, anterior)` | Variación relativa con manejo de cero y de ausencia; pura |
| Átomo | `cumpleMeta(valor, meta, sentido)` | Semáforo según si más es mejor o peor; puro |
| Átomo | `suprimirPorMinimo(valor, casos, minimo)` | Privacidad por agregación; puro |
| Molécula | `IndicadorRepositorio` | Persistencia y unicidad por código, dimensión y período |
| Molécula | `CalculadorDeIndicador` | Una implementación por indicador, contra la réplica de lectura |
| Organismo | `CU98PublicarTablero` | Calcula la familia completa y publica el período |
| Página | Trabajo `publicar-indicadores` · `GET /tablero` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `tablero.publicado` | Aviso a los dueños de familia con sus indicadores en rojo | `TABLERO_VER` |
| `indicador.fuera_de_meta` | Pedido de explicación al dueño y punto en el comité | — |
| — | Trabajo por cierre diario, mensual y trimestral | — |

## Interfaz

- **App:** sin pantalla. El participante ve la salud de **su** grupo en
  [[CU-97 Anticipar el riesgo con alertas tempranas]], que es otra cosa.
- **Backoffice:** *Tablero*: familias, semáforo por indicador, serie histórica con
  las marcas de cambio de definición, y el campo de explicación del dueño.

## Restricciones aplicables

`R-SEG-03` · `R-AUD-01` · `R-AUD-07` · `R-BIL-12` · `R-LIC-03`

> **`provisorio` viaja con la fila y no se deduce al consultar.** Quien calcula es el
> único que sabe si los cierres del período cuadraron; deducirlo al publicar obligaría
> a `auditoria` a leer el esquema de `nucleo-financiero`, que no puede (invariante 11).

## Evidencia que deja

[[definicion_indicador]] · [[indicador_kpi]] · [[metrica_grupo]] · [[metrica_organizador]] ·
[[cierre_diario]] · [[liquidacion_ingresos]] · `evento_dominio`

## Criterios de aceptación

```gherkin
Dado un mes con todos los cierres cuadrados
Cuando se publica el tablero
Entonces cada indicador tiene valor, meta y variación respecto del mes anterior

Dado un período todavía abierto
Cuando se consulta el tablero
Entonces los indicadores se marcan como provisorios

Dado un indicador de dimensión GRUPO con menos casos que el mínimo
Cuando se publica
Entonces el valor se suprime y se informa el motivo

Dado un cambio en la definición de un indicador
Cuando se recalcula la serie
Entonces la serie anterior sigue disponible y el corte queda señalado

Dado un mes anterior por debajo del mínimo
Cuando se publica el mes actual
Entonces ese punto no sale en la serie ni se deja deducir por la variación

Dado un indicador oculto
Cuando se publica
Entonces tampoco se dice cuántos casos eran

Dado un indicador con foto diaria y mensual
Cuando se publica el mes
Entonces la serie trae meses y la variación compara contra el mes anterior, no contra un día

Dado un período anterior sin foto
Cuando se publica el actual
Entonces no hay variación: el valor de dos períodos atrás no es «el período anterior»

Dado un cambio de fórmula
Cuando se publica el primer período con la nueva
Entonces no hay variación contra la vieja y cada punto dice su versión

Dado un período recalculado con la fórmula nueva
Cuando se pide la serie
Entonces sale un solo punto de ese período, el de la versión del valor publicado

Dado un indicador que la pantalla oculta
Cuando se baja el tablero en archivo
Entonces sale sin número y con su motivo

Dado el tablero de un período
Cuando se pide en PDF
Entonces el archivo es un PDF
```

## Ver también

[[CU-51 Ejecutar el cierre diario]] · [[CU-58 Definir, programar y exportar un reporte]] · [[CU-92 Evaluar el desempeño del organizador]] · [[CU-94 Elevar una decisión al comité de gobierno]] · [[CU-97 Anticipar el riesgo con alertas tempranas]]
