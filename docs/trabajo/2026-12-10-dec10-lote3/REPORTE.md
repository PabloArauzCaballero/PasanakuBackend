# Reporte — dec10 lote3 (tercera vuelta): registro central de parámetros financieros

> **AVANCE: 6 / 6 — 100,0 %.**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, sin filas propias) · Rama: `claude/dec10-lote3-20261210`
- Peldaño de evidencia alcanzado: backend `VERIFIED` contra PostgreSQL 16 real y servidores HTTP locales (consumidores contra dobles declarados); frontend `VERIFIED` con prueba visual inspeccionada, red simulada declarada. Los gates globales figuran abajo con su salida.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H3.S8.M2 (plan-correcciones) | `garantia` y `entregas` leen los parámetros del registro central de `tarifas` (`GET /tarifas/parametros/{codigo}/vigente`, solo identidad de servicio); sin cargar, la operación falla nombrando el código; ya no hay `.yml` con valores | ver Evidencia §1–§5 | PASS |
| H3.S8.M5 (plan-correcciones) | Pantalla de parámetros con la vista «qué grupos afecta», sus cuatro estados más «sin permiso» y capturas en 3 viewports × 2 temas | ver Evidencia §6–§7 | PASS (red simulada declarada) |
| H1.S1.M33 (dec5) | Espejo de H3.S8.M2 | fila de origen | PASS |
| H1.S1.M36 (dec5) | Espejo de H3.S8.M5 | fila de origen | PASS |
| H3.S1.M2 (dec6) | Espejo de H3.S8.M2 | fila de origen | PASS |
| H3.S1.M5 (dec6) | Espejo de H3.S8.M5 | fila de origen | PASS |

## A medias

ninguna

## Pendiente

ninguna fila de este lote. Quedan fuera de las filas, anotadas en «Riesgos y deuda»: leer lo congelado por grupo (H3.S8.M4) y los valores de los parámetros.

## Evidencia

Salidas literales en [`evidencia/`](./evidencia/) (XML de JUnit y la salida de Playwright; sin datos de personas: grupos, códigos y operadores sintéticos).

1. **Productor (tarifas)** — `./gradlew :servicios:tarifas:webTest --tests '*ParametrosWebTest'` → `tests="19" failures="0"`: correcto (garantía y entregas leen, valor como cadena decimal), inválido (422 sin cargar; 401 sin token), límite/negativos (403 para `BILLETERA_VER`, `TARIFARIO_ADMINISTRAR`, `ENTREGA_EJECUTAR`, `SERVICIO_GRUPOS`: la ruta es solo de servicios) y prueba de contrato del productor contra los campos de los dos pactos.
2. **Base real (tarifas)** — `./gradlew :servicios:tarifas:integrationTest --tests '*CU132*'` → `CU132VigenteTest 4/4`, `CU132Test 10/10`, `CU132CongelamientoTest 5/5`, 0 fallos: aprobada y vigente se lee exacta; propuesta sin aprobar y aprobada con vigencia futura no cuentan; con dos aprobadas rige la más reciente; sin versión, error con el código; código fuera del catálogo, rechazo.
3. **Consumidor garantía** — `./gradlew :servicios:garantia:test` (`RegistroDeParametrosPorHttpTest 3/3`, `ParametrosDelModeloATest 4/4`, `EvaluarSolvenciaDelFondoTest 5/5`, `AporteAlFondoDelModeloATest 3/3`) y `:servicios:garantia:integrationTest --tests '*CURecargoPorMoraTest' --tests '*CUSolvenciaPeriodicaTest'` 6/6 contra PostgreSQL real. Servidor HTTP local real como doble de tarifas: correcto (dos niveles, identidad de servicio en la cabecera), límite (valor cero es un valor; lista vacía no), inválido (422, 500, cuerpo ilegible, valor no decimal, lentitud, sin credencial: no sale la petición). Todos fallan cerrado con `ParametroSinCargar`.
4. **Consumidor entregas** — `:servicios:entregas:test --tests '*EnfriamientoDeCuentasPorRegistroTest'` 4/4 (1 día = 24 h, 0,5 días = 12 h, cero y negativo rechazados) y regresión `:servicios:entregas:integrationTest --tests '*CU18*' --tests '*CU28RechazosTest' --tests '*CU28TitularDelDestinoTest'` → 62 pruebas, 0 fallos, contra PostgreSQL 16 real (`CU18*` 48, `CU28RechazosTest` 9 y `CU28TitularDelDestinoTest` 5; ver XML).
5. **Catálogo, contrato y pactos** — `infra/seeders/minimos/25-parametros-financieros.json` + `sql/60_semillas/25-parametros-financieros.sql` (generado con `scripts/generar_semillas.py`): código nuevo `ENFRIAMIENTO_DE_CUENTA_DESTINO`, unidad DIAS, sin valor. `tarifas.yaml` 3.2.0 (aditivo). `contratos/pactos/garantia-tarifas-parametro-vigente.json` y `entregas-tarifas-parametro-vigente.json`.
6. **Frontend unitario** — `ng test` sobre `configuracion` y `grupos`: 14 archivos, 78 pruebas, 0 fallos (`grupos-que-afecta.spec.ts`: reparto, cargando, datos, ninguno por iniciar, vacío, 403, 503).
7. **Prueba visual** — `playwright test e2e/visual-parametros-financieros.e2e.ts --trace off --retries=0` → `28 passed` (`evidencia/playwright-visual-parametros.txt`). 11 capturas en `evidencia/capturas/`: datos móvil/tablet/escritorio × claro/oscuro, vacío (móvil claro), ninguno por iniciar (tablet oscuro), cargando (escritorio claro), error (escritorio oscuro), sin permiso (tablet claro). Las miré: sin desborde horizontal, texto legible en ambos temas, el error no muestra el detalle del backend, el 403 nombra el permiso. Consola sin errores (la aserción está en el test).
8. **Gates** — `verificar_criterios.py` (127 CU verificados; los 4 casos nuevos de CU-132 son escenarios de la bóveda con su prueba), `verificar_matriz_negativa.py` (`TOTAL con=311 huecos=0`, sin tocar `EXCEPCIONES`), `verificar_boveda.py` (`TODO OK`), `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` (exit 0, misma salida que la base), `tsc` app y spec, `ng lint`, `verificar_frontend.py` (`TODO OK`). `spotlessApply` sin diff. `./gradlew testBarrido --continue`: todos los módulos pasan (garantía, tarifas, entregas, etc.; la primera corrida falló en `entregas` por `86_400` en `EnfriamientoDeCuentasPorRegistro` —«sin-umbral-literal»— y se corrigió derivándolo de `Duration.ofDays(1)`), salvo `:servicios:organizador:compileJava`, que **no compila en la base** `origin/pablo/tren5-20261210` (`CU96EjecutarTarea.java:231`: `AdministradoresDeGrupo.consultar(UUID,UUID)` no existe; viene de la fusión de lote1/lote4/lote5 en tren5, ajeno a este lote, no se tocó: clasificación `PRODUCT_BUG` fuera de alcance, anotado). El barrido de `organizador` queda sin ejecutar por eso.

## No cubierto

- Los consumidores se cerraron contra dobles declarados (regla 65): no se levantaron `tarifas` y `garantia`/`entregas` juntos. Pendiente de verificar contra el servicio real cuando se despliegue la pareja.
- Prueba de caída de `tarifas` con el contenedor apagado (regla 98.8.4): se ejercitó con un servidor local que responde 500/lento/inexistente, no apagando el servicio real.
- E2E con la red simulada: la lista de grupos viene de un doble Playwright, no de `grupos` real.
- El circuito abierto tras N fallos seguidos del cliente nuevo no tiene prueba propia (la tiene el `ClienteConCircuito` compartido de cada servicio).
- Deriva de esquema (97.2): el único cambio de datos es una fila de catálogo (sin tabla ni columna nuevas); no hay verificación de deriva de estructura que aplicar. Segunda corrida de semillas: `sql/60_semillas/25-parametros-financieros.sql` usa `ON CONFLICT (codigo) DO NOTHING` (no se ejecutó una segunda pasada aparte).
- Cuatro ojos y auditoría del cambio: se reutilizan las pruebas existentes de `CU132Test`; esta sesión no cambió ese camino.

## Desvíos del plan

- Una fila de «lote» sin microtareas propias, por la regla de la tanda; el único archivo de plan creado es una línea que apunta a este reporte.
- Se agregaron 4 escenarios a la bóveda (`CU-132 …parámetros financieros.md`) porque `verificar_criterios.py` exige que toda prueba de un CU tenga su criterio: es especificación de la lectura nueva, no un cambio de semántica.
- Se eliminó `servicios/garantia/src/test/resources/application-modelo-a-sintetico.yml`: su único consumidor era la lectura por configuración que se retiró; los valores sintéticos pasaron al doble `ParametrosSinteticos`. Se reescribió `ParametrosDelModeloATest` (ya no hay entorno que validar) y se adaptaron `EvaluarSolvenciaDelFondoTest` y los dos specs de la pantalla de parámetros (el componente nuevo pide `/grupos/backoffice`); ninguna aserción se debilitó ni se saltó.

## Riesgos residuales y deuda

- **Base rota fuera de alcance**: `servicios/organizador` no compila en `origin/pablo/tren5-20261210` (ver Evidencia §8). Quien integró lote1/lote4/lote5 debe reconciliar `AdministradoresDeGrupo` (¿`consultar` o el método nuevo?) y `CU96EjecutarTarea`.
- **Lo congelado por grupo** (H3.S8.M4, ya cerrada en su parte de registro): `garantia` y `entregas` leen la versión vigente global, no `parametro_congelado_grupo`. Un cambio aprobado a mitad de un grupo en curso sería visto por esos consumidores. Requiere decidir con Pablo si el consumo es por grupo; no es parte de las filas de esta tanda.
- `UMBRAL_DE_SOLVENCIA_DEL_FONDO` está en PORCENTAJE (base: pozo comprometido) en el catálogo; `EvaluarSolvenciaDelFondo` solo sabe evaluar MONTO y con PORCENTAJE sigue fallando con `DECISION_REQUIRED`. Sin valor cargado en MONTO la solvencia no se evalúa: es la misma decisión de negocio abierta de antes, sin cambio.
- `REDUCCION_APORTE_GRUPO_PERFECTO` está en el catálogo pero ningún servicio lo consume todavía.
- El enfriamiento de retiros de socios de `nucleo-financiero` (`SOCIOS_RETIROS_ENFRIAMIENTO`) es otro concepto, sigue en su `application.yml` y no está en el catálogo.
- Sin valores cargados en ningún entorno, el modelo A (apagado por omisión) y el desembolso a cuenta verificada fallan hasta que Pablo y Cumplimiento carguen y aprueben los valores (97.5.4): es el comportamiento pedido. **En TEST/producción hay que cargar `ENFRIAMIENTO_DE_CUENTA_DESTINO` antes de desplegar**, o verificar cuentas y desembolsar fallará con el nombre del parámetro.

## Decisiones y ambigüedades

| Decisión (supuesto a confirmar con Pablo) | Confirmar con |
|---|---|
| Lectura por `GET /tarifas/parametros/{codigo}/vigente` con credencial de servicio y cliente con circuito (la de la fila) | Pablo |
| Enfriamiento como parámetro `ENFRIAMIENTO_DE_CUENTA_DESTINO` con unidad DIAS fraccionaria (la tabla no admite HORAS sin cambiar el modelo) | Pablo |
| «Grupos que reciben el cambio» = BORRADOR y ABIERTO_A_INSCRIPCION (el congelamiento ocurre en `ABIERTO_A_INSCRIPCION → CONFORMADO`, `CU69IniciarGrupo`); CONFORMADO, ACTIVO, EN_CURSO y SUSPENDIDO conservan lo congelado | Pablo |
| Quien administra parámetros pero no puede leer grupos ve «sin permiso» en esa vista y nada más (la pantalla sigue funcionando) | Pablo |
