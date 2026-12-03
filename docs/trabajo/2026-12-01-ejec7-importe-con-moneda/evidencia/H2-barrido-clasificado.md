# H2 — Barrido de importes sin moneda en los contratos OpenAPI (SOLO LECTURA)

- Comando: `python3 docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/barrido_importes.py servicios/*/src/main/resources/openapi/*.yaml`
- Salida cruda (60 candidatos, heurística): [`H2-barrido-linea-base.txt`](./H2-barrido-linea-base.txt), corrida sobre `dev` `da44e755`.
- Criterio: campo de dinero (cadena decimal o nombre de dinero) cuyo objeto contenedor NO tiene `moneda*` y que no es
  `$ref` a `Dinero`/`Importe`. Cada candidato se revisó a mano leyendo el YAML; abajo, solo los que **son importe**.
- Las líneas son de `dev` `da44e755`. Ningún contrato de esta tabla fue modificado por EJEC-7.

## Importes sin moneda (para repartir)

| Servicio | Archivo:línea | Esquema.campo | Dirección | Nota |
|---|---|---|---|---|
| aportes | `servicios/aportes/src/main/resources/openapi/aportes.yaml:799` | `EntradaProveedor.comisionFija` | request | comisión fija del proveedor de pago, sin moneda |
| cumplimiento | `servicios/cumplimiento/src/main/resources/openapi/cumplimiento.yaml:1278` | `SalidaDiligencia.limitesNuevos[].monto` | response | límite operativo nuevo |
| cumplimiento | `…/cumplimiento.yaml:1366` | `SalidaAlcance.limitesSandbox.montoOperacion` | response | tope por operación del sandbox |
| cumplimiento | `…/cumplimiento.yaml:1522` | `ReclamoEnBandeja.montoReclamado` | response | declarado A-7 en el contrato (`reclamo_cliente` sin `moneda`) |
| cumplimiento | `…/cumplimiento.yaml:1592` | `ReporteRegulatorioEnLista.montoTotal` | response | declarado «SIN moneda» en la operación (línea 750) |
| cumplimiento | `…/cumplimiento.yaml:1787` | `EntradaPruebaDeContinuidad.perdidaCuantificada` | request | pérdida cuantificada |
| garantia | `servicios/garantia/src/main/resources/openapi/garantia.yaml:769` | `RestriccionVigente.montoQueLaLevanta` | response | el resto del esquema vecino usa `Dinero` |
| grupos | `servicios/grupos/src/main/resources/openapi/grupos.yaml:1379` | `SalidaGrupo.fondoPorPeriodo` | response | bolsa por periodo del grupo |
| organizador | `servicios/organizador/src/main/resources/openapi/organizador.yaml:697` | `Habilitacion.limiteDeMonto` | response | tope de monto del nivel |
| organizador | `…/organizador.yaml:898` | `EntradaEvaluacion.limiteDeMontoDelNivel` | request | tope de monto del nivel |
| tarifas | `servicios/tarifas/src/main/resources/openapi/tarifas.yaml:746` | `EntradaPublicacion.deltaIngresoEstimado` | request | |
| tarifas | `…/tarifas.yaml:772` | `EntradaLiquidacion.saldoDeLaCuentaDeIngresos` | request | |
| tarifas | `…/tarifas.yaml:780` | `SalidaLiquidacion.totalCobrado` | response | |
| tarifas | `…/tarifas.yaml:781` | `SalidaLiquidacion.ingresoNeto` | response | |
| tarifas | `…/tarifas.yaml:878` | `SimulacionDeTarifario.deltaIngresoEstimado` | response | declarado «SIN moneda» (`simulacion_tarifa` no la modela) |

### A confirmar con el dueño (precio por unidad, 6 decimales)

Son valores monetarios **por cuota** de un fondo (NAV / marca de agua). No son un importe total, pero su moneda es la del
fondo y no viaja al lado. Se listan aparte para que el dueño decida si llevan `moneda`.

| Servicio | Archivo:línea | Esquema.campo |
|---|---|---|
| inversiones | `servicios/inversiones/src/main/resources/openapi/inversiones.yaml:569` | `Valoracion.valorCuota` |
| inversiones | `…/inversiones.yaml:720` | `SalidaComision.valorCuota` |
| inversiones | `…/inversiones.yaml:722` | `SalidaComision.marcaMaximaPrevia` |
| inversiones | `…/inversiones.yaml:726` | `SalidaComision.cuotaNetaEstimada` |
| inversiones | `…/inversiones.yaml:727` | `SalidaComision.marcaMaximaNueva` |

## Resumen por servicio

| Servicio | Importes sin moneda | A confirmar |
|---|---|---|
| aportes | 1 | 0 |
| auditoria | 0 | 0 |
| cumplimiento | 5 | 0 |
| entregas | 0 | 0 |
| erp | 0 | 0 |
| garantia | 1 | 0 |
| grupos | 1 | 0 |
| identidad | 0 | 0 |
| inversiones | 0 | 5 |
| notificaciones | 0 | 0 |
| **nucleo-financiero** | **4 → 0 (corregidos en EJEC-7)** | 0 |
| organizador | 2 | 0 |
| publicidad | 0 | 0 |
| tarifas | 5 | 0 |
| transparencia | 0 | 0 |
| **Total (sin nucleo-financiero)** | **15** | **5** |

## Descartados (falsos positivos de la heurística), con motivo

- Conteos enteros con nombre de «total»/«pendientes»: `auditoria` (`PaginaDe*.total`, `totalPaginas`, `totalAproximado`,
  `totalElementos`, `OutboxDeServicio.pendientes`), `identidad` (`PaginaDeAccesos.total*`), `notificaciones`
  (`totalNoLeidos`), `erp` (`totalmenteDepreciados`), `garantia` (`deudasVivas`), `transparencia`
  (`aportesPuntualesConsecutivos`), `organizador` (`coberturasConsumidas`).
- Tasas, porcentajes, ratios y puntajes: `aportes.comisionPorcentual`, `inversiones` (`tasa*`, `penalizacionAnticipo`),
  `nucleo-financiero.ConciliacionEnLista.ratioCobertura`, `organizador` (`reputacion`, `Metrica.valor/meta/peso`,
  `morosidad`, `tasaFinalizacion`, `satisfaccion`, `tiempoRespuestaHoras`, `puntaje`).
- Cantidad de cuotas (unidades, no dinero): `inversiones` (`Valoracion.cuotas`, `EntradaRescate.cuotas`,
  `SalidaRescate.cuotas`, `SalidaComision.cuotas`).

## Límites del barrido (no cubierto)

- Heurístico: una cadena de dinero **sin** `pattern` decimal y con nombre no listado no se detecta. Se complementó con
  `grep -i "sin moneda"` sobre los 15 contratos (mismos hallazgos que arriba).
- No mira parámetros de query/path (no se encontró ninguno con nombre de importe: `grep "name: monto|name: importe"` vacío).
- No mira cuerpos de eventos (Kafka/outbox), solo OpenAPI.
