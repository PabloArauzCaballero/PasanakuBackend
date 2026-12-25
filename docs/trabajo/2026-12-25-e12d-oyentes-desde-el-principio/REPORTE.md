> **AVANCE: 7 / 9 — 77,8 %.**

# Reporte — Un servicio nuevo no pierde los eventos publicados mientras estaba apagado (E12 · 4)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h3` · Peldaño: `REGRESSION_VERIFIED` en `auditoria`, `entregas`, `publicidad` y `transparencia`; `garantia`, sin cambios
- **El control de CI queda en rojo por `garantia` a propósito**: esta rama no se integra hasta que esté el arreglo de E6.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Demostrado que el reverso leído antes que su recargo deja plata de más en el fondo de garantía | `integrationTest --tests *CUIngresoAlFondoTest` | Rojo: Bs 825 donde debía haber 200 ([evidencia](evidencia/garantia-reverso-antes-que-el-recargo.txt)) |
| H1.S2.M1 | Una prueba por servicio: proceso, broker, base y rol `svc_*` reales; el evento se publica antes de que exista el servicio | `integrationTest --tests *ArranqueConEventosPreviosTest` | Rojo sin el valor, las cinco ([evidencia](evidencia/encendido-antes.txt)) |
| H1.S2.M2 | `auditoria`, `entregas`, `publicidad` y `transparencia` leen desde el principio | el mismo | PASS, las cuatro |
| H1.S2.M3 | El CI rechaza un oyente que no declare desde dónde lee | `test_listar_topicos.py` | PASS: detecta `publicidad` sin el valor y `conversaciones` sin su `latest` explícito |
| H1.S2.M4 | Escrito qué pasa en TEST y en producción | `docs/operacion/kafka-down.md` | PASS |
| H1.S2.M5 | Regresión de los servicios de la rama | ver Evidencia | PASS |
| H1.S2.M7 | Un aviso viejo de un período ya entregado a mano no paga otra vez, tampoco con la orden en camino | `integrationTest --tests *AvisoViejoTest` | PASS, 2 pruebas |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | DESCARTADO: lo hace E6 | — |
| H1.S2.M6 | BLOQUEADO | Que #1002 (E6) entre en `dev`. El cambio y su prueba ya están escritos: sobre la punta f195e4bfe de E6, con Kafka y base reales, pasaron 3 de 3 |

## Evidencia
```text
servicio         pruebas fallos errores salteadas   (unidad, web, contrato, barrido e integracion)
entregas         475 0 0 0
transparencia    348 0 0 0
publicidad       514 0 0 0
auditoria        309 0 0 0
notificaciones   396 0 0 0
identidad        1018 0 0 0
comun-pruebas    check → BUILD SUCCESSFUL (con los dos barridos corregidos)
```
- Artifact de capturas: ninguno: sin cambio visual.

## TEST y producción
- **Grupos con posición guardada: no cambia nada.** El valor solo cuenta para un grupo sin posición. Lo que se perdió antes no
  vuelve solo.
- **Grupos sin posición** (nunca consumieron nada, o estuvieron apagados más de 7 días): al desplegar leen lo que el broker
  conserva, 7 días. Conviene mirar la cola de fallos de cada tópico después del primer despliegue.
- No se tocó ni se miró el servidor de TEST. Qué grupos están en cada caso se ve con el comando de solo lectura de la guía.

## No cubierto
- La marca `evento_consumido` se probó con el evento repetido en cada servicio, no con una semana real de historial.
- `transparencia` se enciende con un período ya cubierto por un bloque. El sello nuevo tras un arranque depende de otros
  servicios y se prueba en `SelloAlRecaudarseElPeriodoResilienciaTest`.

## Desvíos del plan
- Se agregó la prueba del aviso viejo, a pedido de R3, y se retiró el arreglo de `garantia`, asignado a E6.
- La integración de `dev` destapó dos cosas de esta rama: la siembra de operadores usaba un hilo virtual, que #990 prohíbe
  (pasó a hilo de plataforma; **#993 necesita el mismo cambio al integrar `dev`**), y el evento con el correo cifrado no
  estaba declarado en `salidas-sensibles-conocidas.txt`.
- Las cuatro pruebas nuevas necesitan `commons-codec` en ejecución de pruebas, igual que ya hacía `notificaciones`.

## Riesgos residuales
- **El expediente automático por mora usa lo que dice el evento y no vuelve a preguntar si la cuota ya se pagó.** Con hasta 7
  días de historial, puede abrir un expediente por una cuota ya pagada. Ya leía desde el principio antes de este cambio. No
  sanciona solo: hay plazo de descargo.
- Un turno liquidado por el camino anterior (retirado) deja su aviso esperando y se reintenta en cada barrido. No paga; ensucia
  la bitácora. Ya era así.

## Decisiones y ambigüedades
- `conversaciones` sigue en `latest`: reenvía en vivo, con un grupo por réplica. Confirmado por E5.
- A confirmar con la persona responsable de cobranza: si el expediente por mora debe volver a preguntar antes de abrirse.
