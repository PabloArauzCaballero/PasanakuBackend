> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El Kafka de las pruebas sale con código 126 (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225`
- Peldaño de evidencia alcanzado: `VERIFIED` en local.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El 126 reproducido con la biblioteca real: el contenedor ejecuta el guion mientras se está escribiendo | arranques repetidos | [arranques](evidencia/arranques.txt) |
| H1.S1.M2 | `KafkaDePrueba` espera una marca que se copia con el guion ya cerrado | el mismo ensayo | 25 de 25 arranques, 15 de ellos sin pausa |
| H1.S1.M3 | Un broker que no arrancó no queda guardado, no deja contenedor suelto y otro arranca después | `ArranqueDelBrokerTest` y suites con broker | 2 y 44 pruebas, 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
KafkaContainer sin pausa   0 bien · 3 con 126  «sh: /tmp/testcontainers_start.sh: Text file busy»
KafkaDePrueba sin pausa   15 bien · 0
```
- Los cinco rojos de #1007 salen de **un** arranque fallido: el broker se guardaba antes de arrancar y las demás clases de
  la misma JVM lo heredaban roto («Mapped port can only be obtained after the container is started»).
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Con la orden tal cual no se logró el 126 en 550 intentos: la ventana es muy corta. Se reprodujo quitando la pausa, que
  solo cambia cada cuánto mira. El registro de #1007 trae el código 126, no el mensaje del contenedor: esta es la causa
  más probable de ese rojo, no comprobada con su registro.

- Que `BaseDePrueba.kafka()` no guarde el fallido se revisó en el código: la prueba fuerza el fallo en un broker propio.

## Desvíos del plan
ninguno

## Riesgos residuales
- `ArranqueDelBrokerTest` corre en CI y mira el guion sin pausa: si la carrera vuelve, sale rojo.
- La biblioteca no trae la corrección en la última versión publicada (2.0.5): actualizar no lo resuelve. Está reportado
  como testcontainers-java #11682. Cuando salga corregido, `KafkaDePrueba` se puede retirar.

## Decisiones y ambigüedades
- Se corrigió de nuestro lado, sin cambiar versiones, tiempos ni reintentos.
