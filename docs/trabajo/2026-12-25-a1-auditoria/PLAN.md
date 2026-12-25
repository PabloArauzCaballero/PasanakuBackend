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
| H3.S1.M1 | Servicios de `dev` levantados con rol real | salud 200 | `curl /actuator/health` → UP | HECHO |
| H3.S1.M2 | Celdas de mayor daño ejecutadas | cada una con veredicto | `evidencia/celdas-dev.txt` | HECHO |

## H4 — Pruebas P1 dinero (vuelta adelantada)
**CA:** Dada cada operación de dinero sobre `dev 6bbe43ddd` + pila aprobada (#993 95a4a1553, #1053 386df0122, #1007 2bbc3f7f8), cuando se ejerce en los tres escenarios, entonces el saldo iguala al libro, nada se cobra dos veces y queda escrito qué ve la persona.
**DoD:** cada celda del lote de A1 con salida literal en `evidencia/p1-dinero/`; fallos a su dueña y a la orquestadora; conteo final.
**Estado:** EN CURSO
- Nota: NO es la pasada final (así lo dijo la orquestadora). Reparto con T2 — A1 toma retirar, pagar a negocio, pagar cuota (propuesto, a confirmar por T2).

### H4.S1 — Banco de pruebas
**CA:** stack local = `dev 6bbe43ddd` + los 3 commits de la pila, 17 servicios UP.
**DoD:** `curl /actuator/health` → UP en los servicios tocados; `git log` del árbol de prueba muestra los 3 commits.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Armar árbol de prueba (dev + pila) en rama descartable local | los 3 SHAs presentes | `git log --oneline` del árbol → 3 commits | HECHO (worktree `wip/a1-banco-p1-20261225` HEAD 530069f8f; merge de 2bbc3f7f8 limpio; los 3 SHAs ancestros) |
| H4.S1.M2 | Levantar stack real sobre ese árbol | salud UP | `curl /actuator/health` → UP | HECHO (22/23 healthy; el 23º es el doble S3 sin healthcheck; entrada pública NGINX→Kong responde 401 sin token) |

### H4.S3 — Umbral acumulado (prioridad de la orquestadora; E18)
**CA:** Confirmado por HTTP real si la operación que cruza el tope por ventana se rechaza, qué ve la persona y si queda plata a medias, en carga/transferencia/cuota/compra/retiro.
**DoD:** salida literal por operación; resultado SOLO a la orquestadora y a E18 (no al repo).
**Estado:** EN CURSO
- Hallazgo del mecanismo: el rechazo es el **tope duro de núcleo** (`catalogo.limite_operativo_billetera` + `EvaluacionDeTope` + `consumo_limite` con `FOR UPDATE`), no el umbral de cumplimiento (UMBRAL_ACUMULADO_10D = 10000 USD, acción ALERTAR, «no la frena»). Topes en BOB por concepto y nivel KYC.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S3.M1 | Recarga y transferencia acumuladas cruzan el tope | rechazo observado + sin plata a medias | guion `pruebas_umbral.py` | HECHO (recarga OPERACION y acumulado por ventana: rechazo limpio al crear la orden, antes de cobrar, sin plata a medias, mensaje claro; transferencia: pide step-up, saldo intacto; cuadre 0. Detalle fuera del repo → orquestadora + E18) |
| H4.S3.M1b | Revisar tope de saldo por nivel de diligencia | observado si se respeta | lectura + ejecución | A MEDIAS (observé que un control de cumplimiento por nivel no se aplica en la recarga; reportado a la orquestadora y al dueño, sin método en el repo) |
| H4.S3.M2 | Cuota, compra y retiro cruzan el tope | rechazo observado + sin plata a medias | mismo guion | TODO (se cubre al ejecutar las celdas de compra y retiro; la cuota real no cruza el tope APORTE) |

### H4.S2 — Ejecución del lote de A1
**CA:** retirar, pagar a negocio, pagar cuota, cada uno feliz/peor/límite, con saldo=libro, sin doble cobro y qué ve la persona.
**DoD:** salida literal por celda en `evidencia/p1-dinero/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Retirar — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/retiro.log` | A MEDIAS (cotización + controles negativos ejecutados: comisión sale 0,00 —hallazgo, dueño tarifas/E1—; sin cuenta de cobro → 422 AP-CU11-04, saldo intacto. Feliz e idempotencia en vuelo dependen del step-up/JWT de identidad → los cubre T2/CU11. Cuenta sin verificar/ajena sin ejecutar) |
| H4.S2.M2 | Pagar a negocio — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/resumen.md` | A MEDIAS (no ejecutado: 0 publicaciones de tienda sembradas; requiere armar el aliado. Contrato nombrado; coordinado con T2/CU139. Pendiente por presupuesto de la vuelta adelantada) |
| H4.S2.M3 | Pagar cuota — feliz / peor / límite | 3 celdas con veredicto | `evidencia/p1-dinero/cuota.log` | HECHO (comportamiento correcto: idempotencia 1 cobro, centavo→422 AP-CU21-03, inválidos 400/410/422, cuadre 0; confirmado por SQL. Hallazgo previo del centavo RETRACTADO) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las ramas cambian mientras se audita | veredictos vencidos | cada fila cita el commit mirado |
| Repetir lo de T2 | trabajo doble | leer su evidencia y avisarle las celdas elegidas |
| La pila no aplica limpia sobre 6bbe43ddd | banco inválido | armar en rama descartable; si hay conflicto, avisar a la orquestadora, no forzar |
| Cobrar dos veces en una prueba real | plata sintética duplicada | toda operación con clave de idempotencia; cuadre del mayor tras cada celda |
