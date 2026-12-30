> **AVANCE: 2 / 10 — 20 %.** El resto está escrito y esperando la CI (M1, M4, M5, M7, M8, M9) o sin hacer (M6, M10).

# Reporte — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-dinero-20261230`
- Peldaño del lote: `WRITTEN` para lo escrito después de la última prueba; `TESTED` local en M2 y M3.

## Completado
| ID | Qué se logró | Evidencia |
|---|---|---|
| M2 | Cuenta suspendida: la cuota vence sin recargo; al volver, el atraso no cuenta los días suspendidos y no hay gracia extra | `aportes integrationTest --tests '*CU21*'`: 277/277, incluye `CU21RecargoSuspendidoTest` |
| M3 | Un caso de mora anulado a mano lo reemplaza una persona, con su plazo completo | `garantia integrationTest --tests '*CU25*' '*CU29*'`: solo fallan las dos de Kafka (sin Docker) |

## A medias
| ID | Qué anda | Qué no anda o no se vio | Qué falta | Dónde |
|---|---|---|---|---|
| M1 | Contabilidad autoriza, Tesorería no (CU245 26/26 y web 5/5 antes de sumar M5 y M7) | Par `TESORERIA_OPERAR`/`RESTITUCION_AUTORIZAR` sin prueba corrida | CI | seeds, `SegregacionDeFuncionesTest` |
| M4 | Una prepara y otra autoriza, exigido en el caso de uso y en la base (R-GAR-33); `CU29RecargosSobrantesTest` 6/6 | Prueba web de permisos sin correr; no hay pantalla ni listado de pendientes | CI; pantalla | `FirmasDelReparto`, `garantia.yaml` 7.2.0 |
| M5 | Escrito y apagado (`RESTITUCION_DEVOLVER_HABILITADO`) | La primera corrida falló (las billeteras no se veían); corregido y sin volver a correr | CI. Corregir un pago ya entregado se rechaza: falta su reversa | `EntregaDeLoRecuperado` |
| M7 | La pide Contabilidad y la autoriza Dirección (`RESTITUCION_ASUMIR`); sigue apagado | Sin correr; el portal no le ofrece a Dirección el botón | CI; portal | `RutasDeRestituciones` |
| M8 | La orden nueva es la cuota; la vieja se asienta como se vio | Sin correr tras borrar el cliente de tarifas | CI | `CU21EmitirOrdenDeCobro` |
| M9 | Propuesta cargada en perfiles `local` y `test`, solo BOB | El contador no la confirmó | CI; confirmación | `application-local.yml`, `application-test.yml` |

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| M6 · aviso y reclamo antes de cobrar | TODO | Trabajo, no una decisión. Diseño abajo. **Mientras no exista, no encender `RESTITUCION_DEVOLVER_HABILITADO` ni cobrar**: el sistema todavía no lo impide |
| M10 · reembolso de otros canales | TODO | El reembolso por QR ya vuelve al saldo detrás de `REEMBOLSO_DE_OTROS_CANALES_HABILITADO`. Los demás canales no se anotan en el núcleo (`ConsumoDeAportes`): acreditarlos crearía saldo sin plata detrás |

### Diseño de M6 (no escrito)
1. `nucleo-financiero`: tablas de aviso y reclamo por reverso y persona; la base rechaza autorizar `RECUPERADA`, `PAGO` o `ACUERDO` sin aviso vencido o con reclamo abierto.
2. El plazo es `politica_incumplimiento.plazo_descargo_dias` de `garantia`: consume `nucleo_financiero.restitucion_requerida` y contesta `garantia.restitucion_plazo_fijado {reversoId, dias}`.
3. Aviso (otro lote, `notificaciones`): consume `nucleo_financiero.restitucion_avisada {referenciaId, usuarioId, monto, moneda, plazoDias}` y contesta `notificaciones.aviso_guardado {tipo: "RESTITUCION_HABILITADA", referenciaId, usuarioId, guardadoEn, fechaLimite}`. Con un doble se prueba: guardado; guardado justo en el límite o repetido; de otra persona o con fecha futura.

## Cuentas propuestas para el contador
| Cuenta lógica | Cuenta del plan | Naturaleza | Para qué | Asiento de ejemplo (Bs 30) |
|---|---|---|---|---|
| RESTITUCION_COBRADA | 1.1.02 Bancos recaudadores | Deudora (activo), madre 1.1 | La plata recuperada que entra | D 1.1.02 30 / H 2.1.04 30 |
| RESTITUCION_POR_DEVOLVER | 2.1.04 Saldos en suspenso no identificados | Acreedora (pasivo), madre 2.1 | Lo recuperado que todavía no llegó a quien lo esperaba | Entrega: D 2.1.04 30 / H 2.1.01 30 |
| RESTITUCION_PERDIDA | 5.2.01 Pérdidas por riesgo operativo | Deudora (egreso), madre 5.2 | Lo que la empresa da por perdido | D 5.2.01 30 / H 2.1.04 30 |

Se reutilizan cuentas; no se creó ninguna. 2.1.04 es «no identificados» y acá la persona sí está identificada: preguntar si abren una 2.1.05 «Restituciones por entregar». USD queda sin definir. Falta la comprobación al arrancar para la pérdida: hoy, sin cuenta, responde `AP-CU245-05`.

## Plata (regla 91.6)
- Asientos: los de la tabla; reparto de recargos: D fondo de garantía / H saldo de personas (propuesta en `garantia.fondo_devuelto`).
- Idempotencia: reparto, `uq_devolucion_fondo_participante` y `dosFirmas`; entrega, clave `restitucion-entrega:<acto>` (prueba sin correr).
- Redondeo: proporción hacia abajo; los centavos sobrantes se asignan por orden de identificador (`residuoYRepeticion`: 3,34 / 3,34 / 3,33).
- Reversa: un recargo reversado no se reparte (`elReversadoNoSeReparte`). La reversa de una entrega ya hecha **no existe**.

## Evidencia
Comandos en las tablas; la CI de la rama es la evidencia de lo que falta.

## No cubierto
- Navegador, app, Kafka local, pantallas del reparto y de Dirección.
- Fondos ya cerrados con recargos dentro no se vuelven a repartir.
- Comisión: se borraron `ComisionDePasanaku*` y sus pruebas (código retirado). El pacto `aportes-tarifas-cotizar-comision.json` queda porque `tarifas` lo lee; `APORTE_ACREDITADO` se sacó de `tarifario_vigente_incompleto.sql`, que otro lote también puede tocar.

## Desvíos del plan
`PLAN.md` se escribió después de empezar las decisiones 3, 6 y 7.

## Riesgos residuales
- Con una sola persona en Contabilidad que además participó en el reverso, nadie aprueba (R-BIL-62).
- Un aviso de suspensión atrasado puede encontrar el recargo ya generado.
- El reparto esperando firmas no avisa a nadie: hay que conocer el grupo.

## Decisiones y ambigüedades
| Pregunta | Recomendación |
|---|---|
| Reparto de recargos: se puso que prepara Tesorería/Finanzas (`FONDO_ADMINISTRAR`) y autoriza Contabilidad | Dejarlo así |
| ¿Quién resuelve el reclamo de quien debe? | Contabilidad, sin parte en el caso |
| Efectivo al organizador: ¿se «reembolsa» al saldo plata que nunca entró? | No |
| ¿Cuenta nueva 2.1.05 o usar 2.1.04? | 2.1.05 |
