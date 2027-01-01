# Reporte — aviso del resultado de la admisión

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-aviso-admision-20270101`
- Peldaño: `VERIFIED` contra la pila temporal de Actions (por API; sin mirar la app); nada en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El evento lleva `usuarioId` y `grupoNombre` | `CU68EventoDeResultadoTest` | pasa; falla sin el cambio |
| H1.S1.M2 | Aviso en la campana, una sola vez | `CU68AvisoDeAdmisionTest` | pasa; falla sin las plantillas |
| H1.S1.M3 | Solo motivos de lo medido | `CU68MotivosSinMedirTest`, `MapeoDePostulacionTest` | pasan; fallan sin el cambio |
| H1.S1.M4 | Resolución real → dos avisos | corrida 53209891792 | `aceptada=1 rechazada=1`, `MAL: 0` |
| H1.S1.M5 | A quien postula no se le muestran códigos internos | `pedido_enviado_motivos_test.dart` | 3 pasan; las 3 fallan sin el cambio |
| H1.S1.M6 | Los dos avisos se leen y al tocarlos abren los grupos | `aviso_de_admision_test.dart`, `CU68AvisoDeAdmisionTest` | pasan; el destino lo comprueba la CI |
| H1.S1.M7 | Siembra y temas, documentados | «Al desplegar» | — |

## Al desplegar
| Qué | Quién lo hace |
|---|---|
| Eventos `ADMISION_ACEPTADA` y `ADMISION_NO_ACEPTADA`, sus plantillas `*_IN_APP` y sus versiones | **Solo.** El servicio `esquema` corre `despliegue/aplicar-esquema.sh`, que aplica `sql/60_semillas/sembrar.sql` en cada despliegue. Solo inserta lo que falta. |
| Temas `aportaya.grupos.admision_resuelta.DLT`, `aportaya.grupos.ingreso_aceptado.DLT` y `aportaya.grupos.ingreso_rechazado.DLT` (los tres sin `.DLT` ya se publicaban y salen de la misma lista) | **A mano.** El broker no crea temas solo y ningún servicio del despliegue lo hace. |

Paso exacto, en el servidor, desde una copia del commit que se va a desplegar, con Kafka levantado y antes de desplegar:

```text
bash despliegue/host/crear-topicos.sh
docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list | grep -E "admision_resuelta|ingreso_(aceptado|rechazado)"
```

La segunda orden debe listar los seis. El guion es repetible y toma la lista del código.

## A medias
ninguna

## Pendiente
ninguna de este trabajo. Las filas H14.S1.M9 y H14.S1.M10 se crean en el PR #1298: marcarlas HECHO cuando ese PR esté en `dev`.

## Evidencia
```text
evidencia/mutaciones.txt
evidencia/recorrido.txt
evidencia/app.txt
```

## No cubierto
- La campana y la pantalla del pedido se probaron como widgets; no se miraron en un teléfono ni hay capturas nuevas.
- El camino directo (admisión humana apagada) se probó con pruebas, no en el recorrido.
- La prueba de duplicado entrega el mismo evento dos veces al consumidor, no al broker.

## Desvíos del plan
El consumidor no le pregunta el nombre del grupo a `grupos`: viene en el evento, como en `grupos.votacion_frenada`. La consulta necesita la cuenta de servicio de notificaciones (`NOTIFICACIONES_CONSULTAS_HABILITADO`, apagado por omisión) y sin ella el aviso terminaba en la cola muerta.

## Riesgos residuales
- Sin los tres temas `.DLT`, un mensaje que agote sus reintentos detiene la partición de ese consumidor. El repo no tiene ACL de Kafka.
- Los eventos publicados antes de este cambio no avisan a nadie.
- Con `NOTIFICACIONES_CONSULTAS_HABILITADO=false`, los avisos que sí preguntan a otro servicio siguen yendo a la cola muerta.
- La tarjeta del pedido sigue diciendo que decide el organizador y que ve «tu puntaje y los motivos generales»; hoy no se muestra ningún motivo. No se tocó.
- Hoy ninguna ruta mide afinidades, así que `MotivoDelPuntaje` solo se usa en pruebas.

## Decisiones y ambigüedades
- El puntaje y el orden no cambian: solo cambia qué motivos se anotan.
- Se avisa también por el camino directo del organizador, que publica otros dos eventos y hoy está cerrado en producción.
