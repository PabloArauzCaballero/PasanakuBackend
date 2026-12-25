# Plan — A1: auditoría del pedido original y matriz de tres escenarios

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (solo documentos) · Predecesor: `docs/trabajo/2026-12-25-brechas-experiencia/` (rama `claude/happy-hopper-tvzma3`)
- Resultado observable: quien orquesta sabe, frase por frase, qué parte del pedido está en `dev`, qué está en una rama, qué falta y quién lo tiene; y tres sesiones pueden ejecutar una matriz de casos sin pisarse.
- Kill-test: buscar en `AUDITORIA.md` una frase del pedido o un ID del inventario que no tenga fila.

## Alcance
- IN: auditar, diseñar la matriz, repartirla, ejecutar contra `dev` las celdas de mayor daño sin prueba.
- OUT: corregir producto, fusionar, abrir PR, tocar TEST o servidores.
- Ambigüedades registradas: «Necesito un grafana y» quedó cortado en el pedido; se audita lo escrito y se pregunta el resto al usuario.

## H1 — Saber qué falta
**CA:** Dado el pedido original, cuando se lee la auditoría, entonces cada frase y cada brecha tiene veredicto, evidencia y camino en pantalla.
**DoD:** todas las filas en HECHO.
**Estado:** EN CURSO

### H1.S1 — Auditoría
**CA:** ninguna frase ni ID sin fila.
**DoD:** el conteo de IDs del inventario coincide con el de la auditoría.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Mandar los huecos sin dueño a la orquestadora | mensaje entregado | respuesta de `send_message` | HECHO (entregado 05:12 UTC) |
| H1.S1.M2 | `AUDITORIA.md` completa | todos los ID presentes | `evidencia/ids-inventario.txt` → 0 faltantes | HECHO (70 IDs, 0 faltantes) |

## H2 — Saber qué probar
**CA:** Dado un flujo, cuando una probadora abre la matriz, entonces tiene datos, pasos y resultado esperado en tres escenarios.
**DoD:** todas las filas en HECHO.
**Estado:** TODO

### H2.S1 — Matriz y reparto
**CA:** cada flujo con sus tres escenarios y su prueba existente, o «sin prueba».
**DoD:** ninguna celda vacía.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `MATRIZ.md` | ninguna celda vacía | `evidencia/matriz-completa.txt` → 0 vacías | HECHO (117 celdas, 0 vacías) |
| H2.S1.M2 | Reparto en tres sesiones | cada flujo en una sola sesión | mismo archivo → 0 repetidos | HECHO (39 flujos, 0 repetidos) |

## H3 — Probar lo más dañino en `dev`
**CA:** Dada una celda de alto daño sin prueba, cuando se ejecuta contra servicios y base reales, entonces queda PASS, FAIL o BLOCKED con salida.
**DoD:** todas las filas en HECHO.
**Estado:** TODO

### H3.S1 — Ejecución
**CA:** cada celda elegida tiene salida literal.
**DoD:** archivos en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Servicios de `dev` levantados con rol real | salud 200 | `curl /actuator/health` → UP | EN CURSO |
| H3.S1.M2 | Celdas de mayor daño ejecutadas | cada una con veredicto | `evidencia/celdas-dev.txt` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las ramas cambian mientras se audita | veredictos vencidos | cada fila cita el commit mirado |
| Repetir lo de T2 | trabajo doble | leer su evidencia y avisarle las celdas elegidas |
