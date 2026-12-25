# Los 16 oyentes de estos seis servicios

Qué pasa si uno relee historia. Kafka guarda 7 días, así que eso es lo máximo que puede releer.

| Servicio | Escucha | Repetido | Historia vieja |
|---|---|---|---|
| `auditoria` | cambios de acceso de `identidad` | Una vez por evento | Inocua: completa la bitácora con su fecha |
| `auditoria` | indicadores calculados | Una vez por evento | Inocua: es el valor de ese período |
| `conversaciones` | mensajes publicados (chat en vivo) | No guarda nada | **Molesta:** mandaría mensajes viejos a quien está conectado. Sigue leyendo desde ahora, a propósito y anotado en el control |
| `entregas` | turnos asignados | Una vez por evento | Inocua: cada turno lleva versión y una vieja no pisa a la nueva |
| `entregas` | período recaudado | Una vez por evento; una entrega por turno | Inocua: si ya se entregó a mano no nace otra, y antes de pagar vuelve a preguntar el recaudo. Apagado por omisión |
| `garantia` | cuota en mora | Una vez por evento y por cuota | **Podía dañar:** abría un expediente a quien ya había pagado. Corregido: pregunta la deuda de hoy |
| `garantia` | acuerdo resuelto (disolución) | Una disolución por grupo | Inocua: responde «ya iniciada» |
| `garantia` | aporte aplicado al fondo | Una vez por transacción | Inocua: es plata que entró y faltaba anotar |
| `garantia` | transacción reversada | Una vez por reverso | Inocua: igual que la anterior, en cualquier orden |
| `garantia` | grupo perfecto (devuelve el fondo) | Una vez por evento y una devolución por fondo | Inocua: con deudas vivas no devuelve, y hoy un grupo tiene un solo ciclo. **Si algún día un grupo repite ciclo, hay que comparar el ciclo** |
| `publicidad` | retención liberada | Una vez por evento | Inocua: solo cierra una compra que sigue apartada |
| `publicidad` | cribado resuelto | Una vez por evento | Inocua: no toca un expediente ya resuelto |
| `transparencia` | ciclo cerrado (logro) | Una vez por evento; un logro por ciclo | Inocua: evalúa con los datos de hoy |
| `transparencia` | período recaudado (sello) | Una vez por hecho | Inocua: si un bloque posterior ya lo cubre, no sella |
| `transparencia` | entrega acreditada (sello) | Una vez por entrega | Inocua: igual |
| `transparencia` | disolución cerrada (sello) | Una vez por disolución | Inocua: igual |

## Para quien suma un oyente nuevo

1. No hace falta tocar el `application.yml`: el servicio ya lee desde el principio. Si es un servicio que no tenía oyentes, el control de CI te lo pide.
2. Preguntate qué pasa si llega un aviso de hace una semana. Si le avisa a una persona, la sanciona, mueve plata o arranca un plazo, **confirmá el estado de hoy con el dueño del dato** antes de actuar.
3. Copiá `CU29AntesDeArrancarKafkaTest`: publica antes de arrancar y mira que se procese una sola vez.
4. `latest` solo para lo que pierde sentido con el tiempo, anotado en `OyentesDesdeElPrincipioContratoTest`.
