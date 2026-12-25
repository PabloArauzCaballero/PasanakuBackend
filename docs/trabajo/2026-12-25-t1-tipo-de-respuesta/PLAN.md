# Plan — El tipo de respuesta no admitido contesta 406

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: quien pide una respuesta en un formato que la ruta no da recibe 406 `AP-VAL-04` en JSON.
- Kill-test: pedir una ruta con un `Accept` que no puede dar y recibir algo distinto de 406.

## Alcance
- IN: `plataforma/comun-web` y una prueba en cada servicio que devuelve archivos. OUT: publicidad (la hace E3) y el contrato de las rutas.

## H1 — El formato que se pide no cambia el resultado
**CA:** Dado un pedido con un tipo de respuesta no admitido, cuando llega, entonces es 406; y un rechazo conserva su código.
**DoD:** pruebas web de comun-web y de los 17 servicios en verde, y recorrido por el gateway. **Estado:** HECHO

### H1.S1 — Respuestas de error
**CA:** el cuerpo de un error sale siempre en JSON. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | 406 `AP-VAL-04` | `TipoDeRespuestaWebTest` | `gradlew :plataforma:comun-web:webTest` → verde | HECHO |
| H1.S1.M2 | El cuerpo de un error no se negocia | cada error conserva su estado y su código | `gradlew :plataforma:comun-web:webTest` → verde | HECHO |
| H1.S1.M3 | Prueba en los servicios con descargas | identidad, kyc e inversiones | `gradlew webTest` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cambiar respuestas que hoy andan | un cliente deja de leerlas | `loAdmitidoSigueIgual` y las pruebas web de los 17 servicios |
