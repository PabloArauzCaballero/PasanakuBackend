> **AVANCE: 21 / 24 — 87,5 %.**

# Reporte — Lote `avisos`

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-avisos-20261230` · Sin PR
- Peldaño: `TESTED` en general; `VERIFIED` para el cambio de proveedor, el correo de alarma y la ficha (pila local completa). El trabajo queda en `TESTED`.
- En las filas de los 13 planes: 222 HECHO, 5 DESCARTADO, 2 A MEDIAS y 1 BLOQUEADO (230).

## Completado
| Qué se logró | Cómo se comprobó |
|---|---|
| Aviso de precio nuevo: llega a quien tiene la billetera activa o limitada, por tandas de 200, se retoma tras un corte y no repite a nadie | Kafka real con un corte entre la primera y la segunda página |
| Avisos del reclamo (respondido, prorrogado, instancia superior) sin meter a la persona en el evento | Kafka real; matriz negativa; rastro de cada lectura |
| Un negocio se entera de un cobro con QR en su local (no lo publicaba nadie) | base real y pacto |
| Titularidad sin comprobar: 503 sin tocar la cuenta, métrica sin datos y texto propio en la app (ya estaba en `dev`) | suites de `entregas`, alarma ALR-29 y `flutter test` |
| Cambio de proveedor con dos personas y correo de alarma, sin dobles de servicios | pila local de 17 servicios; el correo sale por el proveedor simulado |
| Ficha de servicio contra `auditoria` real | Playwright |
| Filas que solo pedían correr pruebas o los casos con Kafka | suites completas |

El detalle y las salidas están en el `REPORTE.md` y en `evidencia/` de cada plan.

## A medias
### e10 H4.S1.M1 y cierre-links H2.S2.M1 — Envíos fallidos del outbox
- Qué anda: la cola muerta se lista con su motivo y se reprocesa; los fallidos del outbox se cuentan por servicio.
- Qué no anda: los fallidos del outbox no se listan uno por uno.
- Qué falta exactamente: cada servicio es dueño de su outbox, así que hace falta una lectura interna en los 17 (en `plataforma`,
  solo para `auditoria`, sin cuerpo del mensaje), su cuenta de servicio, la unión en `auditoria` y la tabla en el backoffice.
- Dónde quedó: sin código en esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| avisos-erp H3.S1.M2 | BLOQUEADO | Que el dueño diga si en una pila desechable se declara el dictamen que exige el arranque |

## Evidencia
En `evidencia/` de cada plan. Regresión final de esta rama: ver [`evidencia/regresion-final.txt`](./evidencia/regresion-final.txt).

## Lo que hay que prender para que llegue en un ambiente (no se prendió nada)
| Aviso | Variables |
|---|---|
| Reclamos | `NOTIFICACIONES_CONSULTAS_HABILITADO=true` y la cuenta `SERVICIO_NOTIFICACIONES` |
| Precio nuevo | lo anterior, `NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO=true` y después `TARIFAS_PREAVISO_DESDE_CONSTANCIA=true` |
| Alarmas críticas por correo | `ALARMAS_CORREO_HABILITADO=true`, despacho de envíos y correo real |

## No cubierto
- Aviso de tarifa y de reclamo con los tres procesos levantados juntos: cada lado se probó contra el pacto.
- El productor de `venta_en_local` no se probó contra Kafka.
- Ningún correo llegó a un buzón real ni ningún aviso a un teléfono.
- El recorrido del aviso masivo con miles de personas: no se midió el tiempo. Si una vuelta pasara de 5 minutos, Kafka la reentrega;
  nadie recibe dos, pero conviene medirlo antes de producción.

## Desvíos del plan
- Se sumaron dos lecturas solo de servicio (`nucleo-financiero`, `cumplimiento`) y un consumidor en `publicidad`.
- El apoyo de los E2E reales del backoffice buscaba una etiqueta vieja del ingreso; se actualizó.

## Riesgos residuales
- Al cerrar, `dev` llevaba 50 commits más y esta rama choca en 4 archivos: `nucleo-financiero.yaml` (versión y notas) y tres generados
  (dos de Postman y `catalogo-servicios.json`). Al unir: resolver el contrato y correr `scripts/regenerar.sh`. No se unió `dev` acá.
- Corregido al unir: acá decía que `mi_cuenta_de_cobro_test.dart` fallaba en 4 casos en `dev`. Fallan solo si se corre sin
  `--dart-define=PAGOS_DE_PRUEBA=true`, que es como lo corren `test_front.sh` y la CI; con el define, los 9 pasan.

## Decisiones y ambigüedades
1. ¿Se declara el dictamen en una pila desechable para recorrer la salida de plata? Recomendación: sí, con un texto marcado como
   sintético y solo en esa pila. (Dueño)
2. ¿Se construye la lista de envíos fallidos uno por uno? Recomendación: dejarla para después del piloto; el conteo y la cola muerta
   ya permiten actuar. (Dueño)
3. El aviso de precio nuevo va también a quien está en un grupo que conserva el precio anterior, porque lo paga fuera de ese grupo.
   Recomendación: dejarlo así. (Dueño)
4. «Billetera activa» incluye las limitadas. Recomendación: dejarlo así. (Dueño)
5. El cobro en el local se avisa a quien ve las ventas de todas las sucursales. Recomendación: que el pago por QR lleve la sucursal
   más adelante. (Producto)
