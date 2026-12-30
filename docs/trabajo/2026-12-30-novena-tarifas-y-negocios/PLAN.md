# Plan — novena tanda · tarifas y negocios

- Fecha: 2026-12-30 · Rama: `claude/f1-novena-tarifas-y-negocios-20261230` · Predecesor: octava tanda
- Resultado observable: las seis decisiones del dueño quedan cumplidas y demostradas, o declaradas con lo que falta.
- Kill-test: un rol con `CATALOGO_EDITAR` cambia un precio; una persona sin `COMPLETO` queda de representante; una cuota cotiza comisión.
- Orden pedido: 3, 6, 1, 5, 4, 2.

## Alcance
- IN: `tarifas`, `erp`, `publicidad`, `notificaciones` y sus pantallas; líneas propias de la siembra de roles.
- OUT: `aportes`, `nucleo-financiero`, `grupos`, `garantia`, `cumplimiento`, `auditoria`, `identidad`, `kyc`.
- Ambigüedades: quién «va a pagar» una tarifa nueva si los grupos congelan la suya (dueño); norma del SIN para anular (dueño/contador).

## H1 — Los precios no los cambia quien edita el catálogo (decisión 3)
**CA:** dado un token con `CATALOGO_EDITAR`, cuando llama a una ruta que cambia un precio, entonces recibe 403.
**DoD:** `tarifas:integrationTest` dirigido en verde.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba negativa de todas las rutas de precio | 403 en cada una y ningún caso de uso llamado | `tarifas:webTest --tests '*CatalogoNoCambiaPreciosWebTest'` | HECHO |

## H2 — El representante necesita el nivel más alto (decisión 6)
**CA:** dado un negocio, cuando se designa a alguien con nivel menor a `COMPLETO`, entonces 409 `AP-CU143-04`; quien ya representa sigue y figura con la verificación pendiente.
**DoD:** pruebas dirigidas de `publicidad`.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Exigir `COMPLETO` al designar, sin variable que lo baje | BASICO e INTERMEDIO → 409; COMPLETO → designado | `ConfiguracionDeSociosTest`, `CU143*` | HECHO |
| H2.S1.M2 | Marcar en el expediente al representante que no llega | campo `verificacionPendiente` en el contrato | `ExpedienteDeSocioWebTest` | HECHO |

## H3 — Aviso de cambio de tarifa solo a quien va a pagar (decisión 1)
**CA:** dado un cambio de tarifa, cuando se avisa, entonces solo reciben aviso quienes la van a pagar.
**DoD:** prueba de `notificaciones`.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Establecer qué existe del envío | con archivo y línea | búsqueda en el repositorio | HECHO |
| H3.S1.M2 | `notificaciones` consume `tarifas.tarifario_en_preaviso` y avisa con `TARIFARIO_MODIFICADO`, apagado | a quien le va a regir, por tandas, una vez por persona y tarifario, falla de un canal tolerada | `notificaciones:integrationTest` dirigido | HECHO |
| H3.S1.M3 | Emitir `aviso_de_tarifario_guardado` una vez, cuando la última persona lo tiene | no sale si falta alguien ni con `diasPreaviso` 0 | la misma prueba | HECHO |

## H4 — Reclamo por una compra: Reclamos propone, Tesorería aprueba (decisión 5)
**CA:** dado un reclamo con propuesta, cuando confirma alguien que no es de Tesorería, entonces 403.
**DoD:** siembra regenerada y prueba de la siembra en verde.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | `RECLAMO_DE_ENTREGA_CONFIRMAR` solo para `TESORERIA`, también en bases ya sembradas | los tres cargos anteriores lo pierden | prueba con la siembra | HECHO |

## H5 — Anular una factura emitida con dos personas (decisión 4)
**CA:** dado que Contabilidad pide anular, cuando **Dirección** aprueba, entonces queda aprobada; Contabilidad no aprueba, Dirección no pide y nadie hace las dos cosas. Función apagada.
**DoD:** pruebas de `tarifas` con base.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Tabla `pedido_anulacion_factura` y R-TAR-33 | un pedido vivo por factura, dos personas, resuelto no cambia; la factura no cambia | `prueba_humo.sql` R-TAR-33 sin FALLA | HECHO |
| H5.S1.M2 | Pedir, aprobar y rechazar, apagado por interruptor | apagado rechaza; repetir no duplica; dos que aprueban a la vez dejan una firma | `tarifas:integrationTest --tests '*CU32Anulacion*'` | HECHO |
| H5.S1.M3 | Rutas, permisos (pide Contabilidad, aprueba Dirección) y contrato | matriz negativa: sin token, otro permiso, pedir sin aprobar y al revés | `tarifas:webTest --tests '*AnulacionDeFactura*'` | HECHO |
| H5.S1.M4 | Pantalla del backoffice | cargando, vacío, error y con datos; apagada lo dice | `yarn ng test` de la carpeta | HECHO |
| H5.S1.M5 | Siembra, catálogos, Postman y compose al día | verificadores verdes | `scripts/regenerar.sh` y `verificar_*.py` | HECHO |
| H5.S1.M6 | Siembra aplicada dos veces sobre base ya sembrada | la segunda no cambia nada | salida en `evidencia/` | HECHO |
| H5.S1.M7 | La pantalla del representante muestra la verificación pendiente | prueba que lo afirma | `yarn ng test` de socios | HECHO |

## H7 — «Qué grupos afecta» filtra por moneda (decisión posterior)
**CA:** dado un monto en BOB o USD que se propone o aprueba, cuando se mira la lista, entonces solo aparecen grupos sin arrancar en esa moneda.
**DoD:** pruebas del backoffice de la carpeta de parámetros.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Filtrar por la moneda del monto y quitar la lista de los que conservan | los de otra moneda y los ya arrancados no se listan | `yarn ng test` de `configuracion/parametros` | HECHO |

## H8 — IVA 13 % e IT 3 % provisorios (decisión posterior)
**CA:** dado el catálogo sembrado, cuando se calcula una comisión con fecha en que rigen, entonces no se rechaza por falta de IVA.
**DoD:** pruebas de la siembra de impuestos.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Procedencia «provisorio» en la siembra que ya carga las tasas | las dos filas la dicen; sembrar dos veces no duplica | `tarifas:integrationTest --tests '*Impuesto*' --tests '*SemillasSinRepetidos*'` | HECHO |

## H6 — Se retira la comisión del cobro por QR (decisión 2)
**CA:** dado cualquier tarifario, cuando se cotiza la cuota (`APORTE_ACREDITADO`), entonces la comisión es cero; lo ya cobrado no cambia.
**DoD:** pruebas de `tarifas` dirigidas.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `tarifas` no cobra sobre la cuota | cotización en cero aun con concepto porcentual | `tarifas:integrationTest` dirigido | HECHO |
| H6.S1.M2 | Escribir el cambio que falta en `aportes` | archivo y cambio exacto en el REPORTE | lectura del REPORTE | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ningún proceso otorga `COMPLETO` hoy | no se aprueba ningún negocio nuevo | avisar al dueño |


## Cambios del plan (2026-12-30)
- El coordinador pidió construir H5 y, con la decisión del dueño sobre el aviso (billetera activa a la que le rige la tarifa nueva, solo si algo sube o es nuevo), desbloquear H3.S1.M2.
- El dueño corrigió H5: aprueba Dirección, no otra persona de Contabilidad. Y pidió H7 (grupos por moneda), después del aviso.
- `GET /grupos/backoffice` ya trae `moneda`: no se toca el servicio. Un parámetro en porcentaje o días no tiene moneda: ahí no se filtra y la pantalla lo dice.

## H9 — Tercera pasada (2026-12-30)
**CA:** dado un precio con IVA, cuando se publica, factura o mide, entonces rige lo que decidió el dueño (se paga lo mismo; UIF con la cotización del día).
**DoD:** `tarifas` y `cumplimiento`: `test` e `integrationTest`.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Con IVA el precio siempre lo incluye | la base rechaza «aparte»; las filas de antes no rompen la aplicación ni la copia | `CU30RechazosTest`, `CU34ClonarPreciosTest` | HECHO |
| H9.S1.M2 | El guion no cambia el método con cobros sin facturar | los lista y no toca nada | `CU30ImpuestosDeLaSemillaTest` | HECHO |
| H9.S1.M3 | Cómo volver a IVA 1,21 e IT 0,31 | `por_tipo=no` da 1,21 / 0,31 | `CU30ImpuestosDeLaSemillaTest` | HECHO |
| H9.S1.M4 | 23:59 de La Paz con la fecha de la factura | 1,37 el 31; 1,18 el 1 | `CU32MetodoDelIvaTest` | HECHO |
| H9.S1.M5 | UIF con la cotización del día (decisión 38) | sin la del día queda «Sin cotización del día» y se completa al llegar | `CotizacionDeUmbralesRepositorioTest`, `PrimeraCorridaRepositorioTest` | HECHO |

## H10 — Fines de semana y feriados (2026-12-30)
**CA:** dado un día sin publicación del BCB, cuando se mide, entonces vale la última publicada y queda su fecha; un día hábil exige la suya.
**DoD:** `cumplimiento` `test` e `integrationTest`; `probar_con_el_rol.py`; `testBarrido`; verificadores.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H10.S1.M1 | Regla de la última publicada, con tope en configuración | hábil, fin de semana, feriado largo y sin cotización | `CotizacionDeUmbralesRepositorioTest` | HECHO |
| H10.S1.M2 | La falta de cotización avisa aparte (ALR-85) sin aflojar ALR-07 | reciente: ALR-85; vieja: ALR-07 | `probar_con_el_rol.py` | HECHO |
| H10.S1.M3 | Cada cobro sin facturar dice cómo se destraba | el error lista cuál y qué falta; el control no se saltea | `CU30ImpuestosDeLaSemillaTest` | HECHO |
