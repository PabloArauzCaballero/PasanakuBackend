# Reporte — aviso del resultado de la admisión

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-aviso-admision-20270101`
- Peldaño: `VERIFIED` contra la pila temporal de Actions (por API; sin mirar la app); nada en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El evento lleva `usuarioId` y `grupoNombre` | `CU68EventoDeResultadoTest` | pasa; falla sin el cambio |
| H1.S1.M2 | Aviso en la campana, una sola vez | `CU68AvisoDeAdmisionTest` | pasa; falla sin las plantillas |
| H1.S1.M3 | Solo motivos de lo medido | `CU68MotivosSinMedirTest`, `MapeoDePostulacionTest` | pasan; fallan sin el cambio |
| H1.S1.M4 | Resolución real → dos avisos | corrida 53209891792 | `aceptada=1 rechazada=1`, `MAL: 0` |

## A medias
ninguna

## Pendiente
ninguna de este trabajo. Las filas H14.S1.M9 y H14.S1.M10 se crean en el PR #1298: marcarlas HECHO cuando ese PR esté en `dev`.

## Evidencia
```text
evidencia/mutaciones.txt
evidencia/recorrido.txt
```

## No cubierto
- No se miró la campana ni la pantalla del pedido en la app.
- El camino directo (admisión humana apagada) se probó con pruebas, no en el recorrido.
- La prueba de duplicado entrega el mismo evento dos veces al consumidor, no al broker.

## Desvíos del plan
El consumidor no le pregunta el nombre del grupo a `grupos`: viene en el evento, como en `grupos.votacion_frenada`. La consulta necesita la cuenta de servicio de notificaciones (`NOTIFICACIONES_CONSULTAS_HABILITADO`, apagado por omisión) y sin ella el aviso terminaba en la cola muerta.

## Riesgos residuales
- Al desplegar: sembrar los dos avisos nuevos y correr `despliegue/host/crear-topicos.sh` (tres temas `.DLT` nuevos). El repo no tiene ACL de Kafka.
- Los eventos publicados antes de este cambio no avisan a nadie.
- Con `NOTIFICACIONES_CONSULTAS_HABILITADO=false`, los avisos que sí preguntan a otro servicio siguen yendo a la cola muerta.
- La app muestra a quien postula los textos `SIN_DATOS_…`, que hablan del backoffice; y no muestra motivos a quien no tiene alertas.
- Hoy ninguna ruta mide afinidades, así que `MotivoDelPuntaje` solo se usa en pruebas.

## Decisiones y ambigüedades
- El puntaje y el orden no cambian: solo cambia qué motivos se anotan.
- Se avisa también por el camino directo del organizador, que publica otros dos eventos y hoy está cerrado en producción.
