> **AVANCE: 17 / 22 — 77,3 %.** Lo dirigido está en verde; la integración completa, e2e, a11y e imágenes quedan para la CI de la unión.

# Reporte — Octava tanda: reversos, restituciones y arreglos que no se habían unido

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reversos-octava-20261228`
- Unida la séptima aprobada (`ed537ea0e`). Contrato `nucleo-financiero` 3.58.0, `aportes` 4.17.0.
- Peldaño de evidencia: `TESTED` en servidor y specs del backoffice; sin verificar en el navegador ni en la app.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Pedir un reverso y ver las devoluciones | integración `CU14*`, `CU19*`, `CU192*`; `webTest`; `test:front` | PASS |
| H2.S1.M1 | Esquema dos veces sobre base con semillas, **sin volumen** (no hubo filas de operación) | `aplicar.sql`, `sembrar.sql`, `aplicar.sql` | sin diferencias de estructura |
| H2.S1.M2–M3 | Restitución entre dos personas; asumir la pérdida apagado | integración `CU245*` | 19/19 |
| H3.S1.M1 | Repetir una cuota pagada sin `grupos` | `CU21RepetirSinOtrosServiciosTest` | 3/3 |
| H3.S1.M2 | Formato de importes en Cumplimiento | `test:front` | PASS |
| H5.S1.M1 | Quien pidió retira su solicitud; la ajena, 403 `AP-SEG-01` | `webTest` `ReversoCuatroOjosWebTest` | 12/12 |
| H5.S1.M2 | Una restitución descuenta lo devolvible (reembolso, reverso y cierre), con candado en la base | `integrationTest` `CU245UnaSolaDevolucionTest` | 7/7 |
| H5.S1.M3 | Declarado el pago pendiente y quién cierra; con cuentas vacías no se pide ningún acto | `integrationTest` `CU245RechazosTest` | 7/7 |
| H5.S1.M4 | ALR-19 ya no ofrece asumir la pérdida | `verificar_*.py`, `alertas/test_*.py` | 0 |
| H4.S1.M3 | Verificadores | `verificar_*.py`, `test_*.py` | 0 |
| H4.S2.M1–M4 | Séptima unida, listado de reembolsos con quién aprobó, compilación de `notificaciones`, archivo del backoffice | ver PLAN | PASS |

`CU19ListadoTest`: la prueba esperaba `EJECUTADO` al aprobar (ahora `APROBADO` hasta que confirma el libro) y, al
confirmar, el listado perdía quién aprobó. Corregido en `ReembolsosRepositorio`; rojo antes, verde después.

## A medias
### H2.S1.M4 — Pantalla de Restituciones
- Qué anda: specs de Vitest.
- Qué no anda: sin observar en navegador.
- Qué falta exactamente: `restituciones.e2e.ts` con capturas miradas.
- Dónde quedó: la rama, compila.

### H3.S1.M3 — Extracto en la app
- Qué anda: `dart analyze --fatal-infos` sin avisos.
- Qué no anda: sin observar.
- Qué falta exactamente: `flutter test test/billetera --dart-define=PAGOS_DE_PRUEBA=true` y captura.
- Dónde quedó: la rama.

### H4.S1.M1, M2, M4 — Cierre
- Qué anda: regeneración completa aplicada y commiteada; `testClasses`, `spotlessCheck`, `testBarrido`, `test`, `webTest` de `aportes`, `auditoria`, `nucleo-financiero`, `notificaciones`; `contractTest` de los tres primeros; lint, typecheck y `test:front` (2738/2738).
- Qué no anda: nada visto en rojo de lo que corrió.
- Qué falta exactamente: segunda corrida de `regenerar.sh` en 0; integración completa por servicio; `test:a11y` (cortada a pedido del cierre).
- Dónde quedó: la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asumir una pérdida | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide; Contabilidad define las tres cuentas de CU-245 |
| Pagar a quien esperaba el reverso | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide. Hasta entonces las seis cuentas no se cargan |
| Quién cierra una restitución | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide sobre los cargos `TESORERIA` y `FINANCE_MANAGER` |

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt), [pruebas-2026-12-29.txt](./evidencia/pruebas-2026-12-29.txt) y
[pruebas-cierre.txt](./evidencia/pruebas-cierre.txt) y
[pruebas-revision.txt](./evidencia/pruebas-revision.txt) (incluye un `testBarrido` que se había informado en verde y no lo estaba). Artifact de capturas: ninguno, no se tomaron.

## No cubierto
Docker y Kafka (no se levanta Docker en la Mac; `CU80AvisosDelExpedienteKafkaTest` no corrió), integración completa,
`test:a11y`, `flutter test`, e2e, capturas, retiro de cada arreglo, evidencia de dinero 91.6 y sección de seguridad 90.6.

## Desvíos del plan
La integración corrió contra una PostgreSQL local (`ComoElServicio` y `pesado-db.sh`) y no contra el contenedor.

## Arreglos tras la aprobación de c009f3298

- Motivo propio `APORTE_EN_RESTITUCION` cuando la devolución quedó pendiente: en el rechazo del libro y en `aporte_cerrado` (campo opcional `motivo`). El texto dice que todavía no se pagó; el mismo criterio en `AP-CU19-07`. No se dice cómo ni cuándo se paga.
- Backoffice: «Retirar mi pedido» en Contabilidad > Devoluciones, solo sobre el reverso propio pendiente; el diálogo de motivo se comparte con Devoluciones por autorizar.
- Salida: nucleo 321/0 (unidad) y 65/0 (integración `CU245*`, `CU215*`, `CUConsumoDeReembolsos*`); aportes 138/0 (unidad) y 140/0 (integración `CU19*`, `CU14Reversa*`); backoffice 460/0 (contabilidad, por autorizar, tareas por rol), lint y typecheck rc=0.
- No cubierto: Docker, Kafka, e2e, `test:a11y`, capturas de la pantalla.

## Riesgos residuales
- **Riesgo previo, sin arreglar (entrega con restitución que devuelve el banco).** Una entrega cuyo reverso quedó como restitución y que después el banco devuelve cae en `ReversarConBilletera` con `AP-CU14-01` «ya volvió por otra vía». El mensaje es falso (no volvió por otra vía) y la plata que sí volvió del banco queda sin asentar ni mover: el evento se reintenta y termina en la cola de fallidos.
- **Rescate de inversiones (CU-125) y `fn_bil_restituido`** (verificado solo por lectura, sin tocar). El límite R-BIL-39 (`fn_bil_capital_en_custodia`) no descuenta restituciones: cuenta solo reversos con transacción. Para que haya restitución de una `INVERSION`, la custodia tiene que no alcanzar (`permite_saldo_negativo = false`) aun con capital vivo en la orden, cosa que R-BIL-39 impide mientras todo movimiento de custodia esté atado a su orden. No encontré un camino normal; queda como hueco latente: si la custodia estuviera corta (por ejemplo, rescates anteriores a la regla, sin orden) y después se repusiera, un rescate de esa orden pagaría el capital que ya figura como restitución pendiente. Restituir un `RESCATE_INVERSION` no tiene ese problema: el capital no vuelve a la orden.
- **Orden de despliegue del motivo nuevo:** con un `aportes` anterior, `APORTE_EN_RESTITUCION` del libro se anota como «Se cerró sin devolver nada», pero el aviso de cierre del grupo se sigue anotando como «ya se devolvió». Desplegar `aportes` antes que o junto con `nucleo-financiero`.
- Permisos: pedir un reverso exige `REVERSO_SOLICITAR` (semillas y menú cambian); quien solo autoriza ya no pide.
- Despliegue: el esquema de CU-245 (`acto_de_restitucion`, `cuota_de_restitucion`, reglas) va antes que el servicio.
- Variables nuevas en `docker-compose.coolify.yml`: seis `CUENTA_LOGICA_RESTITUCION_*` (vacías, sin decisión) y
  `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` (`false`).

## Decisiones y ambigüedades
- **Pago pendiente de decidir.** `RECUPERADA`, `PAGO` y `ASUMIDA` acreditan «por devolver» y ninguna operación le paga a quien esperaba el reverso. No se inventó ese pago. **Las seis cuentas** (`CUENTA_LOGICA_RESTITUCION_{COBRADA,PERDIDA,POR_DEVOLVER}_{BOB,USD}`) **no se cargan hasta decidirlo**; vacías, ningún acto se puede pedir ni autorizar (`AP-CU245-05`, `CU245RechazosTest`).
- **Consecuencia de la regla nueva:** una restitución pendiente o cerrada ya no vuelve por reembolso ni por el cierre del grupo (R-BIL-51). `aportes` recibe `reembolso_rechazado`. Mientras el pago no se decida, esa persona no tiene otra vía.
- **Puede no haber quien cierre.** `TESORERIA_OPERAR` está solo en `TESORERIA` y `FINANCE_MANAGER`, y ambos tienen además `REVERSO_SOLICITAR`. Cerrar pide dos personas sin parte en el reverso: con una por cargo, si una lo pidió o autorizó, no queda quien cierre.
- **CU-14 no mira salidas frenadas** (negocio frenado, condición 84). Decisión provisoria ya registrada (`2026-12-25-e1-negocio-frenado`, PLAN y REPORTE): devolverle al comprador una venta no es plata que saque el negocio. Se escribió para la devolución por reclamo; CU-14 pide dos operadores y no un reclamo. A confirmar con Cumplimiento.
- **Cruce con la decisión 9** (una cuota por QR devuelta vuelve al saldo): si el reverso cae en restitución (el grupo ya gastó la plata) no se acredita saldo. `REVERSO_DE_CUOTA_CON_QR_HABILITADO` sigue apagado.
- Ningún camino de la aplicación anula o rechaza una restitución; la base sí la descuenta del cálculo si queda `RECHAZADO`.
- Retirar la solicitud propia es por API; el backoffice no le muestra ese botón a quien solo pide.
- Pedir un reverso exige solo `REVERSO_SOLICITAR`; quien autoriza ya no pide. A confirmar en la revisión.
- Lo recuperado resta en los indicadores el día en que se asienta; el día original no cambia.
- `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` queda apagado. A confirmar con el dueño.
