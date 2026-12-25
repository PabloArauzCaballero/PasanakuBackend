> **AVANCE: 10 / 10 — 100,0 %.** Queda apagado hasta que `grupos` tenga su ruta.

# Reporte — El pago automático de la cuota, de verdad

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h13`, sobre `…-h8`
- Peldaño de evidencia: `TESTED`, con el rol real de la base; `grupos` es un doble y `nucleo-financiero` se controla desde la prueba

## Completado
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H1.S1.M1 | Se le pregunta a `grupos` quién es hoy la persona. Correcto, límite e inválido; sin respuesta no se cobra | `TitularParaCobroPorHttpTest` | PASS |
| H1.S1.M2 | El débito se pide a nombre de la persona, y la cuota queda pagada recién con el débito | `CU21PagoAutomaticoTest` | PASS |
| H1.S1.M3 | Si no alcanza, no se cobra nada, sale el aviso y se intenta al día siguiente. Un intento por día, también con dos réplicas | `CU21PagoAutomaticoTest` | PASS |
| H1.S1.M4 | Interruptor apagado por omisión. Encendido sin la cuenta de servicio, el servicio no arranca | `ArranquePagoAutomaticoTest`, `TitularParaCobroPorHttpTest` | PASS |
| H1.S1.M5 | De cuatro intentos fallidos se avisan dos: el primero y el del último día de gracia. Después de la gracia no se intenta más; tampoco si la persona paga a mano o lo apaga | `CU21PagoAutomaticoTest` | PASS |
| H1.S1.M7 | Si la persona lo apaga con la tanda ya empezada, no se le cobra. La preferencia se vuelve a mirar, tomada, en la transacción del cobro | `CU21PagoAutomaticoTest` | PASS |
| H1.S1.M8 | Un débito sobre un pago que figura rechazado se cuenta en `aportes.debitos{resultado="CONTRADICCION"}` | `ConsumidorDeAportesAplicadosKafkaTest` | PASS |
| H1.S1.M9 | Tras recuperar la clave, lo encendido antes se sigue cobrando y encender otro grupo en la espera no vale | `CU21PagoAutomaticoRechazosTest` | PASS |
| H1.S1.M10 | Unida con dev y con la rama -h7 de acceso. El aviso de aporte devuelto suma `automatico` y `avisar`, también en el pacto | [union.txt](./evidencia/union.txt) | PASS |
| H1.S1.M6 | Regresión de `aportes`: 695 pruebas, 0 fallas | los cinco corredores | PASS |

## A medias
ninguna.

## Pendiente
ninguna microtarea de este plan. Para habilitarlo falta la ruta de `grupos` (pedida a E17).

## Dinero (regla 91.6)
| Punto | Dónde se ve |
|---|---|
| Asientos | No cambian: es el mismo débito de una cuota pagada a mano |
| Idempotencia | Clave por cuota y día. Dos corridas seguidas o a la vez: un pago y un pedido de débito |
| Cuadre | El importe es el pendiente leído; si cambió en el medio, se rechaza y se vuelve a mirar al día siguiente |
| Reversa | La de siempre |
| Redondeo | No hay divisiones |

## Seguridad (regla 90.6)
- **Amenaza:** cobrarle a quien no lo confirmó, porque la participación cambió de manos. **Control:** se guarda quién lo encendió con su segundo factor (`encendido_por`) y se compara con la persona de hoy. La persona nueva lo ve apagado. **Pruebas:** `cambioDeManos`, `noSeHereda`.
- **Amenaza:** ofrecer un pago automático que no cobra. **Control:** interruptor apagado por omisión, arranque negado sin credencial y métrica `aportes_pago_automatico_sin_datos`.

## Esquema (regla 97.7)
`aportes.preferencia_pago_automatico` suma `encendido_por`, opcional. Las filas anteriores quedan vacías y no se cobran. Aplicado dos veces sobre una base con el esquema anterior: rc=0.

## No cubierto
- La suite completa de integración de `identidad` y de `nucleo-financiero` sobre la unión: corrieron las de contrato, web y unidad, y CU-12 y CU-13.
- Contra `grupos` real: su ruta no existe todavía.
- Los tres servicios juntos.

## Desvíos del plan
- M7 y M8 salieron de la revisión de R6: la primera versión leía todas las cuotas al empezar y no volvía a mirar si seguía encendido.
- Se sumó `encendido_por`. No estaba previsto: apareció al pensar qué pasa si la participación cambia de manos.

## Riesgos residuales
- El débito contradictorio tiene métrica y log, pero no una regla en `despliegue/alertas/reglas.yml`: hace falta antes de encender el interruptor.
- Con gracia de cero días hay un solo intento antes de la mora, el día que vence.
- El evento dice si se avisa (`avisar`); respetarlo es de `notificaciones` (pedido a E12). Sin ese cambio saldría un aviso por día, así que va antes de encender el interruptor.

## Decisiones y ambigüedades
- Un intento por día hasta la mora, con aviso solo del primer fallo y del último intento: decisión provisional de la orquestadora, que la informa al usuario.
