> **AVANCE: 8 / 8 — 100,0 %.**

# Reporte — Los avisos de un mismo caso salen siempre en orden (166)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h20`, sobre #1130
- Peldaño de evidencia: `VERIFIED` en local. Falta el CI y la revisión de R1 y R4. Es de PRODUCCIÓN.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Si un aviso falla, los posteriores de su caso esperan sin gastar intentos; los otros casos salen | `:plataforma:comun-mensajeria:integrationTest` | PASS |
| H1.S1.M2 | Cuatro relevos a la vez, con un envío de cada cinco fallando: 240 avisos, 40 casos, ninguno desordenado ni repetido | ídem | PASS |
| H1.S1.M3 | Con Kafka lento la tanda se corta a los 15 s y lo que sobra vuelve a la espera | ídem | PASS |
| H1.S2.M1 | Estado `APARTADO`, índice y tabla `evento_apartado` por esquema; base existente = base nueva | `esquema_sobre_base_existente.sh` (el de #1142) desde `470f42a27` y desde dev `b5a47bbe8` | OK las dos |
| H1.S2.M2 | El índice se crea sin frenar escrituras; uno que quedó inválido se rehace | guion con un escritor continuo | 3,6 ms la escritura más lenta, contra 135 ms sin `CONCURRENTLY` |
| H1.S2.M3 | Consulta medida con 1 M de publicados y 1.000 casos retenidos | `evidencia/medicion.txt` | hoy ~3 ms · nueva ~4,6 ms |
| H1.S3.M1 | Apartar con motivo y dos personas, y deshacerlo; corrido también como proceso real contra `kyc` con su rol | `evidencia/apartado-real.txt` | salidas 0, 0, 3, 0, 0 |
| H1.S3.M2 | Alarma ALR-54 y su procedimiento | `ensayo_alarmas.sh` | PASS, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
comun-mensajeria: check verde (test, integrationTest, testBarrido y cobertura)
test, webTest y contractTest de TODO el repositorio: verde
servicios completos:  kyc 75/0 · grupos 434/0 · notificaciones 262/0 (pruebas/rojas); auditoria: check verde
sabotajes:            8 de 8 en rojo (evidencia/sabotajes.txt)
una base de 470f42a27 se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva.
una base de b5a47bbe8 se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva.
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Kafka real con dos réplicas del servicio: las réplicas se probaron con PostgreSQL real y Kafka simulado.
- El orden entre TIPOS de aviso distintos al recibirlos: cada tipo es un tópico, y un consumidor puede leer uno antes que otro aunque se hayan publicado en orden. Por eso las protecciones de los consumidores (164, 165) siguen haciendo falta.
- El despliegue mezclado: mientras convivan una réplica vieja y una nueva, la vieja todavía puede adelantar un aviso.
- El correo a sistemas: por eso la alarma es CRITICA (solo esas salen por correo). El envío lo trae #1141 y nace apagado hasta que se encienda `ALARMAS_CORREO_HABILITADO`. No se envió ninguno de verdad.

## Desvíos del plan
- `verificar_seguridad.py` marcaba dos consultas concatenadas en una prueba de #1130: se corrigió en esa rama (`05fae7686`).

## Riesgos residuales
- Con una cola de 200.000 pendientes (un corte largo de Kafka) cada tanda tarda ~0,36 s contra ~0,17 s de hoy: vaciarla lleva más.
- Las dos personas del apartado se declaran al correr el proceso; no inician sesión. El procedimiento lo dice.
- Lo apartado no vuelve solo y no dispara alarma: el procedimiento trae la consulta para revisarlo en cada guardia.

## Decisiones y ambigüedades
- El número ALR-54 lo asignó F1.
- El umbral es `cola_minutos` (15), sintético como los demás: lo fija operaciones.
- Deshacer pide motivo y una sola persona: devuelve las cosas a como estaban. Si se quieren dos, lo dice la orquestadora.
- La siguiente fase posible es una pantalla de backoffice, donde cada persona entra con su sesión.
