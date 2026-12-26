# Plan — Ningún rechazo de grupos, chat o tienda termina en «Algo salió mal» (condición 208)

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Predecesor: el cruce de códigos de E8 y el patrón de E2
- Resultado observable: cuando el servidor rechaza algo en un grupo, en el chat o en la tienda, la persona lee qué pasó y qué puede hacer.
- Kill-test: agregar un código al contrato sin darle texto y que la suite siga en verde.

## Alcance
- IN: textos en la app y una prueba que recorre los tres contratos.
- OUT: widgets (los tiene V1), el catálogo propio de E2, el servidor. El perfil del integrante lo hace T1.

## H1 — Cada rechazo se entiende
**CA:** Dada una operación de grupos, chat o tienda que la app usa, cuando el servidor la rechaza, entonces el texto dice qué pasó y qué hacer. **DoD:** suite de la app y `flutter analyze`. **Estado:** HECHO

### H1.S1 — Textos y prueba
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Textos de grupos en un mapa propio | los que llegan a la app tienen texto propio, sin hablar de la reputación de otra persona | `test/unidad/codigos_de_grupos_y_chat_test.dart` | HECHO |
| H1.S1.M2 | Los dos rechazos al abrir un chat | «es tu propio negocio» y «ese producto ya no está» tienen texto propio | ídem | HECHO |
| H1.S1.M3 | La prueba recorre los tres contratos | un código sin texto y sin motivo anotado la hace fallar | ídem, y con un código agregado a propósito | HECHO |
| H1.S1.M4 | Códigos de la 185 (E12): pasar un cupo y disolver, apagados | `AP-CU63-09` y `AP-CU64-08` tienen texto; `AP-CU65-02` no aconseja pasar el cupo; la prueba pasa con y sin ese contrato | ídem, unido con `3cee05d72` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E2 cambia el mismo catálogo | conflicto al unir | mapa y prueba en archivos aparte; una sola línea en común |
