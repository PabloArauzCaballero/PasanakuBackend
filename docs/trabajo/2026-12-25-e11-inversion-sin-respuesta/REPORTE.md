# Reporte — Lo apartado para invertir no vuelve solo mientras el aliado no responda (condición 150)

> **AVANCE: 12 / 12 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h16`, sobre la cabeza de #1169 (8c647da7f)
- Peldaño de evidencia alcanzado: servidor y base `TESTED` con PostgreSQL real y el rol del servicio; pantalla, `VERIFIED` contra un doble del
  contrato. Nada se corrió con todos los servicios levantados juntos. Es para PRODUCCIÓN y no reabre las inversiones.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lo apartado para una inversión no vence a los 29, 30, 31 ni 400 días; las que ya tenían fecha la pierden | `CU13RetencionDeInversionTest` | PASS |
| H1.S1.M2 | El titular no lo suelta, ni por el servicio ni en la base (R-BIL-54); `inversiones` sí, una vez | la misma, y `CU13LiberacionDeInversionTest` | PASS |
| H2.S1.M1 | Primero se cobra y después nace la inversión. Con el libro caído: sin inversión, sin rendimiento, plata apartada (R-INV-11) | `CU122Test`, `CU122OrdenesSinRespuestaTest` | PASS |
| H2.S1.M2 | Un trabajo le vuelve a preguntar al aliado: 1, 2, 4… minutos y después cada hora, sin dejar de insistir; seis réplicas, una consulta | `CU122OrdenesSinRespuestaTest` | PASS |
| H2.S1.M3 | La persona ve «Estamos confirmando tu inversion» | la misma | PASS |
| H3.S1.M1 | Tesorería ve la lista por antigüedad; cada titular mostrado deja su rastro de lectura; 403 a los demás permisos | `CU122ResolverSinRespuestaTest`, `InversionesSinRespuestaWebTest`, `SeguridadWebTest` | PASS |
| H3.S1.M2 | Piden y autorizan dos personas distintas, con comprobante y desde las 24 horas; la base también lo exige (R-INV-12) | `CU122ResolverSinRespuestaTest` | PASS |
| H3.S1.M3 | Si el aliado contesta antes, manda su respuesta; mientras hay un cierre pedido la orden no se vuelve a mandar | la misma | PASS |
| H3.S1.M4 | Una confirmación que llega después de devolver queda como diferencia, sin cobrar nada | la misma | PASS |
| H3.S1.M5 | `fn_ops_ordenes_sin_respuesta(24)`: un número, sin importes ni personas | la misma | PASS |
| H3.S1.M6 | Pantalla «Inversiones sin respuesta»: pedir, autorizar y descartar | `inversiones-sin-respuesta.spec.ts` y `.e2e.ts` | PASS, 7 recorridos |
| H4.S1.M1 | Regresión de los servicios tocados y del front | [regresion.txt](./evidencia/regresion.txt) | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna del plan. Lo que hace falta para reabrir inversiones está en Decisiones.

## Evidencia de dinero (regla 91.6)
1. **Asientos**: el cobro sigue siendo el de CU-13, una transacción que cuadra (titular → custodia de inversión). No se agregó ninguno.
2. **Idempotencia**: la misma clave de pedido devuelve el mismo cierre; autorizar dos veces libera una vez; el débito y la liberación usan la clave
   de siempre, y la base no admite las dos para una orden (`uq_instruccion_libro_desenlace_de_orden`).
3. **Cuadre**: `CU122Test` compara lo que queda en la billetera más la inversión contra el saldo inicial.
4. **Reversa**: una orden que no se hizo se libera entera; una cobrada se devuelve por rescate o reverso, que no cambian.
5. **Redondeo**: ninguno nuevo. Las cuotas se validan contra importe / valor de cuota, seis decimales hacia abajo.

## Seguridad (regla 90.6)
- Amenazas: que una persona sola decida sobre plata ajena; que se libere algo que el aliado tomó; que se confirme sin cobrar.
- Controles: `TESORERIA_OPERAR` en las cuatro rutas, dos personas en el servicio y en la base, última consulta al autorizar, R-INV-11 en la base.
- Prueba negativa: participante, administrador, auditor y quien solo opera inversiones reciben 403.
- Riesgo residual: dos personas de Tesorería de acuerdo pueden cerrar con un comprobante falso; queda quiénes, cuándo y con qué número.

## Evidencia
- [regresion.txt](./evidencia/regresion.txt) · [esquema-tres-bases.txt](./evidencia/esquema-tres-bases.txt): nuevo, desde test y desde dev,
  aplicado dos veces, 0 diferencias.
- Capturas: 24 tomadas en móvil, tablet y escritorio, claro y oscuro. Miradas: escritorio y móvil en los dos temas, y tablet en parte;
  las demás solo pasaron el control automático de contraste y desborde. No se versionan ni están publicadas todavía.

## No cubierto
- El aliado real: hoy solo existe un simulador. Qué contesta, cuánto tarda y si repite una referencia está supuesto en el contrato del puerto.
- Todos los servicios levantados juntos (tampoco el humo de esta punta), y Kafka: el aviso `posicion_constituida` no cambió de forma, pero ahora sale con el cobro.
- La alarma en sí: la función está; el aviso a los responsables lo arma E6.
- La app no tiene pantallas de inversión: el mensaje viaja en el contrato.
- El archivo del comprobante no se adjunta: se guarda su número.

## Desvíos del plan
Están en «Cambios al plan» del PLAN.

## Riesgos residuales
- **Orden de despliegue**: núcleo antes que `inversiones`. Al revés, lo apartado puede vencer a los 30 días como hoy.
- La plata apartada ya no vuelve sola en ningún caso: si nadie atiende la lista, la persona espera. Por eso la alarma es requisito para reabrir.
- Alguien puede apartar su propia plata llamando a la API como si fuera una inversión, sin orden: queda apartada hasta que se la liberen a mano.
- Dos corridas del recorrido de navegador fallaron: una porque la sección no se abría con ese permiso (corregido en `secciones.ts`), y otra
  porque la prueba no esperaba a salir de la pantalla (corregida la prueba).

- **Condición nueva, antes de reabrir**: una confirmación tardía se ve pero no se puede cerrar. La anotó la orquestadora; no se hizo acá.
- Una orden vieja cuya retención ya venció no se puede cobrar: la plata volvió. La consulta
  [retenciones-vencidas-con-orden-abierta.sql](./evidencia/retenciones-vencidas-con-orden-abierta.sql), de solo lectura, dice si hay alguna.
  No se corrió en ningún entorno.

## Decisiones y ambigüedades
| Qué | Supuesto tomado | Quién confirma |
|---|---|---|
| Quién cierra una orden sin respuesta | Dos personas con `TESORERIA_OPERAR` (Tesorería o Finanzas) | El usuario, antes de reabrir |
| Desde cuándo se puede cerrar | 24 horas | El usuario |
| El aliado dice «en trámite» y Tesorería tiene constancia de que no se hizo | Se puede liberar; si después confirma, queda como diferencia | El usuario |
| El aliado confirma otro importe | No se libera; se cobra solo con los datos corregidos que coinciden con la orden | El usuario |
| Cómo se resuelve una confirmación tardía | Se ve en la lista; no tiene cierre propio todavía | El usuario y Contabilidad |
