> **AVANCE: 5 / 6 — 83,3 %.** Faltan las suites de los servicios que usan el cliente: están corriendo.

# Reporte — Lo que contesta otro servicio no le llega a la persona ni al log

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h26`, desde `0c49d7c31`
- Peldaño de evidencia alcanzado: `TESTED` en `plataforma/comun-web`; `RUNS` en el resto (compila)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un 5xx ajeno sale como 503 `AP-CU00-03`, texto fijo y `Retry-After: 30`; no como 422 | `./gradlew :plataforma:comun-web:check` | PASS |
| H1.S1.M2 | El log lleva destino, estado, código propio y traza; nunca el cuerpo, el mensaje ni la pila | la misma | PASS |
| H1.S1.M3 | Dato inventado, vacío, HTML, muy largo y código ajeno, en 4xx y 5xx, con los dos clientes | la misma | PASS |
| H1.S1.M5 | Un 200 ilegible (JSON roto, texto, HTML) sale como 503 con texto fijo; antes viajaba la excepción del lector, con un trozo de lo recibido | la misma | PASS |
| H1.S1.M6 | Con la mitad de las llamadas fallando el circuito corta también las rutas sanas del mismo servicio, y se cierra solo | la misma | PASS |

## A medias
### H1.S1.M4 — Lo que usa el cliente sigue verde
- Qué anda: `testClasses`, `testBarrido` y `contractTest` de todo el repositorio, en verde.
- Qué no anda: nada en rojo hasta ahora; sin resultado todavía.
- Qué falta exactamente: `test`, `webTest`, `sagaTest` e `integrationTest` de los 13 servicios que usan el cliente.
- Dónde quedó: en esta rama; compila.

## Pendiente
- Que «no contestó», circuito abierto y 4xx dejen de ser el mismo vacío: PRODUCCIÓN, con diseño previo a R1 y R4.

## Evidencia
`evidencia/pruebas.txt`. Con los clientes anteriores fallan 11 de las 12 pruebas nuevas.
- Artifact de capturas: ninguno: sin cambio visual

## Seguridad (90.6)
- Amenaza: un servicio falla y su cuerpo, que puede traer datos, llega a la persona o al log.
- Control: `plataforma/comun-web/.../clientes/RespuestaAjena.java`, usado por `ClienteDeServicio` y `ClienteConCircuito`.
- Prueba: `RespuestaAjenaTest`.
- Riesgo residual: abajo.

## Entre servicios (98.8)
Sin saltos ni contratos nuevos. La caída del dependido se ejercitó contra un servidor HTTP local, no apagando un contenedor real.

## No cubierto
- Los servicios reales, hasta que terminen las suites.
- Adaptadores con cliente propio (`ClienteDelDueno`, `LibroPorHttp`, `AliadoSimuladoHttp`).

## Desvíos del plan
La base cambió de `73ea576aa` a `0c49d7c31` a pedido de F1.

## Riesgos residuales
- Un 503 cuenta para el circuito de quien llama y el 422 no contaba. El circuito es por servicio, no por ruta: una sola ruta rota de B puede cortar un rato las demás. R2 y R4 lo dan por bueno como riesgo declarado; se recupera solo.
- `ejecutar` sigue propagando la excepción original a quien la llama. Hacia la persona sale el 500 de texto fijo de siempre.
- Una respuesta 301 con cuerpo se toma como buena (R2, ya estaba): va con el trabajo de PRODUCCIÓN.

## Decisiones y ambigüedades
`Retry-After` de 30 s, el valor más usado en los servicios. R2 y R4 de acuerdo.
