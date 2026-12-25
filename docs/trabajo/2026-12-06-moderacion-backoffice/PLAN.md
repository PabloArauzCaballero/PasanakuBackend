# Plan — Pantalla de moderación del chat en el backoffice (MKT Ola 3 · H3.S5.M2)

- Fecha: 2026-12-06 · Repos afectados: este (`apps/backoffice`) · Predecesor: Ola 3 L1 (PR #638, backend de moderación CU-158)
- Resultado observable: una persona con `CONVERSACIONES_MODERAR` (rol `MODERADOR_CONTENIDO`) abre «Denuncias del chat» en Publicidad, ve las denuncias abiertas con el mensaje denunciado y su contexto inmediato, y decide cada una (procedente → el mensaje queda retirado; improcedente → vuelve a visible) con motivo escrito, tras una confirmación.
- Kill-test: abrir `/publicidad/chat` con una sesión sin `CONVERSACIONES_MODERAR` y ver la pantalla (o abrirla con el permiso y que resolver no llame a `POST /conversaciones/denuncias/{id}/resolucion`).

## Alcance
- IN: ruta `/publicidad/chat` + entrada fija del menú con ícono + permiso real del token; servicio de datos sobre el **cliente Angular generado** de `conversaciones` (`clientes/angular/conversaciones`, `DefaultService`); lista (4 estados) + ficha (mensaje y contexto) + diálogo de confirmación; specs, a11y, E2E contra backend simulado, capturas 3×2; REPORTE.
- OUT: backend (L1, no se toca); los planes orquestadores de la Ola 3 (otra sesión); app móvil y portal del socio; apelación del moderado (el contrato no la expone, ver ambigüedades); cualquier `ocultar/restaurar` suelto: no existe en el contrato.
- Contrato real encontrado (`servicios/conversaciones/src/main/resources/openapi/conversaciones.yaml`): `listarDenunciasDeMensajes` (GET `/conversaciones/denuncias`, `estado` ABIERTA|PROCEDENTE|IMPROCEDENTE, `limite`, `cursor`) y `resolverDenunciaDeMensaje` (POST `/conversaciones/denuncias/{denunciaId}/resolucion`, `{decision, motivo 1–500}`; 409 `AP-CU158-03` ya resuelta; 403 sin permiso). Ocultar/restaurar mensaje **es** la resolución (procedente = RETIRADO, improcedente = VISIBLE): no hay otras operaciones de moderación.
- Ambigüedades registradas: (1) el contrato no devuelve el motivo de una resolución ya tomada ni expone apelación (L1 reporte: «el motivo de la resolución no se persiste») → la pantalla no promete apelación; se confirma con Pablo si se quiere una ruta de apelación (regla 91.4.3) → `DECISION_REQUIRED`, fuera de esta microtarea. (2) Ubicación del menú: se cuelga de «Publicidad» (donde viven Socios y la moderación de piezas); si Pablo prefiere una sección propia, es mover una entrada.
- Hechos de partida: `clientes/angular/` está en `.gitignore` y lo genera `./gradlew generateOpenApiClients` (CI lo publica para los jobs frontend); aquí se generó con `:servicios:conversaciones:generarClienteAngular`. Vecino copiado: `rutas/publicidad/moderacion/` (lista + diálogo) y `rutas/publicidad/socios/` (lista + ficha), `e2e/socios/` (doble en Playwright + capturas 3×2).

## H1 — Moderación del chat en el backoffice
**CA:** Dado un operador con `CONVERSACIONES_MODERAR`, cuando abre «Denuncias del chat», entonces ve las denuncias abiertas (o un vacío que le dice por qué y qué hacer, o un error accionable con «Volver a intentar»), abre una y ve el mensaje con dos mensajes antes y dos después, y al decidir con motivo y confirmar la denuncia sale de la cola solo después del 2xx; sin el permiso no ve la entrada ni la ruta.
**DoD:** `yarn install --immutable`, `yarn lint`, `yarn typecheck`, specs de la pantalla en verde, `test:a11y` de la pantalla, E2E Playwright (backend simulado declarado) en verde, capturas 3 viewports × 2 temas inspeccionadas, `verificar_frontend.py backoffice`, regresión del backoffice en serie. **Estado:** HECHO

### H1.S1 — Acceso: permiso, ruta y menú
**CA:** la entrada «Denuncias del chat» aparece solo con `CONVERSACIONES_MODERAR` y la ruta la exige.
**DoD:** `yarn workspace @aportaya/backoffice test:front` (specs de menú/rutas/matriz) verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `CONVERSACIONES_MODERAR` abre la sección `ver:publicidad`; entrada fija `/publicidad/chat` con ícono `mensaje`; ruta con `requierePermiso` | sin el permiso no hay entrada ni ruta; con él, la hay | spec de menú y de ruta en verde | HECHO — `evidencia/specs-pantalla.txt` |

### H1.S2 — Datos sobre el cliente generado
**CA:** listar y resolver pasan por `DefaultService` generado, con idempotencia en la mutación y errores traducidos (nunca el cuerpo crudo).
**DoD:** spec de dominio en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `dominio/denuncias-chat.ts`: carga por cursor (`proximoCursor`), filtro `estado`, `resolver` con contexto idempotente, textos | pide `GET /conversaciones/denuncias?estado=ABIERTA&limite=…`; resolver manda `{decision, motivo}`; 409/403 → mensaje propio | spec: correcto, límite (cursor, página vacía), inválido (409, 403, 500) | HECHO — `evidencia/specs-pantalla.txt` |

### H1.S3 — La pantalla
**CA:** lista + ficha + confirmación con los cuatro estados, foco y nombres accesibles, tokens del sistema, claro/oscuro.
**DoD:** specs de componente y a11y en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Lista de denuncias (cargando, datos, vacío que orienta, error con reintento, «Cargar más») con filtro de estado | los cuatro estados se dibujan | spec de componente | HECHO — `evidencia/specs-pantalla.txt` |
| H1.S3.M2 | Ficha: mensaje denunciado resaltado + contexto, motivo y detalle; sin datos de contacto ni identificadores de personas | contenido retirado/borrado se muestra como estado, no como texto | spec de componente | HECHO — `evidencia/specs-pantalla.txt` |
| H1.S3.M3 | Diálogo de resolución: procedente (destructivo) / improcedente, motivo obligatorio, botón bloqueado en curso, error del servidor dentro del diálogo con lo escrito preservado, sale de la cola tras el 2xx | doble clic = 1 petición; 409 deja el diálogo abierto con el motivo | spec de componente | HECHO — `evidencia/specs-pantalla.txt` |
| H1.S3.M4 | Accesibilidad: axe sobre lista y ficha, foco devuelto al cerrar el diálogo | 0 violaciones | `yarn workspace @aportaya/backoffice test:a11y` | HECHO — `evidencia/specs-pantalla.txt` (axe en jsdom; teclado y foco real: E2E) |

### H1.S4 — E2E y prueba visual
**CA:** el flujo completo contra backend simulado y capturas 3×2 con consola/red limpias.
**DoD:** `yarn workspace @aportaya/backoffice test:e2e` del archivo nuevo, serial. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | E2E: abrir, revisar, resolver procedente e improcedente, 409, sin permiso, error 500 con reintento | pasan; sin errores de consola ni 4xx/5xx no provocados | `playwright test e2e/chat/` | HECHO — 7/7 contra backend SIMULADO, `evidencia/e2e-moderacion.txt` |
| H1.S4.M2 | Capturas móvil/tablet/escritorio × claro/oscuro (lista, ficha, diálogo, vacío, error), mirándolas | sin desborde, contraste legible | PNG + inspección declarada | HECHO — 18/18, 30 capturas miradas, `evidencia/e2e-visual.txt` (PNG ignorados por `.gitignore`, se regeneran con el E2E) |

### H1.S5 — Gates, regresión, reporte, PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | lint + typecheck + `verificar_frontend.py backoffice` + regresión del backoffice en serie | verdes | salidas pegadas en `evidencia/` | HECHO — `install.txt`, `lint-typecheck.txt` (incluye `verificar_frontend.py`), `regresion-test-front.txt` (1642), `regresion-test-a11y.txt` (109), `regresion-e2e.txt` (29) |
| H1.S5.M2 | REPORTE.md y PR a `dev` (sin mergear) | existe | `gh api …/pulls` devuelve la URL | HECHO — PR #691 (https://github.com/PabloArauzCaballero/PasanakuBackend/pull/691), `REPORTE.md` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El cliente generado no se versiona y CI lo regenera | el import falla si no se genera | CI ya publica `clientes/` para los jobs frontend; local: `generarClienteAngular` |
| Prism no sirve `conversaciones` | E2E contra el mock | doble por `page.route` declarado como simulado (patrón `e2e/socios/`) |
| Sandbox sin escritorio/OS del E2E | no correr Playwright | Chromium preinstalado; si falla se declara `BLOQUEADO` con evidencia |
