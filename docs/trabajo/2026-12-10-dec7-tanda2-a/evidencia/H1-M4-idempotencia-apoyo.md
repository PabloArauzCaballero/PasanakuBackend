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

## Defectos reales encontrados (la repetición hoy duplica el efecto y no hay clave que lo evite)
1. `emitirAvisoInterno` (notificaciones): cada POST crea otro `aviso_interno`; la tabla no tiene columna de clave. Corregirlo exige columna + índice único en el modelo, regenerar DDL y jOOQ y declarar el header en el contrato (cambio compatible).
2. `publicarTarifario` (tarifas): cada POST clona otra versión del tarifario y emite otro `tarifas.tarifario_en_preaviso`. Mismo remedio: clave persistida con índice único.

Ninguna de las dos mueve dinero por sí sola (el tarifario nuevo no rige hasta `ponerTarifarioVigente`, que sí es idempotente).
