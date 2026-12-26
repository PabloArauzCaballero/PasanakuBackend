# Plan — Liquidación de publicidad: nada consumido queda sin cobrar (condición 104)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: PR #998 (E8), sobre el que va apilado
- Resultado observable: Contabilidad ve los meses con consumo sin facturar, factura sólo meses terminados y lo que llega
  tarde de un mes ya liquidado sale en la factura siguiente, sin tocar la anterior.
- Kill-test: liquidar un mes, agregar consumo de ese mes y liquidar el siguiente. Si la factura nueva no lo cobra, no está hecho.

## Alcance
- IN: `publicidad` (CU-114), la comparación en la base con `erp.cuenta_por_cobrar`, la pantalla de liquidación.
- OUT: saldo a favor y corrección de una factura ya cobrada (E8, H3.S1.M7); el cobro del clic y de la vista (CU-113, E8);
  IVA; identidad comercial compartida entre publicidad y erp.
- Ambigüedades registradas: ver REPORTE, «Decisiones y ambigüedades».

## H1 — Todo lo consumido termina facturado, una vez
**CA:** Dado un mes liquidado que recibe consumo después, cuando se liquida el siguiente, entonces ese consumo se cobra en su
propia línea y la factura anterior queda igual.
**DoD:** suites de publicidad y erp en verde · esquema aplicado dos veces sobre una base con liquidaciones viejas · prueba visual.
**Estado:** A MEDIAS — falta unir con la punta definitiva de #998 y la revisión de R5 y R1

### H1.S1 — Base
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | R-PUB-50: sólo meses terminados, con el reloj de la base | Un mes en curso se rechaza aunque el servicio diga otra hora | `CU114CierreYMonedaTest.relojAdelantado` y humo | HECHO |
| H1.S1.M2 | R-PUB-51: la línea dice de qué mes es | Una línea posterior a su factura se rechaza; dos meses de una campaña entran | `lineaDeUnMesPosterior`, `vaEnLaSiguiente` | HECHO |
| H1.S1.M3 | R-PUB-52: la cuenta por cobrar coincide con su factura | Otro importe, otra moneda o factura inexistente se rechazan | `cuentaQueNoCoincide`, `CU114CuentaPorFacturaDePublicidadTest` | HECHO |
| H1.S1.M4 | Base con liquidaciones viejas | Las filas que hoy no se aceptarían quedan intactas y el esquema se aplica dos veces | `evidencia/base-con-liquidaciones-viejas.txt` | HECHO |

### H1.S2 — Servicio
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lo que llegó tarde entra en la factura siguiente | Factura nueva = lo suyo + lo atrasado, una sola vez | `CU114ConsumoTardioTest`, `ConsumoSinFacturarTest` | HECHO |
| H1.S2.M2 | Consulta de meses por facturar | Lista mes, consumido, facturado y lo que falta; 401 y 403 sin permiso | `PublicidadListadosWebTest` | HECHO |
| H1.S2.M3 | Control diario | Avisa por cada diferencia y calla cuando cierra | `CU114ConsumoTardioTest.controlDiario` | HECHO |

### H1.S3 — Pantalla
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Meses por facturar, y el total que se va a cobrar | Lo que se confirma es lo que se factura | vitest de publicidad | HECHO |
| H1.S3.M2 | Prueba visual | 3 anchos × 2 temas, con sus cuatro estados, miradas | `visual-liquidacion.e2e.ts` | HECHO |

### H1.S4 — Servicios reales (pedido de la orquestadora)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Recorrido con publicidad, erp, núcleo y Kafka reales | Aviso repetido, ERP apagado y núcleo apagado: una cuenta por factura y todo cuadra | `evidencia/servicios-reales.txt` | HECHO |
| H1.S4.M2 | Tiempo con un año de datos sintéticos | La lista de meses responde en menos de 3 s con dos millones de vistas | `evidencia/tiempos-un-anio.txt` | HECHO |

### H1.S5 — Nada se cobra dos veces (pedidos de R5 y de la orquestadora)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Freno a la cuenta con un mes facturado de más | No se liquida ningún mes de esa cuenta y el caso sale en la lista con su importe | `CU114FacturadoDeMasTest` | HECHO |
| H1.S5.M2 | Importe por acumulado | Una campaña de tres meses a 0,0001 suma su gasto redondeado una vez | `ConsumoSinFacturarTest` | HECHO |
| H1.S5.M3 | Unir con la punta definitiva de #998 | Suites, esquema dos veces y contrato 4.2.0 | `evidencia/union-con-998.txt` | HECHO |
| H1.S5.M4 | Control exacto del gasto de la campaña | Una diezmilésima de diferencia avisa; quien quedó en el tope al corregirse, no | `CU114ConsumoTardioTest.controlDiario` | HECHO |
| H1.S5.M5 | La consulta dice si la cuenta está frenada y la pantalla no ofrece liquidar | `cuentaFrenada` en verdadero → aviso y sin botón | `pantalla-de-liquidacion.spec`, `visual-liquidacion` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La consulta recorre todo el historial de vistas y clics | Lenta con volumen | Corre de madrugada o a pedido de Contabilidad; medir antes de producción |
| #998 cambia al unir #977 | Integración | Rama apilada; E8 avisó que sólo cambia por la unión |
