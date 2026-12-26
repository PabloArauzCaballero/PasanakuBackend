> **AVANCE: 19 / 20 — 95 %.** La que falta (H3.S1.M1) está DESCARTADA: esa alarma ya existe.

# Reporte — Cotización diaria para el control de umbrales (condición 102, E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-cotizacion-diaria-20261225`, sobre la de UIF (99ea7709f)
- Peldaño de evidencia: REGRESSION_VERIFIED en local. No se probó en un servidor.

Las operaciones en bolivianos se miden en dólares con la cotización oficial del Banco Central que ya se carga cada día, y queda
guardado con cuál y de qué día. Si tiene más de 5 días, la operación se completa y queda pendiente de medir. Si la oficial falta, una
persona de Tesorería pide cargar una a mano, mostrando de dónde sale, y otra la autoriza. Si el valor se aparta de la última oficial, quien autoriza tiene que
explicar por qué. Una equivocada se corrige con otra, también entre dos personas, y lo que se midió con ella se vuelve a medir: quedan las
dos medidas, y los formularios ya generados no se tocan.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La conversión vive en un solo lugar: divide por la oficial, a 2 decimales y al par | `:servicios:cumplimiento:test --tests '*CotizacionDelDolar*'` | PASS |
| H1.S1.M2 | Rige la más nueva hasta el día de la operación; el mismo día, la oficial antes que la manual | `:servicios:cumplimiento:integrationTest --tests '*CotizacionDeUmbrales*'` | PASS |
| H1.S1.M3 | Cada medición guarda tasa, fecha y fuente; la base rechaza una en bolivianos sin ellas (R-UIF-22) | el mismo y `CU41RechazosTest` | PASS |
| H1.S1.M4 | A los 5 días mide, a los 6 queda pendiente, y al llegar una nueva se mide sola | el mismo | PASS |
| H1.S1.M5 | CU-41 y CU-42 usan lo medido; ninguno vuelve a calcular | `:servicios:cumplimiento:integrationTest` | PASS |
| H2.S1.M1 | La oficial y una manual del mismo día conviven y rige la oficial | `:servicios:tarifas:integrationTest --tests '*Cotizacion*'` | PASS |
| H2.S1.M2 | Pedir exige día, valor y fuente; con oficial de ese día se rechaza | el mismo | PASS |
| H2.S1.M3 | Resuelve otra persona, una sola vez aunque dos lo hagan juntas (R-TAR-28) | el mismo | PASS |
| H2.S1.M4 | Sin token, sin permiso o la misma persona no pueden | `:servicios:tarifas:webTest` | PASS |
| H2.S1.M5 | Pantalla «Cotización del dólar», en Operación | pruebas del backoffice y capturas miradas | PASS |
| H4.S1.M1 | Pasado el 10 % de desvío, o sin oficial, autorizar exige motivo (AP-CU30-13) | `:servicios:tarifas:integrationTest --tests '*Cotizacion*'` | PASS |
| H4.S1.M2 | Una autorizada se corrige con otra; la anterior queda como reemplazada; dos a la vez dejan una vigente | el mismo | PASS |
| H4.S1.M3 | La pantalla muestra el desvío, pide el motivo y permite corregir | `freno-y-correccion.spec.ts` y capturas miradas | PASS |
| H4.S2.M1 | Lo medido con la corregida se vuelve a medir, junto con las ventanas que toca; repetir no duplica (R-UIF-23) | `:servicios:cumplimiento:integrationTest --tests '*CotizacionCorregida*'` | PASS |
| H4.S2.M2 | El control de Cumplimiento muestra las dos medidas y qué formulario ya no alcanza, sin personas; queda rastro de quien miró | el mismo, `webTest` y capturas miradas | PASS |
| H4.S2.M3 | Cada medición y cada formulario dicen con qué fila del catálogo se midieron: así se distingue el sentido del tipo de cambio | el mismo | PASS |
| H4.S2.M4 | Si la cotización del día, o la oficial, llega después de medir, se vuelve a medir; la medida no depende de la hora de la carga | `:servicios:cumplimiento:integrationTest --tests '*CotizacionCorregida*'` | PASS |
| H4.S3.M1 | La pantalla dice cuántas operaciones esperan una cotización y de qué días | `webTest --tests '*OperacionesUifWeb*'` | PASS |
| H4.S3.M2 | Cargar una a mano mide las que esperaban | `CotizacionDeUmbralesRepositorioTest.unaManualMideLasPendientes` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 | DESCARTADO por E18 | La ALR-25 de E6 (condición 100) vigila la misma cotización. Se le pidió que su texto nombre las operaciones sin medir |

## Evidencia
- [`evidencia/pruebas.txt`](./evidencia/pruebas.txt): 1.530 pruebas de servicios, 2.064 del backoffice y 90 visuales, 0 fallas.
- [`evidencia/esquema.txt`](./evidencia/esquema.txt)
- Capturas: no se versionan. Las genera `e2e/visual-cotizacion-del-dolar.e2e.ts` (9 estados, 3 anchos, 2 temas) y `e2e/visual-operaciones-uif.e2e.ts` con el
  servidor simulado. El artifact se publica con el PR, cuando haya turno.

### Dinero (regla 91.6)
No mueve plata ni genera asientos: el importe en dólares es de referencia. La cotización manual no sirve para cobrar comisiones; una
prueba lo comprueba. Repetir un pedido, una autorización o una nueva medición no duplica. La reversa es la corrección: la fila anterior y
la medida anterior quedan guardadas. Redondeo: al par, a 2 decimales, sin residuo que repartir.

### Seguridad (regla 90.6)
- Amenaza: que una sola persona elija el valor con que se mide.
- Control: dos personas distintas, exigidas en la web, en el caso de uso y en la base; resuelta no cambia ni se borra.
- Prueba: `CU30CotizacionManualTest`, `CotizacionManualRepositorioTest` y `CotizacionesDelDolarWebTest`, con el rol de base del servicio.
- Riesgo residual: dos personas de acuerdo pueden cargar un valor equivocado. Queda quiénes fueron, cuándo, con qué fuente y por qué; y se puede corregir.

## No cubierto
- Los servicios juntos en un servidor, y la descarga real del Banco Central desde este ambiente.
- Las pantallas contra el servidor real.
- La corrección cruzando los dos servicios encendidos: `tarifas` se probó hasta el catálogo y `cumplimiento` desde el catálogo.

## Desvíos del plan
- La alarma no se hizo: ya existía.
- «Conciliación de custodia» y la pantalla nueva quedaron agrupadas en el menú, para no pasar de ocho pestañas.

## Riesgos residuales
- Lo medido antes de este cambio conserva su importe y no dice con qué cotización se midió, así que una corrección no lo alcanza.
- Un formulario que ya no alcanza el umbral no se anula solo, y uno nuevo puede caer en un mes ya remitido. El sistema los muestra; qué hacer lo decide Cumplimiento.
- Entre actualizar la base y desplegar `cumplimiento`, la versión anterior no puede guardar mediciones en bolivianos: la puesta al día las recupera.
- Volver a medir mira los días que toca una cotización cargada en los últimos 30 días. Si la puesta al día estuviera parada más tiempo, habría que ampliarlo; está en el procedimiento de ALR-07.
- La unicidad de `catalogo.tipo_cambio` ahora incluye la fuente. Entre actualizar la base y desplegar `tarifas`, la descarga de la versión anterior falla y se reintenta al mediodía. Orden: base, tarifas, cumplimiento.
- Un ambiente sin salida al Banco Central deja las operaciones en bolivianos pendientes de medir hasta que alguien cargue una a mano. Vale también para TEST.
- Las semillas de desarrollo con la inversa sintética ya no se usan para medir. No se agregó ningún valor nuevo; retirarlas queda para su dueña.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| Qué cotización corresponde | La oficial única que publica la portada del Banco Central | Cumplimiento |
| Vigencia | 5 días corridos | Cumplimiento |
| Desvío desde el que se pide motivo | 10 % contra la última oficial, provisorio y configurable | Cumplimiento |
| La cotización del día llega después de medir | Se vuelve a medir con la que corresponde a ese día | Cumplimiento |
| Formulario que deja de alcanzar, o que nace en un mes ya remitido | Se muestra y no se toca | Cumplimiento |
| Operación de la madrugada | Se mide con la última publicada y se vuelve a medir cuando llega la de su día | Cumplimiento |
| Quién pide y quién autoriza | Dos personas con `TESORERIA_OPERAR` (hoy TESORERIA y FINANCE_MANAGER) | Orquestadora y E13 |
