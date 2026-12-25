> **AVANCE: 6 / 13 — 46,2 %.**

# Reporte — La persona se entera de lo que se resolvió sobre ella (condición 75)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h18`, encima de #1114 · Sin PR hasta después de TEST
- Peldaño de evidencia alcanzado: TESTED (H1); H2 y H3 sin empezar

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los eventos de un reclamo dicen de quién es y su código | `:servicios:cumplimiento:integrationTest` | PASS |
| H1.S1.M2 | Los de la sanción a un organizador, de quién es | `:servicios:organizador:integrationTest` | PASS |
| H1.S1.M3 | La decisión sobre una cuenta dice si se confirmó o se desestimó | `CU134ApelacionTest` | PASS |
| H1.S2.M1 | Once avisos: reclamo respondido, prorrogado y resuelto en instancia superior; documento faltante; sanción y su apelación; expediente de cuenta abierto, confirmado, sin efecto y firme; entrega liberada | `LecturaDeResolucionesTest` | PASS |
| H1.S2.M2 | Regresión de los cuatro servicios | ver Evidencia | PASS |
| H1.S2.M3 | A quien tiene la cuenta suspendida se le dice que se rechazó su apelación y que el plazo sigue detenido | `AvisosAlRecuperarElAccesoRepositorioTest` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 | TODO | Que entre #1065: E4 está cambiando la restricción por deuda |
| H2.S1.M2 | TODO | Coordinar con E1 los campos de `aportes.recargo_generado` |
| H3 (5 microtareas) | TODO | Va para PRODUCCIÓN, condición 137 |

## Evidencia
```text
notificaciones 561 · cumplimiento 610 · organizador 149 · identidad 1040 — 0 fallos
testBarrido de todos los módulos: 0 fallos · siete controles de la bóveda: 0
esquema dos veces desde dev y desde test: diferencia 0 (solo cambian semillas)
```
- **Seguridad (regla 90).** El motivo que escribe un analista nunca va en el aviso ni sale de su servicio hacia la persona por acá. Los hechos de la UIF,
  los casos y las alertas de cumplimiento no se escuchan. Las causales de una medida de cuenta excluyen lavado.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Un recorrido con los servicios reales y Kafka.
- «Presentaste una apelación» no se avisa: lo hizo la propia persona.

## Desvíos del plan
- Los eventos del reclamo se arman en `HechosDelReclamo`: `CU52AtenderReclamo` estaba en el límite de 300 líneas.

- El barrido falló tres veces en `garantia`, que este trabajo no toca. La caché local de Gradle tenía una compilación a medias (14 clases de
  394), de cuando corrieron dos ejecuciones a la vez. Con la caché borrada da 0. La primera versión de este reporte lo dio por bueno antes de
  comprobarlo.

## Riesgos residuales
- La app no tiene pantalla para una sanción ni para un expediente de cuenta: el aviso lleva a Ayuda y la persona tiene que escribir. Conviene hacerlas.
- «Mirá cuál en tu perfil», del documento faltante, no se comprobó en la app.

## Decisiones y ambigüedades
- El texto del reclamo respondido conserva la mención a la ASFI que ya tenía el catálogo. A confirmar con Cumplimiento.
