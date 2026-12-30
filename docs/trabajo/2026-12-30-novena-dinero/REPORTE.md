> **AVANCE: 8 / 11 — 72,7 %.** Sin hacer: aviso y reclamo antes de cobrar (M6) y reembolso de otros canales (M10). La pantalla del reparto (M11) está a medias. **Mientras falte M6 no se enciende la entrega ni se cobra.**

# Reporte — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-dinero-20261230` · PR en borrador #1237
- Peldaño: `TESTED` (suites de la CI y pruebas dirigidas). Nada se ejercitó en un entorno corriendo.

## Completado
| ID | Qué se logró | Evidencia |
|---|---|---|
| M1 | Tesorería pide y Contabilidad aprueba; quien tiene un permiso no puede tener el otro | CI: corredores (CU245, `CU08ParesIncompatiblesTest`) |
| M2 | Cuenta suspendida: vence sin recargo; al volver no cuentan los días suspendidos ni hay gracia extra | `CU21RecargoSuspendidoTest` |
| M3 | Un caso de mora anulado se reemplaza por uno nuevo, con su plazo completo | CI: `garantia` CU25 |
| M4 | Recargos sobrantes según lo pagado, una persona prepara y otra autoriza, en el servidor y en la base (R-GAR-33); apagado | `CU29RecargosSobrantesTest`, `RepartoDeRecargosWebTest` |
| M5 | Lo recuperado entra al saldo de quien lo esperaba, con asiento; apagado y no arranca sin cuentas | `CU245EntregaDeLoRecuperadoTest` |
| M7 | La pérdida la pide Contabilidad y la autoriza Dirección; apagado | `CU245PerdidaWebTest` |
| M8 | La orden de cobro nueva es la cuota, sin comisión; la vieja no cambia | `aportes` CU21* 267/267 local y CI |
| M9 | Cuentas propuestas solo en `local` y `test`; en el real, vacías | tabla de abajo |

La salida literal es la de la CI del commit de código de la rama.

## A medias
| ID | Qué anda | Qué no anda o no se vio | Qué falta | Dónde |
|---|---|---|---|---|
| M11 | `/operacion/recargos-sobrantes` compila y pasa las pruebas de rutas y menú | Sin prueba propia ni capturas; pide el identificador del grupo a mano y no lista lo pendiente | prueba, capturas y listado | `rutas/operacion/recargos-sobrantes/` |

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| M6 · aviso y reclamo antes de cobrar | TODO | Trabajo, no una decisión. Diseño abajo. El sistema todavía **no impide** cobrar sin aviso |
| M10 · reembolso de otros canales | TODO | El de QR ya vuelve al saldo detrás de `REEMBOLSO_DE_OTROS_CANALES_HABILITADO`. Los demás canales no se anotan en el núcleo (`ConsumoDeAportes`): acreditarlos crearía saldo sin plata detrás |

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
- Entrega: movimiento `AJUSTE_OPERATIVO` (no `DEVOLUCION`: R-BIL-51 la rechaza por no salir del movimiento original), D custodia puente / H persona, asiento D POR_DEVOLVER 30 / H saldo de personas 30.
- Cuadre desde el mayor: `unaSolaVezYCuadrando` suma debe = haber = 30,00.
- Idempotencia: reparto, `uq_devolucion_fondo_participante` y `dosFirmas`; entrega, clave `restitucion-entrega:<acto>`: la segunda autorización no entra.
- Redondeo: proporción hacia abajo; los centavos sobrantes se asignan por orden de identificador (`residuoYRepeticion`: 3,34 / 3,34 / 3,33).
- Reversa: un recargo reversado no se reparte (`elReversadoNoSeReparte`). La reversa de una entrega ya hecha **no existe**.

## Evidencia
CI del PR #1237. Fallos que encontró la CI y se corrigieron: columna `monto_por_recargos` que no llegaba a una base existente; la entrega chocaba con R-BIL-51; rutas nuevas sin pantalla y sin declarar como salida de dinero.

## No cubierto
- Navegador a mano, app, capturas de la pantalla del reparto y del botón de Dirección.
- La entrega se probó agregando a mano la pata de quien esperaba: el caso de origen es una recarga.
- Se tocaron dos pruebas de `identidad` (otro lote) por los permisos nuevos.
- Fondos ya cerrados con recargos dentro no se vuelven a repartir.
- Comisión: se borraron `ComisionDePasanaku*` y sus pruebas (código retirado). El pacto `aportes-tarifas-cotizar-comision.json` queda porque `tarifas` lo lee; `APORTE_ACREDITADO` se sacó de `tarifario_vigente_incompleto.sql`, que otro lote también puede tocar.

## Desvíos del plan
`PLAN.md` se escribió después de empezar las decisiones 3, 6 y 7.

## Riesgos residuales
- Con una sola persona en Contabilidad que además participó en el reverso, nadie aprueba (R-BIL-62).
- Un aviso de suspensión atrasado puede encontrar el recargo ya generado.
- El reparto esperando firmas no avisa a nadie: hay que conocer el grupo.
- La persona ve la entrega como «Ajuste» en su extracto.
- Corregir un pago ya entregado se rechaza: esa reversa no existe.

## Decisiones y ambigüedades
| Pregunta | Recomendación |
|---|---|
| Reparto de recargos: se puso que prepara Tesorería/Finanzas (`FONDO_ADMINISTRAR`) y autoriza Contabilidad | Dejarlo así |
| ¿Quién resuelve el reclamo de quien debe? | Contabilidad, sin parte en el caso |
| Efectivo al organizador: ¿se «reembolsa» al saldo plata que nunca entró? | No |
| ¿Cuenta nueva 2.1.05 o usar 2.1.04? | 2.1.05 |
