# Reporte — el relleno de indicadores ya no retiene el arranque

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-arranque-nucleo-20261230`
- Peldaño: `TESTED`. No se midió en TEST: el tiempo real hasta «listo» se ve en el próximo despliegue.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa reproducida: el relleno corría en un oyente de `ApplicationReadyEvent`, en el hilo principal | `comun-mensajeria:integrationTest` | rojo antes: `evidencia/rojo-arranque.txt` |
| H1.S1.M2 | Corre en un hilo propio, con el candado del disparo diario; al apagar no empieza otro periodo | `comun-mensajeria:test` e `integrationTest` | 45/45 y 71/71 |
| H1.S1.M3 | Otras tareas de arranque revisadas | búsqueda en el código | abajo |
| H1.S1.M4 | Sobrante y CU-29 a mano marcados «leído en el código, sin prueba» | `grep "sin prueba"` | en la guía y el reporte del modelo A |

El cambio es de plataforma: vale para los catorce servicios que declaran un calculador. No se tocó el límite del healthcheck.

Tareas de arranque que todavía corren antes de «listo» (se anotan, no se cambiaron; no se midió cuánto tardan):
- `nucleo-financiero` · `PuestaAlDiaDelCupoDeRetiros`: recorre todas las billeteras por tramos. Es la que más puede crecer, y está en el
  mismo servicio.
- `cumplimiento` · `PuestaAlDiaDeDiligencias`: vuelve a publicar las diligencias completas.
- `aportes` · `PagoAutomaticoDiario`: corre el pago automático si no hay dependencias conectadas.
- Cortas (una consulta): `DespachoDeRetiros`, `GuardiaDeUmbralesUif`, `ControlDeAccesosAlArrancar`.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/rojo-arranque.txt`.

## No cubierto
- Tiempo de arranque real en TEST.
- Kafka: el relleno solo escribe en el outbox.

## Desvíos del plan
ninguno

## Riesgos residuales
- Si el proceso muere a la fuerza a mitad del relleno, el candado queda tomado hasta 30 minutos: el arranque siguiente no rellena, y
  un disparo diario que cayera en esa ventana se salta.
- El relleno sigue tardando lo mismo; ahora usa una conexión mientras el servicio ya atiende.

## Decisiones y ambigüedades
Hilo propio y no el planificador: sus cuatro hilos los usa también el relevo del outbox.
