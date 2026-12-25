# Reporte — N1 · hilos de Kafka y arranque sin Kafka

> **AVANCE: 12 / 12 — 100 %.**

- Fecha: 2026-12-24 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/n1-hilos-kafka-20261224`
- Peldaño: `TESTED` (regresión de `test`, `webTest`, `integrationTest`). Nada desplegado ni verificado en TEST.
- Sobre el árbol fusionado con `dev` (e225f924): **8329 pruebas, 0 fallos**. Antes de fusionar hubo 1 intermitente (`CU17ListadoTest`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Prueba del cuelgue, roja sin arreglo | `comun-mensajeria:integrationTest --tests '*hilos*'` | `evidencia/antes-final.txt` |
| H1.S1.M2 | Oyentes y tareas en hilos de plataforma, desde `comun-mensajeria` | ídem | `evidencia/verde.txt` |
| H1.S1.M3 | HTTP también sin hilos virtuales: 17 `application.yml` y el generador | `evidencia/Portador.java.txt` | `evidencia/http-virtual-vs-plataforma.txt` |
| H1.S1.M4 | Control que cae al revertir un `yml` | `./gradlew testBarrido` | `evidencia/control-revertido.txt` |
| H2.S1.M1 | Prueba sin broker, roja con el error de TEST | `ArranqueSinKafkaTest` | `evidencia/antes-final.txt` |
| H2.S1.M2 | Arranca sin `kafka` y conecta al volver | ídem | 30 publicados, 30 recibidos, 0 repetidos |
| H2.S2.M1 | Sin broker no toma filas ni gasta intentos | ídem y `RelevoSinBrokerRepositorioTest` | PASS |
| H2.S3.M1 | Readiness UP sin broker; métrica `aportaya.kafka.broker.disponible` | ídem | PASS |
| H3.S1.M1 | Memoria de `notificaciones` antes y después | `docker stats` | `evidencia/memoria.txt` |
| H3.S1.M2 | ADR-076, enmienda ADR-015 | `python3 scripts/verificar_boveda.py` | TODO OK |
| H3.S1.M3 | Barrido, formato, verificadores, pruebas, cobertura (ramas 0,77; piso 0,64) | ver Evidencia | verde |
| H3.S1.M4 | Reporte y PR contra `dev` | `gh api .../pulls` | PR abierto desde la rama |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
árbol fusionado con dev: testBarrido spotlessCheck test webTest integrationTest -> BUILD SUCCESSFUL, 8329 pruebas, 0 fallos
  (una corrida previa se cortó a los 590 s por mi propio timeout; en ella TokenDeAltaFirmadoTest de kyc excedió 5 s)
pruebas (antes de fusionar dev): 8300 ejecutadas, 1 fallo (CU17ListadoTest, nucleo-financiero)
  repetición aislada: pasa en la rama y en dev · módulo completo --rerun: 2 de 2 en verde
sin broker 20 s: pendientes=30, avisos propios=1, lineas de log=56 (954 antes de cambiar el sondeo)
corte de 25 s: sin publicar=10, FALLIDO=0 · vuelta: publicados=40, repetidos=1
memoria tras la carga, MiB de 512: antes 387, 342, 346 · después 366, 362, 370, 334 (media 358 en ambos)
hilos del proceso: antes 57-58 · después 104
```
Además: `memoria.txt`, `verificadores.txt`, `corrida-larga-sin-arreglo.txt`.

## No cubierto
- **El cuelgue natural no se reprodujo.** La prueba fija `maxPoolSize=1`; con 256 el código anterior también pasa.
  Con la imagen de producción, unos 20 minutos sin arreglo no colgaron (esa corrida iba sin relevo).
- **Memoria de `nucleo-financiero`** (ya al 96 % en TEST) no medida: solo `notificaciones`, y con carga de salud,
  no con tráfico de negocio.
- Despliegue, TEST, `e2eTest` de los servicios. El healthcheck y los límites de `despliegue/` no se tocaron.
- El corte en caliente se simuló pausando el broker, no quitando su nombre de la red.
- `yarn lint`: no aplica, no hay cambios de JavaScript.

## Desvíos del plan
- ADR numerado 076 (051 ya existía; 075, 088 y 092 los usan otros PR).
- Se tocó `docs/planes/00 Plan maestro.md` (cifra de ADR), `_Arquitectura.md` y `LectorDeRevocaciones` (log).
- Se añadieron pruebas en proceso porque la cobertura de ramas cayó a 0,51.

## Riesgos residuales
- Tomcat queda en 50 hilos por réplica; no se probó con carga real si alcanza.
- En `nucleo-financiero`, unos hilos más pueden empujarlo al límite: **mirar `docker stats` al desplegar**.
- Sin Kafka, los servicios que validan revocaciones rechazan los tokens con sesión (ADR-030 §3), y
  `/actuator/health` (no la readiness) los marca caídos.
- `SaludDeRevocaciones` dice en su javadoc que afecta a la readiness y hoy no hay grupo que la incluya.
- `LlamadaAlProveedor` (notificaciones) conserva un ejecutor virtual, declarado en el control.
- `VigiaDeRevocaciones` (identidad) puede avisar cada intervalo mientras no haya broker.
- La imagen dice en un comentario del Dockerfile que la readiness mira base y Kafka; no es así.
- PR abiertos que tocan líneas de los mismos archivos: #976, #978, #983, #985, #986, #988, #979.

## Decisiones y ambigüedades
- Readiness no depende de Kafka: decidido aquí (lo delegaba el encargo), a confirmar por el dueño del repo.
- HTTP fuera de los hilos virtuales: decidido con la evidencia de arriba; enmienda ADR-015.
- ADR-076 queda `propuesta` hasta que el dueño lo acepte.
