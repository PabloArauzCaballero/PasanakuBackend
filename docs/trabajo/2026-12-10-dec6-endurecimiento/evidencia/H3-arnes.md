# H3.S1.M1 — Veredicto sobre las filas que exigen el stack completo

Fecha: 2026-12-10 · Contenedor: 4 vCPU, 15 GB RAM, Docker 29.9.3 (dockerd propio), Gradle y Postgres 16 operativos.

## Hechos (con ruta)
- `despliegue/ensayos/integracion/*.py` (1790 líneas) describe el escenario del **respaldo empresarial**: `mundo.py:165-171` (`garantia.capacidad_respaldo`), `acciones.py:55,64` (`POST /garantia/respaldo/reservas`), `h14.py:94,302-342,382-422` (`reserva_respaldo`, `cobertura_respaldo`, evento `garantia.cobertura_empresarial_aplicada`), `recorridos.py:69-87`.
- Ese modelo se retiró del producto: `servicios/garantia/src/main/resources/openapi/garantia.yaml` 3.0.0 (2026-12-09, ADR-055 E7) quita las seis operaciones `/garantia/respaldo/*`; en la base aplicada hoy el esquema `garantia` no tiene ninguna tabla `*respaldo*` (consulta a `information_schema.tables`: 34 tablas, entre ellas `fondo_garantia`, `movimiento_fondo`, `cobertura_incumplimiento`, `devolucion_fondo`).
- Consecuencia: el criterio de H14.S1.M2 («la empresa cubre») ya no describe un comportamiento posible. No es un arreglo del arnés: es un escenario que hay que **re-especificar** (quién cubre el faltante ahora: fondo de garantía, D23/D24).

## Veredicto por fila (ninguna se cierra en esta sesión)
| Fila | Veredicto | Por qué | Qué la destraba |
|---|---|---|---|
| H14.S1.M1 ciclo feliz F01–F21 | A MEDIAS | el arnés usa el modelo retirado; además exige 15 servicios + Kafka + Kong (≈ 15 JVM en 15 GB) | reescribir `mundo/acciones/h14/recorridos` al modelo vigente + stack levantado |
| H14.S1.M4 regresión contractual y visual | A MEDIAS | los gates sueltos corren (557/557 simulado), la parte visual exige stack + Flutter 3.44.8 + navegador | stack + Flutter |
| H14.S1.M5 paquete de entrega simulada | A MEDIAS | depende de que el ciclo de M1 corra | M1 |
| H3.S1.M4 / H12.S1.M2 / H12.S1.M4 | A MEDIAS | clientes contra red real + capturas en 3 viewports × 2 temas + lector de pantalla | stack + navegador + lector |
| H16.S1.M2 simulacro integrado | A MEDIAS (avanzó) | ver `H4.S1.M1-pausa-activacion.txt`: la pausa ahora frena también la activación (CU-69); falta el simulacro con pagos y cuotas en marcha | stack |
| H17.S7.M3 redespliegue a TEST | BLOQUEADO | acción sobre TEST con clave SSH del dueño (regla de la sesión: prohibido) | el dueño |

## Regla 65
No se construyó un doble: el obstáculo no es un contrato ajeno ausente sino un arnés propio que describe un escenario retirado. Un doble acá pintaría un verde sobre un escenario que ya no existe (regla 65.4.1).

## No cubierto
Ningún recorrido de cliente (móvil, web, backoffice) contra red real; ningún ciclo F01–F21.
