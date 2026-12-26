> **AVANCE: 17 / 17 — 100 %.**

# Reporte — Los grupos nuevos vuelven a sellar su historia (E10)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Peldaño: `VERIFIED` con los procesos reales del núcleo y de aportes, en contenedores. Nada probado en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El defecto se reproduce con el núcleo real | `integrationTest` | Rojo antes · [salida](./evidencia/sello.txt) |
| H1.S1.M2 | El núcleo dice cuándo ocurrió el primer hecho del grupo | pacto, web y repositorio con `svc_*` | PASS |
| H1.S1.M3 | Una ventana de más de 366 días se lee en tramos y da un solo bloque, sin huecos ni repetidos | núcleo real | PASS |
| H1.S1.M4 | Un aviso repetido no abre otro bloque; dos a la vez no sellan un asiento dos veces | núcleo real | PASS |
| H1.S1.M5 | Un bloque con asientos del mismo instante se verifica | núcleo real | PASS |
| H1.S2.M1 | Un pedido rechazado sale como 422 `AP-CU72-04`, con el código del dueño, y no se reintenta | Kafka real | PASS |
| H1.S2.M2 | Los avisos que cayeron se recuperan, con [procedimiento](../../operacion/reproceso-cola-muerta.md) | Kafka real | PASS |
| H1.S2.M3 | Lo que llega tarde entra en el bloque siguiente; un aviso del futuro no tapa lo que venga; un sello a mano no hace repetir ni saltear | `SelloTardioResilienciaTest`, 6/0 con el núcleo real | PASS |
| H1.S2.M4 | Un control diario encuentra asientos sin sellar en cualquier grupo y los publica en una métrica y un WARN | núcleo y aportes reales, `ControlDeAsientosSinSellarResilienciaTest` 6/0 | PASS |
| H1.S2.M5 | Dos avisos a la vez terminan bien los dos; ninguno va a la cola muerta | Kafka real | PASS |
| H1.S2.M6 | A mano se exige `asientoId`; un bloque sellado con el orden anterior verifica | web y PostgreSQL | PASS |
| H2.S1.M1 | Los avisos que R2 vio caer en la cadena de #1048 son de este defecto: `AP-CU72-08`, 5 avisos × 7 intentos | 17 servicios y Kafka reales | [salida](./evidencia/cadena-1048.txt) |
| H2.S1.M2 | Reprocesados: 3 sellos, 7 asientos una vez cada uno. Otra vez: 5 `DUPLICADO` y base idéntica | runbook | PASS |
| H2.S1.M3 | Dos recorridos completos con este cambio: 11 de 11 avisos sellados, ninguno en la cola. En otra corrida cayó uno: ver H2.S1.M5 | `ciclo_central_recorrido.py` | PASS |
| H2.S1.M4 | El comando del procedimiento no arrancaba para ningún servicio; corregido | `docker compose run` | PASS |
| H2.S1.M5 | Corregido un defecto de este mismo cambio: si el primer aviso de un grupo salía antes que su primer asiento (86 ms en la cadena real), terminaba en la cola. No se perdía nada: lo recogía el aviso siguiente | rojo y verde con el núcleo real, `SelloTardioResilienciaTest` | PASS |
| H2.S1.M6 | El procedimiento corre en los doce servicios que consumen avisos. Con el comando anterior, aun corregido, `garantia`, `publicidad` y `transparencia` no arrancaban: sus claves no están en el compose. Ahora es un guion que toma imagen y configuración del contenedor que está corriendo | `despliegue/host/reprocesar-cola-muerta.sh` | PASS · [salida](./evidencia/reproceso-doce-servicios.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [sello.txt](./evidencia/sello.txt). Artifact de capturas: ninguno, sin cambio visual.

## Datos y dinero (reglas 91.6 y 98.8)
- No se escribe ningún asiento: el mayor solo se lee. Sin cambio de esquema.
- Saltos: transparencia → núcleo (primer hecho y hechos) y transparencia → aportes (excepciones). Ninguno encadenado.
  El control diario pregunta a los dos: conteo al núcleo y cuotas por cobrar a aportes. Si uno no contesta, no publica nada.
- Si algo falla en el medio no queda bloque ni marca, y el aviso se reintenta o va a la cola muerta.
- Dueño apagado: 503, sin bloque; al volver, el mismo aviso sella (`SelloAlRecaudarseElPeriodoResilienciaTest`).

## No cubierto
- El guion de reproceso en el host de TEST, con los contenedores de Coolify. En local se probó con el contenedor renombrado.
- **Un bloque sellado antes de este cambio con asientos del mismo instante sigue figurando roto.** Ya pasaba y no se
  puede corregir sin reescribir la cadena. No se buscó si hay alguno en TEST.
- TEST: no se tocó. El reproceso se probó con avisos de la cadena real en local, no con los siete que encontró T2.
- `garantia` como proceso real: su aviso de disolución usa el mismo camino, con el mayor doblado. El de `entregas` ya se
  probó en la cadena real.
- Los 5.000 hechos que declara el contrato como máximo por respuesta: no se midió un grupo tan grande.

## Desvíos del plan
- Dos defectos no previstos, corregidos porque dejaban mal el bloque: el asiento sellado dos veces y la cadena «rota» por
  asientos del mismo instante.
- Los dobles HTTP de las pruebas viejas ahora también rechazan más de 366 días. Una prueba esperaba «no contestó» ante un
  403; ahora es un rechazo.

## Riesgos residuales
- **Orden de despliegue:** primero el núcleo. Al revés, el 404 se toma como «no contestó» y los avisos esperan en la cola muerta.
- Un aviso sin asientos nuevos en su ventana (`AP-CU72-06`) sigue yendo a la cola muerta, como antes.
- **Un asiento posterior al último aviso de un grupo cerrado se detecta, pero no se sella solo**: lo sella una persona.
  **No es un caso raro: pasó en los tres grupos que terminaron en la cadena real**, porque el asiento del último
  hecho entra alrededor de un segundo después de su aviso. Hacerlo automático queda para otro PR; el aviso natural es
  `grupos.ciclo_cerrado`, que trae #1048. Se detecta a los 7 días si al grupo no le quedan cuotas por cobrar, y a los
  75 si le quedan (los dos plazos son supuestos). Un grupo disuelto con cuotas impagas que nadie anuló espera los 75.
- La métrica necesita una alarma; es de E6.
- Si el asiento de un aviso tarda más de 45 s en llegar al mayor, el aviso termina bien sin él. Lo recoge el sello siguiente
  o el control diario.
- El control cuenta asientos distintos: uno sellado dos veces no tapa a otro que falta. Uno inventado en un sello a mano sí
  podría. Un sello viejo sin número de asiento cuenta como faltante: avisa de más, no de menos.
- Cada sello relee la historia del grupo. Son cientos de asientos; no se midió con miles.
- Los bloques viejos no se tocan y la verificación no cambió: el que verificaba, verifica. Uno con asientos del mismo
  instante ya figuraba roto y sigue así.
- El sello con los hechos en el cuerpo admite ventanas superpuestas, como hasta ahora.
- `integrationTest` de transparencia ahora arma los jar del núcleo y de aportes: tarda más.

## Decisiones y ambigüedades
- El inicio sale del mayor y no de la creación del grupo. A confirmar por E1, dueña del núcleo: se agregan dos lecturas (contrato 3.1.0).
