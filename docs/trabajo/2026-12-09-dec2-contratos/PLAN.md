# Plan — Decisiones 2: contratos (D26 traspaso 503, D28 retiro de cobrarAporte, D29 cotización BCB)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: tanda2-l3l5, tanda2-l1, impl4-tanda2, impl3-decisiones-producto
- Resultado observable: (D26) identidad caída al verificar el KYC del entrante de un traspaso → 503 reintentable;
  (D28) `POST /aportes/obligaciones/{id}/pagos` (cobrarAporte) responde 410 y ya no está en el contrato ni en los clientes;
  (D29) una tarea diaria guarda la cotización oficial del BCB con URL, fecha y hora; vencida → conversión rechazada.
- Kill-test: con identidad caída, `POST traspaso` responde 422 (hoy) en vez de 503; `grep -r cobrarAporte apps/movil packages` no está vacío.
- Decisiones: D26, D28, D29 en `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md` (rama `pablo/docs/decisiones-2-20261209`).

## Alcance
- IN: `servicios/grupos`, `servicios/aportes`, `servicios/tarifas`, `plataforma/comun-dominio` y `comun-web` (solo la excepción 503 reutilizable),
  contratos OpenAPI y clientes generados, `docs/CasosDeUso/CU-64*`, `CU-21*`, `CU-30*`, catálogos generados, esta carpeta.
- OUT: `sql/` a mano, despliegues, `.github/**`, el resto de filas abiertas (se registran en REPORTE como pendientes con su motivo).
- Ambigüedades: ver REPORTE.md.

## H1 — D26 · Traspaso con identidad caída → 503
**CA:** Dado un traspaso cuyo entrante tiene KYC consultable, cuando identidad no responde (red, circuito abierto, 5xx), entonces 503 `AP-CU64-…` reintentable sin crear traspaso; KYC no aprobado sigue siendo 422; alta de grupo y postulación siguen degradando a NINGUNO.
**DoD:** tests dirigidos en verde, salida en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Excepción reutilizable `ServicioNoDisponible` → 503 + `Retry-After` en `ManejadorGlobalDeErrores` | La excepción sale 503 con código y mensaje | `./gradlew :plataforma:comun-web:test --tests '*ServicioNoDisponible*'` | HECHO |
| H1.S1.M2 | Puerto `nivelDeKycOCaida` en `HechosDeOtrosServicios` + `PersonasPorHttp` (distingue caída de NINGUNO; `nivelDeKyc` intacto) | caída/circuito abierto/5xx → vacío; 200 → nivel; 404 → NINGUNO | `./gradlew :servicios:grupos:test --tests '*HechosCaidaTest'` | HECHO |
| H1.S1.M3 | `GruposController.traspasar` usa el puerto nuevo y lanza 503; `TraspasoKycDelEntranteWebTest` en tres niveles | identidad caída → 503 y `cu64.ejecutar` nunca se llama | `./gradlew :servicios:grupos:webTest --tests '*TraspasoKycDelEntranteWebTest'` | HECHO |
| H1.S1.M4 | Contrato de errores (grupos.yaml 503) y CU-64 actualizados; clientes sin diff | `generateOpenApiClients` sin diff tras regenerar | gates de generadores | HECHO |

## H2 — D28 · Retiro de `cobrarAporte`
**CA:** Dado el contrato de aportes, cuando alguien llama `POST /aportes/obligaciones/{id}/pagos`, entonces 410 con mensaje de actualizar la app, sin efecto; `pagarCuotaConSaldo` intacta; la operación no existe en OpenAPI ni clientes.
**DoD:** `:servicios:aportes:test :servicios:aportes:webTest` + grep vacío.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Ruta retirada en aportes responde 410 (`OperacionRetirada`) y se borra `cobrarAporte` del OpenAPI y del controlador | POST a la ruta → 410 con código `AP-CU21-…` | `./gradlew :servicios:aportes:webTest --tests '*Retirad*'` | HECHO |
| H2.S1.M2 | Fixtures de las pruebas que usaban `cobrarAporte` migrados a `pagarCuotaConSaldo` | suites de aportes en verde | `./gradlew :servicios:aportes:test :servicios:aportes:webTest` | HECHO |
| H2.S1.M3 | Clientes regenerados, catálogos y simulado sin `cobrarAporte` | `grep -rI cobrarAporte apps/movil packages` vacío | grep + generadores sin diff | HECHO |

## H3 — D29 · Cotización oficial del BCB
**CA:** Dado el día, cuando corre la tarea, entonces se guarda en `catalogo.tipo_cambio` la cotización oficial con URL, fecha y hora; si la fuente falla no se inventa y se alerta; una cotización vencida rechaza la conversión.
**DoD:** `CU30TipoDeCambioTest` con base real + doble con HTML grabado en tres niveles.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Verificar el formato real de la página del BCB (regla 00) | Formato documentado en evidencia o BLOQUEADO con causa | `curl` a la página del BCB | HECHO |
| H3.S1.M2 | Parser + descarga con doble (HTML grabado) en tres niveles | correcto / límite / inválido pasan | `./gradlew :servicios:tarifas:test --tests '*Bcb*'` | HECHO |
| H3.S1.M3 | Tarea programada diaria + persistencia en `catalogo.tipo_cambio` + alerta | segunda corrida no duplica | `CU30TipoDeCambioTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin red hacia el BCB desde la sesión | H3.S1.M1 no verificable | Se registra BLOQUEADO con evidencia; parser contra doble declarado |
| Docker / Testcontainers | tests con base real | dockerd local + postgres:16 en 5433 |
