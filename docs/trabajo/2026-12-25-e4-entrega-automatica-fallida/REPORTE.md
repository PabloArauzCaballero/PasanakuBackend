> **AVANCE: 18 / 18 — 100,0 %.** H4 (condición 192) espera turno para producción.

# Reporte — Una entrega automática no se da por perdida ante un error pasajero (condición 181)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h11`, sobre `0c49d7c314`
- Peldaño de evidencia: **TESTED**. El servidor se probó con PostgreSQL y Kafka reales, y la pantalla en un navegador contra un doble
  del contrato. `aportes`, `grupos` e `identidad` son dobles: no hubo recorrido con todos los servicios levantados.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Solo una lista cerrada de rechazos definitivos cierra la entrega; un código desconocido se reintenta | `EntregaAutomaticaFallasTest` | PASS |
| H1.S1.M2 y M3 | Reintenta a los 5, 10, 20 y 40 minutos y después cada hora; al sexto intento queda en `periodos_atascados` y sigue probando | `CU133ReintentoDeLaEntregaTest` | PASS, [`reintento.txt`](./evidencia/reintento.txt) |
| H1.S1.M4 | Un error inesperado cuenta como intento y no tapa a las demás | ídem | PASS |
| H1.S1.M5 | «Identidad no contestó» no se confunde con «tiene una medida»; las dos retienen el pago | `MedidaDeCuentaPorHttpTest` | PASS |
| H1.S1.M6 | Con la orden emitida y el cierre perdido, el reintento deja una sola orden | ídem | PASS |
| H2.S1.M1 a M6 | Tesorería pide volver a intentar una fallida y otra persona, de Riesgos, lo confirma; no se paga dos veces y cada acto queda en la bitácora | suite de `entregas` | PASS, 550 pruebas, [`retoma.txt`](./evidencia/retoma.txt) |
| H3.S1.M1 y M2 | «Entregas detenidas» en el backoffice, con sus estados, su motivo y un botón solo para quien puede | `entregas-detenidas.spec.ts` | PASS, 14 |
| H3.S1.M3 | Mirada en tres anchos y dos temas, con teclado y foco; la etapa entera de frontend del CI en verde | `entregas-detenidas.e2e.ts` y etapa de frontend | PASS, 7 y [`pantalla.txt`](./evidencia/pantalla.txt) |
| H4.S1.M1 | Consulta de solo lectura que cuenta las entregas detenidas y dice cuáles | `psql -f despliegue/diagnosticos/entregas_automaticas_detenidas.sql` | PASS con 8 casos sintéticos; un rol sin permiso falla, no dice cero |
| H4.S1.M2 | Quien cobra ve «Tu turno está en proceso», cuándo volver a mirar y cómo escribir. `mi-cobro` suma `enProceso` (entregas 6.3.0), sin motivo | suite de `entregas`; pruebas de la app | PASS, 563 y 384, [`en-proceso.txt`](./evidencia/en-proceso.txt) |
| H4.S1.M3 | Corregidos los textos de «Entregas detenidas» que marcó R3 | `entregas-detenidas.spec.ts` | PASS, 14 |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna | | |

## Evidencia
- [`reintento.txt`](./evidencia/reintento.txt), [`retoma.txt`](./evidencia/retoma.txt) y [`pantalla.txt`](./evidencia/pantalla.txt).
- Capturas: no se versionan; van como artifact del CI (`entregas-detenidas.e2e.ts`).

### Dinero (regla 91.6)
- Asientos: este cambio no genera ninguno; el de la entrega sale al acreditarse, como antes (`CU133DesembolsoAutomaticoTest` lo comprueba).
- Idempotencia: la misma entrega retomada o reintentada deja 1 orden, la misma, y 1 evento `desembolso_ordenado`.
- Cuadre, reversa y redondeo: sin cambios; no se toca ningún importe.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Una sola persona reabre un pago | permisos distintos, «otra persona» en el servicio y en el `UPDATE` | `CU133RetomarEntregaFallidaTest`, `RetomaDeEntregaWebTest` |
| Se borra quién lo hizo | `comun.bitacora_evento`, solo altas, en la misma transacción | `dosPersonasYPagaUnaVez`, `elAvisoSiguienteConservaElHistorial` |
| Retomar paga dos veces | clave única por período y una orden viva por entrega | `conLaOrdenYaEmitida` |

## No cubierto
- El recorrido con todos los servicios reales, con cada uno apagado (lo ataca R2).
- TEST y producción.

## Desvíos del plan
- La pantalla (H3) no estaba en el pedido: sin ella Tesorería no tenía cómo retomar.
- Un método de pago mal configurado antes cerraba la entrega como `FALLIDA`; ahora se reintenta, porque se arregla con configuración.

## Riesgos residuales
- La lista de «Entregas detenidas» se ordena por identificador: tras una caída larga, una fallida puede quedar páginas atrás (R3, P3). No se corrigió: cambia la paginación del contrato.
- Una orden que el banco devolvió sigue mostrándose «en proceso» si pasó la fecha: es la misma decisión abierta sobre qué hacer con esas órdenes.
- Las entregas que ya quedaron `FALLIDA` por un error pasajero no se recuperan solas: hay que retomarlas entre dos personas.
- La alarma depende de las reglas de E6 sobre `periodos_atascados` y `periodos_fallidos`.
- Después de una caída larga, una entrega puede tardar hasta una hora más en salir.
- Si el banco devuelve un pago (`DEVUELTA_POR_BANCO`), esa orden sigue frenando otra y retomar la saga la cierra sin pagar (R4). Hoy ningún
  código escribe ese estado; qué hacer entonces es la decisión de negocio ya abierta sobre reemitir un pago.
- Un pedido de retoma no se puede retirar ni rechazar (R4, P3): si el motivo está mal, queda sin confirmar, y así no paga nada.

## Decisiones y ambigüedades
- «Tope» se tomó como tope de la espera (1 hora) y de los intentos en silencio (6). Confirmado por la orquestadora.
- Pedir y confirmar no piden segundo factor, aunque la semilla marca esos permisos con `requiere_mfa`: no eligen monto ni destino, y el
  sistema repite todas las barreras del pago. R1 y R4 están de acuerdo.
