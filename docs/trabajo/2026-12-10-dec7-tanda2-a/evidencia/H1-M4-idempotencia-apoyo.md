# H1.S1.M4 — Idempotency-Key en servicios de apoyo (auditoría 2026-12-10)

Método: se leyó cada `openapi/*.yaml` resolviendo `$ref` de parámetros y se listaron las mutaciones (POST/PUT/PATCH/DELETE) sin `Idempotency-Key`.
Servicios de L5.M09: transparencia, notificaciones, auditoria, tarifas, erp, publicidad.

| Servicio | Mutaciones sin cabecera | Estado |
|---|---|---|
| erp | 0 | contrato completo |
| publicidad | 2 (`marcarSugerenciasLeidas`, `marcarSugerenciaLeida`) | marcar leído: idempotente por naturaleza (misma marca) |
| auditoria | 3 (`actualizarEstadoElementoCatalogo` PATCH, `guardarFichaDeGobierno` PUT, `revisarColumna` PUT) | PUT/PATCH sobre un recurso con clave natural; `CU130Test` y `CU131Test` repiten la llamada |
| notificaciones | 7 | ver abajo |
| tarifas | 8 | ver abajo |
| transparencia | 6 | clave natural por operación; `CU70`–`CU97` tienen test de reintento |

## Operaciones con prueba de repetición contra la base real (misma llamada dos veces → un efecto)
- tarifas: `aceptarCotizacion` (CU30Test:183-184), `anotarCobroDeComision` (CU31Test:238-241), `emitirFactura` (CU32Test.reintento: «ya tiene factura», 1 fila), `ponerTarifarioVigente` (CU34Test.reintento), `cerrarLiquidacion` (CU35MonedaBordesTest.reintentoDevuelveLaMoneda: `yaExistia`), `crearSegmento` (CU36Test.reintento, código único).
- notificaciones: `marcarAvisoLeido`, `marcarTodosAvisosLeidos`, `registrarCanalPush`, `darDeBajaCanalPush` (nuevas: `AvisoInternoRepositorioTest.marcarTodosDosVeces`, `CU80CanalPushTest.bajaDosVeces`), `procesarRespuestaEntrante` (CU82Test.reintento).
- transparencia: `compensarEventoReputacion` (CU70Test), `tomarSnapshotReputacion` (CU71Test), `revocarInsignia` (CU74Test), `revocarCertificado` (CU75RechazosTest), `moderarResena` (CU76Test), `cerrarAlertaRiesgo` (CU97Test) — criterio del detector: el método se llama ≥ 2 veces en un mismo test. No se verificó una por una que el segundo intento afirme «un efecto» (queda en No cubierto).

## Consultas por POST (no mutan; no llevan cabecera)
`verificarSupresion`, `resolverPrecio`.

## Defectos reales encontrados y corregidos (dec7, supuesto a confirmar con Pablo: cabecera OPCIONAL, cambio aditivo)
1. `emitirAvisoInterno` (notificaciones 1.1.0): columna `aviso_interno.clave_idempotencia` + índice único parcial `uq_aviso_interno_clave` (R-NOT-04); `INSERT … ON CONFLICT … DO NOTHING` y, si no insertó, devuelve el aviso original.
2. `publicarTarifario` (tarifas 2.1.0): columna `tarifario.clave_idempotencia` + índice único parcial `uq_tarifario_clave` (R-TAR-21); candado de asesoría por clave, replay de la versión ya publicada, sin otro evento.

Pruebas (Postgres real, `integrationTest`; web con mocks, `webTest`):
```
CU34Test            tests=10 failures=0 errors=0  (reintento: misma clave -> mismo tarifarioNuevoId/cambioId; 1 fila con la clave; 1 cambio_tarifario)
AvisoInternoRepositorioTest tests=11 failures=0 errors=0  (misma clave -> mismo id y 1 fila; sin clave/otra clave -> 4 filas)
CU80CanalPushTest   tests=11 failures=0 errors=0
:servicios:notificaciones:webTest, :servicios:tarifas:webTest  BUILD SUCCESSFUL (la cabecera llega al caso de uso)
```
Esquema: `scripts/generar_ddl.py` (sin pendientes), `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`; `verificar_criterios.py`: «Sin divergencias entre la boveda y el codigo».

## Sin cubrir
- Una clave por usuario no se modela: la clave es única globalmente (un UUID por petición).
- El replay de `publicarTarifario` devuelve el estado ACTUAL de la versión (no el del momento de la primera respuesta).
- Verificación de «segundo intento = un efecto» una por una para las 6 operaciones de transparencia no se hizo (solo el detector).
