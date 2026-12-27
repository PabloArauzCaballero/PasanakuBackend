> **AVANCE: 7 / 14 — 50,0 %.**

# Reporte — La persona se entera de lo que se resolvió sobre ella (condición 75)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h18`, encima de #1114 · Sin PR hasta después de TEST
- Peldaño de evidencia alcanzado: TESTED (H1 y H2); H3 sin empezar

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 | Los de la sanción a un organizador, de quién es | `:servicios:organizador:integrationTest` | PASS |
| H1.S1.M3 | La decisión sobre una cuenta dice si se confirmó o se desestimó | `CU134ApelacionTest` | PASS |
| H1.S2.M2 | Regresión de los cuatro servicios | ver Evidencia | PASS |
| H1.S2.M3 | A quien tiene la cuenta suspendida se le dice que se rechazó su apelación y que el plazo sigue detenido | `AvisosAlRecuperarElAccesoRepositorioTest` | PASS |
| H1.S2.M4 | Antes de sacar los del reclamo: con cinco servicios reales, Kafka y PostgreSQL: 12 hechos publicados con `notificaciones` apagado dan 12 avisos al encenderlo, también con los que publicaron ya apagados; publicados otra vez, siguen siendo 12 | [salida](./evidencia/recorrido-servicios-reales.txt) | PASS, 0 en la cola de fallos |
| H2.S1.M1 | Se le avisa que la restringieron por una deuda, que pagar sigue abierto y hasta cuándo; y cuando se la levantan (2026-12-27) | `AvisosDeRestriccionYRecargoRepositorioTest`, `CU27RechazosTest`, `CU25DarleLaRazonTest` | PASS |
| H2.S1.M2 | Se le avisa cada recargo una vez, con el importe en la app y el correo y no en el teléfono (2026-12-27) | la misma y `CU21Test` | PASS |

## A medias
### H1.S2.M1 — Avisos
- Qué anda: ocho avisos: documento faltante; sanción y su apelación; expediente de cuenta abierto, confirmado, sin efecto y firme; entrega liberada (`LecturaDeResolucionesTest`, PASS).
- Qué no anda: los tres del reclamo (respondido, prorrogado, resuelto en instancia superior), fuera desde el 2026-12-27.
- Qué falta exactamente: lo de H1.S1.M1.
- Dónde quedó: `…-h18` tiene los textos.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M1 | BLOQUEADO | `EventosReservadosContratoTest` solo admite cuatro eventos de `cumplimiento` con persona, y estos tres no están. Propuesta para avisar sin sumarla: el evento sigue llevando solo el identificador del reclamo, y `notificaciones` le pide a `cumplimiento` de quién es, su código y el resultado, por HTTP interno y con su credencial de servicio (el mismo camino que ya usa con `grupos` para los destinatarios de un aviso). Hacen falta: esa lectura en `cumplimiento`, solo para `SERVICIO_NOTIFICACIONES` y con rastro; su pacto; y que, si no responde, el evento se reintente en vez de perderse. Los textos ya escritos están en `…-h18` |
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
- En el recorrido los hechos se escribieron en el outbox de cada servicio con el ejemplo del pacto: no se respondió un reclamo ni se acreditó un
  turno por la API. Incluyó «te tocó la bolsa», que faltaba en el trabajo anterior.
- «Presentaste una apelación» no se avisa: lo hizo la propia persona.

## Desvíos del plan
- Los eventos del reclamo se arman en `HechosDelReclamo`: `CU52AtenderReclamo` estaba en el límite de 300 líneas.

- El barrido falló tres veces en `garantia`, que este trabajo no toca. La caché local de Gradle tenía una compilación a medias (14 clases de
  394), de cuando corrieron dos ejecuciones a la vez. Con la caché borrada da 0. La primera versión de este reporte lo dio por bueno antes de
  comprobarlo.

## Riesgos residuales
- Una restricción con fecha de fin que se cumple sola no manda otro aviso: la fecha ya iba en el primero.
- La app no tiene pantalla para una sanción ni para un expediente de cuenta: el aviso lleva a Ayuda y la persona tiene que escribir. Conviene hacerlas.
- «Mirá cuál en tu perfil», del documento faltante, no se comprobó en la app.

## Decisiones y ambigüedades
- El texto del reclamo respondido conserva la mención a la ASFI que ya tenía el catálogo. A confirmar con Cumplimiento.
