# Plan — Lo que tarifas rechazaba: el negocio cobra su venta y la cuota emite su QR

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`, `aportes`, `tarifas`) · Predecesor: `2026-12-25-e1-dinero-servidor`
- Rama: `claude/e1-dinero-servidor-20261225-h5`, desde `dev`
- Resultado observable: cuando el negocio confirma la entrega, recibe el precio menos la comisión; hoy la compra queda en `PAGO_FALLIDO`. Y una persona puede emitir el QR de su cuota; hoy `tarifas` lo impide siempre.
- Kill-test: `POST /comisiones/cotizaciones` a la `tarifas` real con el token de servicio de `publicidad` y la clave que manda `nucleo-financiero` responde 400 o 403.

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| D1 | `CU13PagarAlAliado` manda la clave `comision-<id>`; el contrato exige UUID y `tarifas` responde 400 `AP-VAL-02` | `CU13PagarAlAliado.java:155`, `tarifas.yaml` `ClaveIdempotencia` |
| D2 | `nucleo-financiero` reenvía el token de servicio de `publicidad`; `cotizarComision` exige `BILLETERA_OPERAR` y responde 403 | `ClienteDeServicio.propagarElToken`, `ComisionesController.cotizarComision` |
| D3 | Los dobles de `tarifas` aceptaban cualquier clave y no miraban el permiso | `BaseDePagoAlAliado.TARIFAS_DOBLE` |
| D4 | Un pago que falla se deshace entero: la retención sigue `VIGENTE` y marcada, y repetir no paga dos veces (por clave y por retención) | `CU13PagarAlAliado.pagar`, R-BIL-24 |
| D5 | Hoy la compra trabada solo se retoma si el negocio vuelve a confirmar | `EntregaDeCompra.pagarSiCorresponde` |
| D7 | `CU21EmitirOrdenDeCobro` manda la clave `orden-comision:<obligación>:<clave>`: también 400. Ninguna orden de cobro de cuota se puede emitir (AP-CU21-12). Reproducido con las dos partes reales (`evidencia/pruebas.txt`) | `CU21EmitirOrdenDeCobro.java:103`, `ComisionDePasanakuPorHttp` |
| D8 | Solo tres piezas le mandan clave a `tarifas`: esas dos y `CotizarOperacion` (recarga y retiro), que ya manda un UUID. `inversiones` ya usa el mismo patrón hacia el libro | `LibroPorHttp.java:206` |
| D10 | El JSON de `nucleo-financiero` es estricto y `CotizadorPorHttp` no declara `desglose` ni `esNueva`: con cualquier tarifa cargada no puede leer el precio, y no sale ningún retiro, pago a un negocio ni compra. Hoy no se nota porque todo es gratuito | `application.yml:26`, `CotizadorPorHttp.Respuesta` |
| D9 | Ante dos pedidos iguales a la vez, `tarifas` contesta 409 «en proceso» al segundo | `FiltroDeIdempotenciaPersistida` |
| D6 | El filtro de idempotencia de `tarifas` guarda solo respuestas 2xx: un rechazo de antes no traba el reintento | `FiltroDeIdempotenciaPersistida` |

## Estándar consultado
RFC 9562 §5.3 (UUID por nombre): la clave se deriva del id de la operación, así cada reintento manda la misma sin guardar nada. OWASP API5:2023 (autorización por función): la excepción se da a un servicio, en una ruta y para un hecho.

## Alcance
- IN: la clave en `CU13PagarAlAliado` y en la orden de cobro de `aportes`, el permiso de `cotizarComision`, el pacto con sus dos mitades y las pruebas.
- OUT: `servicios/publicidad` (el reintento automático de `ENTREGA_CONFIRMADA` y `PAGO_FALLIDO` lo hace E3 en `ReintentoDePagos`, decisión de la orquestadora); el pago por QR, que va en #976.
- IN (revisión de R1): la cotización es de la cuenta que la pide (R-TAR-23): dos columnas opcionales y el índice único de `tarifas.cotizacion_comision`.
- Ambigüedades: ninguna.

## H1 — El pago al aliado se completa
**CA:** Dada una compra entregada, cuando `publicidad` pide el pago, entonces `tarifas` cotiza, el aliado recibe precio menos comisión en un asiento cuadrado y repetirlo no paga de nuevo.
**DoD:** pacto con dos mitades en verde, regresión de los dos servicios y recorrido con servicios reales. **Estado:** EN CURSO

### H1.S1 — Clave y permiso
**CA:** ninguna persona gana acceso. **DoD:** pruebas negativas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Clave UUID estable derivada de la retención | El reintento manda la misma | `:servicios:nucleo-financiero:integrationTest --tests '*CU13PactoTarifas*'` PASS | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | `cotizarComision` admite `SERVICIO_PUBLICIDAD` solo para `COMPRA_A_ALIADO` | Otro hecho, otra ruta, otro servicio y una persona sin permiso: 403 | `:servicios:tarifas:webTest --tests '*CotizarComisionDeNucleoPacto*'` PASS | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | La aplicación `tarifas` entera, con `svc_tarifas`, cotiza y rechaza lo que corresponde | 201, 422 gratuita, 400, 403 y una sola cotización con ocho pedidos simultáneos | `:servicios:tarifas:integrationTest --tests '*CU30CompraAAliadoRolReal*'` PASS | HECHO (`evidencia/pruebas.txt`) |

| H1.S1.M4 | Dos pagos de la misma retención van de a uno, aunque traigan claves distintas | Ocho a la vez sobre una compra trabada: un asiento | `:servicios:nucleo-financiero:integrationTest --tests '*CU13ContraTarifasReal*'` PASS | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | `nucleo-financiero` lee la respuesta completa de `tarifas` con su JSON de producción | Rojo sin el cambio, verde con él | `:servicios:nucleo-financiero:integrationTest --tests '*CU13*Tarifas*'` PASS | HECHO (`evidencia/pruebas.txt`) |

### H1.S2 — La orden de cobro de una cuota
**CA:** Dada una cuota, cuando la persona pide su QR, entonces la orden lleva cuota más comisión, y repetir no vuelve a cotizar. **DoD:** contra `tarifas` real. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Reproducir el fallo con `aportes` y `tarifas` reales | AP-CU21-12 antes del arreglo | `:servicios:aportes:integrationTest --tests '*CU21ContraTarifasReal*'` en rojo | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M2 | Clave UUID derivada del mismo texto; dos toques simultáneos dan la misma orden y una sola cotización | Emite, repite, rechaza sin permiso y seis a la vez | idem en verde | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M3 | Otra cuenta con la misma referencia y clave no cambia ni traba la comisión; la misma cuenta con otro importe recibe 409 | Compra de 120,00 cobra 6,00 y orden de 500,00 lleva 12,50 | `--tests '*ContraTarifasReal*' --tests '*CU30*'` PASS | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M5 | Nadie acepta la cotización de otra cuenta, y las semillas de dev y de volumen usan el índice nuevo | Dos corridas de cada semilla en base nueva: la segunda no inserta | `--tests '*CU30CotizacionAjena*'` PASS y `sembrar_*.sql` rc=0 | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M4 | Una cotización vencida sin orden no traba la clave | Pasado el rato se pide otra | `--tests '*CU21CotizacionVencida*'` PASS | HECHO (`evidencia/pruebas.txt`) |

### H1.S3 — Cierre
**CA:** sin regresiones. **DoD:** CI y recorrido real. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Regresión de `tarifas`, `nucleo-financiero` y `aportes`, y verificadores | 0 fallas propias | `check`, `integrationTest`, cobertura y `scripts/verificar_*.py` | HECHO (`evidencia/pruebas.txt`) |
| H1.S3.M2 | PR a `dev` y revisión de R1 | PR abierto | #991 | HECHO (la aprobación es de R1) |
| H1.S3.M3 | Recorrido con servicios reales sobre el commit | Compra `PAGADA`, debe = haber | Lo repite E4 | HECHO sobre `b029a5846` (ver REPORTE) |
| H1.S3.M4 | Reintentar un cobro después de un reinicio (P1 de T2): el cuerpo que va a `tarifas` sale siempre con los mismos bytes | Cinco arranques de Java contra la `tarifas` real reciben la misma cotización | `:servicios:nucleo-financiero:integrationTest --tests '*CU13ContraTarifasReal*'`, `:servicios:nucleo-financiero:test --tests '*CotizadorPorHttpTest*'` y `:servicios:aportes:test --tests '*ComisionDePasanakuPorHttp*'` PASS | HECHO (`evidencia/reinicio.txt`) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La alternativa de permiso abre más de lo debido | Un servicio cotiza cualquier cosa | Solo el hecho `COMPRA_A_ALIADO`; prueba de que es la única ruta que nombra a ese servicio |
| `nucleo-financiero` sube antes que `tarifas` | Sigue el 403, no se paga y se reintenta | Orden indistinto; nada se pierde |
