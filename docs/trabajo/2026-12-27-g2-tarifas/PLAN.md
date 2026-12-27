# Plan — Tarifas: nombres del catálogo, tarifa explícita, simulación pública y controles

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-26-tanda-tres`
- Resultado observable: `nucleo-financiero` y `tarifas` hablan con los nombres del catálogo, lo gratuito está escrito, y quien publica o despliega un tarifario sabe si le falta algo.
- Kill-test: `python3 scripts/verificar_tarifas.py` en rojo, o una operación hoy gratuita que cobre después del cambio.

## Hallazgos
- Origen: #1059, #1121, #1131, #1134, #1148 (apilados) y #1158. Se pasa solo lo propio de cada uno, sobre `b192dbb85`.
- Ya está en la base y no se repite: el pacto `publicidad-nucleo-financiero.json`, la fecha de la espera de 24 horas, `verificar_porcentajes.py`.
- Falta en la base: los hechos `RECARGA_ACREDITADA` y `RETIRO_EJECUTADO` en `CotizarOperacion.java:35-36`, `COMPRA_A_ALIADO` en el catálogo y su concepto.
- Números: `nucleo-financiero` 3.46.0 ya está en la base y 3.47.0 en otra rama: se usa 3.48.0. `tarifas` está en 5.5.0: se usa 6.5.0. R-TAR-29 está libre.
- `aportes` ya rechaza cuando no hay concepto, y el suyo está sembrado: no cambia.

## Alcance
- IN: los seis PR y el preaviso medido contra la versión que rige, con sus pruebas, generados, documentos de operación y textos de error del backoffice.
- OUT: #1139; cualquier valor de una tarifa; pantallas de la web y la app; cargar precios desde el backoffice.
- Ambigüedades registradas: ninguna que bloquee. El valor de cada tarifa lo decide una persona y no se toca.

## H1 — Las tarifas se nombran, se siembran y se controlan
**CA:** Dado el tarifario sembrado, cuando se carga saldo, se retira, se compra o se paga con QR, entonces se cobra lo mismo que antes, y una operación sin tarifa se rechaza.
**DoD:** pruebas de los módulos tocados, `aplicar.sql` dos veces, generados y verificadores al día.
**Estado:** HECHO

### H1.S1 — #1059 · Los nombres del catálogo y la comisión del QR
**CA:** Dado un pago con QR en el local, cuando se paga, entonces el negocio recibe el importe entero, por una política escrita. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Recarga y retiro con el hecho del catálogo | Viaja `RECARGA_ACREDITADA` y `RETIRO_EJECUTADO` | `*CotizadorPorHttpTest`, `*CU12PactoTarifasTest`, `*CU12ContraTarifasRealTest` | HECHO |
| H1.S1.M2 | Comisión del QR escrita | Con una tarifa de compra cargada, el QR no la usa | `*CU12PagoANegocioPorQrTest` | HECHO |
| H1.S1.M3 | El pacto de la compra, del lado que responde | Cada interacción da lo que dice el archivo | `*CU13PactoCompra*` | HECHO |
| H1.S1.M4 | Desde cuándo se puede retirar | AP-CU11-03 trae `disponibleDesde` | `*CU11RetiroRechazadoTest`, `*CuentaEnEsperaTest` | HECHO |
| H1.S1.M5 | Instructivo de la espera | Dice qué se carga y quiénes | `docs/operacion/espera-de-cuenta-nueva.md` | HECHO |

### H1.S2 — #1121 · Lo gratuito se escribe
**CA:** Dada una operación sin concepto, cuando se cotiza, entonces se rechaza y no se mueve plata. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Sembrar `COM_COMPRA` gratuito | La compra cotiza 0,00 | `aplicar.sql` dos veces y consulta | HECHO |
| H1.S2.M2 | Rechazo en los dos servicios | AP-CU30-01, sin `gratuita`; AP-CU13-11 al pagar | `*CU30CompraAAliado*`, `*CU13PactoTarifasTest`, `*CotizadorPorHttpTest` | HECHO |
| H1.S2.M3 | Control en CI | Un hecho sin concepto falla | `verificar_tarifas.py --self-test` | HECHO |

### H1.S3 — #1131 · Simulación pública de costos
**CA:** Dada una persona sin sesión, cuando consulta el costo de cargar o retirar, entonces ve el que se cobra. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `GET /comisiones/costo` | Misma cuenta que la cotización; no escribe nada | `*CU30SimulacionPublicaTest` | HECHO |
| H1.S3.M2 | Límite de pedidos en Kong | La ruta pública tiene `rate-limiting` | `generar_gateway.py` sin divergencia | HECHO |

### H1.S4 — #1134 · Control previo al despliegue
**CA:** Dado un ambiente sin una tarifa, cuando se corre la consulta, entonces dice PARAR y la nombra. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | La consulta | SEGUIR completa; PARAR incompleta | `psql -f despliegue/diagnosticos/tarifario_vigente_incompleto.sql` | HECHO |

### H1.S5 — #1148 · Una versión incompleta no entra en vigencia
**CA:** Dada una versión sin una tarifa que hoy existe, cuando se la pone en vigencia, entonces AP-CU34-08 y sigue la de antes. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | La comprobación contra la que rige | Incompleta: rechazo; completa: entra | `*CU34*` | HECHO |

### H1.S6 — #1158 · Porcentajes entre 0 y 1
**CA:** Dado un porcentaje fuera de rango, cuando se guarda, entonces la base lo rechaza. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S6.M1 | R-TAR-29 | 30, 1.0001 y −0.0001 no entran; 0.0035 sí | `*CU30RechazosTest` | HECHO |
| H1.S6.M2 | Consulta previa | Cero filas y SEGUIR en una base sana | `psql -f despliegue/diagnosticos/porcentajes_fuera_de_rango.sql` | HECHO |

### H1.S8 — El preaviso se mide contra la versión que rige (pedido durante el trabajo, commit aparte)
**CA:** Dada una versión publicada sin preaviso, cuando cobra más que la que rige, entonces AP-CU34-01, en el servicio y en la base. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S8.M1 | Una sola cuenta para el servicio y la base | Suba, concepto nuevo, piso, techo, tramo o impuesto futuro: no entra | `*CU34PreavisoContraLaQueRigeTest` | HECHO |
| H1.S8.M2 | Lo que sí entra | Rebaja respecto de la que rige, primera publicación y suba con su preaviso cumplido | la misma clase | HECHO |
| H1.S8.M3 | Cero días no es preaviso | No se publica y no habilita una suba | la misma clase | HECHO |

### H1.S9 — Lo que entra es lo que se avisó (revisión de H1.S8)
**CA:** Dada una versión avisada, cuando entra en vigencia, entonces cobra lo que se avisó o menos; si no, AP-CU34-01. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S9.M1 | Guardar lo avisado y compararlo al entrar | Precios, tramos, impuestos, moneda y redondeo; si sube, aviso nuevo | `*CU34LoAvisadoTest` | HECHO |
| H1.S9.M2 | Lo publicado no se edita | Conceptos, tramos, moneda y redondeo en uso; una versión no nace rigiendo, salvo en la siembra | la misma clase y `*CU34ReglasDeLaBaseTest` | HECHO |
| H1.S9.M3 | La misma cuenta que se cobra | Total con IVA e IT y los cuatro redondeos, iguales al centavo en el servicio y en la base | `*CU34MismaCuentaTest` | HECHO |
| H1.S9.M4 | Importe sin tramo | Cotizar: AP-CU30-01. Poner en vigencia: AP-CU34-08 | las dos clases | HECHO |
| H1.S9.M5 | Moneda, concepto nuevo gratuito, última que rigió y un concepto por hecho y orden | Otra moneda es suba; gratuito no; una sustituida lleva fecha; índice único | `*CU34LoAvisadoTest`, `*CU34ReglasDeLaBaseTest` | HECHO |
| H1.S9.M6 | Controles previos | Lista lo que se empieza a cobrar y pide confirmarlo; cuenta las filas que las reglas nuevas no admiten | `evidencia/diagnosticos.txt` | HECHO |
| H1.S9.M7 | Textos y ejemplo | AP-CU34-01, 07 y 08 en el backoffice; AP-CU30-01 con 422 en el simulado; instructivo para corregir una versión en preaviso | pruebas del backoffice y del simulado | HECHO |

### H1.S10 — El plazo empieza con el aviso, y nada cambia mientras se decide (revisión de H1.S9)
**CA:** Dada una versión avisada, cuando alguien quiere acortar su plazo o editarla a la vez que entra, entonces la base lo rechaza o lo hace esperar. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S10.M1 | La marca de la siembra es del dueño | Con el rol del servicio no se suma un concepto ni un tramo a lo que rige | `*CU34ElAvisoNoSeAcortaTest` | HECHO |
| H1.S10.M2 | El aviso dado no se mueve | Fecha, tipo, días y precios avisados quedan; un aviso nuevo toma la hora de la base | la misma clase | HECHO |
| H1.S10.M3 | Editar, avisar y poner en vigencia se esperan | Dos transacciones de verdad: la segunda espera y decide con lo que dejó la primera | la misma clase | HECHO |
| H1.S10.M4 | Código, versión, cierre y redondeo | Se fijan en `BORRADOR`; `SUSTITUIDO` solo desde `VIGENTE`; el redondeo es de centavos justos | `*CU34ReglasDeLaBaseTest` | HECHO |
| H1.S10.M5 | Consulta previa e instructivo | Frena solo por la que rige; el código incluye redondeo e impuestos; el instructivo se ensaya y corta solo | `evidencia/diagnosticos.txt`, `evidencia/instructivo-de-preaviso.txt` | HECHO |
| H1.S10.M6 | Pruebas que faltaban | Impuesto en la simulación, suba que solo da el redondeo, precios avisados escritos a mano | `*CU30SimulacionPublicaTest`, `*CU34MismaCuentaTest` | HECHO |

### H1.S11 — Dos personas a la vez (revisión de H1.S10)
**CA:** Dadas dos operaciones sobre el mismo tarifario, cuando corren a la vez, entonces ninguna se cae por la otra. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S11.M1 | Publicar la que sigue y poner en vigencia su base | Las dos terminan, con los casos de uso reales | `*CU34ALaVezTest` | HECHO |
| H1.S11.M2 | Corregir y avisar la misma versión de a dos | Van de a una; la segunda recibe R-TAR-02 | la misma clase | HECHO |
| H1.S11.M3 | Cierre y código del hecho | El cierre no va antes que el último del mismo código; el código de un hecho publicado no cambia | `*CU34ReglasDeLaBaseTest` | HECHO |
| H1.S11.M4 | Instructivo | Solo `confirmar=si` guarda; un `COMMIT` en el archivo de cambios no guarda nada; acepta una versión en `BORRADOR` | `evidencia/instructivo-de-preaviso.txt` | HECHO |

### H1.S12 — Relevos seguidos (revisión de H1.S11)
**CA:** Dados dos relevos del mismo código a la vez, cuando terminan, entonces los cierres quedan en orden y ninguno se rechaza por el reloj. **DoD:** los de la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S12.M1 | La hora se toma después de esperar | Dos `ponerVigente` del mismo código a la vez | `*CU34ALaVezTest` | HECHO |
| H1.S12.M2 | El cierre no va al futuro | Un minuto de margen por el reloj, y el orden se conserva | `*CU34ReglasDeLaBaseTest` | HECHO |
| H1.S12.M3 | Instructivo | Edición a mano: primero se toma la versión; frase sobre `BEGIN` | `docs/operacion/corregir-tarifario-en-preaviso.md` | HECHO |

### H1.S7 — Regresión
**CA:** Dados los módulos tocados, cuando se corren, entonces 0 fallas. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S7.M1 | Módulos y generados | 0 fallas y nada cambia | Gradle por partes, `regenerar.sh --rapido`, `verificar_*.py` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Orden de despliegue de la semilla y los dos servicios | Operaciones rechazadas en el medio | Se escribe en el reporte |
| Un ambiente con otra versión del tarifario | La semilla solo completa la versión 1 | La consulta de H1.S4 |
