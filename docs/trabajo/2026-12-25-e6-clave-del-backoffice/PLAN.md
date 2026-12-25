# Plan — El backoffice conserva la clave cuando no sabe si la operación se hizo

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`apps/backoffice`) · Predecesor: condición 181, punto 3
- Resultado observable: un operador que repite una escritura en duda manda la MISMA clave, y si la primera sigue en proceso la pantalla vuelve a consultar y muestra su resultado.
- Kill-test: responder 409 `AP-CU00-02` a un reintento y ver que el siguiente envío sale con otra clave.

## Alcance
- IN: `apps/backoffice/src/app/nucleo` (interceptor de idempotencia, lista de rechazos, dos mensajes) y sus pruebas.
- OUT: portal de socios, app, servicios, filtro de plataforma (punto 12), y guardar la clave al recargar la página.
- Ambigüedades registradas: «vuelve a consultar» se toma como reenviar la misma petición con la misma clave (el servidor repite la respuesta guardada), hasta tres veces en 7 s. Confirmar con R6.

## H1 — La clave solo se suelta con un rechazo definitivo
**CA:** Dado un envío sin resultado conocido, cuando el operador repite, entonces viaja la misma clave salvo que el servidor haya dicho con un código conocido que no lo hizo.
**DoD:** pruebas del backoffice, typecheck y lint en verde.
**Estado:** HECHO

### H1.S1 — Interceptor
**CA:** 401, 403, 408, 409, 429, 5xx, sin respuesta y códigos desconocidos conservan la clave.
**DoD:** `ng test` de `nucleo` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lista cerrada de rechazos definitivos | Solo sus códigos sueltan la clave | `ng test --include='src/app/nucleo/cadena-de-red*.spec.ts'` → verde | HECHO |
| H1.S1.M2 | 409 `AP-CU00-02` vuelve a consultar con la misma clave | Tras el 409 llega la respuesta original | la misma prueba → verde | HECHO |
| H1.S1.M3 | El refresco por 401 repite con la misma clave | Las dos peticiones llevan la misma clave | la misma prueba → verde | HECHO |
| H1.S1.M4 | Suite, typecheck y lint del backoffice | Sin fallas nuevas | `yarn test:front`, `typecheck`, `lint` → verde | HECHO |
| H1.S1.M5 | «Salir» corta la espera (P2 de R6) | Después de cerrar la sesión no sale ningún reenvío | la misma prueba → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un rechazo no listado conserva la clave | Ninguno sobre plata: el servidor libera la clave ante un 4xx y vuelve a ejecutar | Prueba con código desconocido |
