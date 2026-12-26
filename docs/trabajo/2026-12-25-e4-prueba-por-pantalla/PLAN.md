# Plan — Prueba por pantalla con los servicios reales, para TEST

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Pedido de la orquestadora, repartido con E8 (mora y defensa)
- Resultado observable: se sabe qué funciona en la app cuando la usa una persona contra los 17 servicios, y cada falla tiene cómo repetirla y dueña.
- Kill-test: un flujo marcado como bueno que falla al repetirlo con los mismos pasos.

## Alcance
- IN: grupos (crear, invitar, entrar, firmar, sorteo), soporte, extracto, cambio y recuperación de clave. Tres casos en cada uno: ideal, límite, y servicio caído o respuesta perdida.
- OUT: corregir lo ajeno. Mora y defensa (E8). El servidor de TEST. Las fallas de seguridad no se describen acá: van a su dueña.
- Base: `3d06cb021` (#1169 con `dev`); soporte, retiro y grupo, sobre la unión 8+9 (`6732add15`, la app de #1189).

## H1 — Los cuatro flujos, recorridos
**CA:** Dada una persona con la app, cuando hace cada flujo, entonces termina o entiende qué pasó. **DoD:** guion que lo repite y captura mirada. **Estado:** A MEDIAS

### H1.S1 — Recorridos
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entrar con celular y clave | se entra por la pantalla, sin sesión preparada | guion | HECHO |
| H1.S1.M2 | Crear un grupo e invitar | el grupo queda en la base y el enlace sirve; repetir no crea otro | guion | HECHO |
| H1.S1.M3 | Entrar por el enlace y firmar | la persona queda como integrante una sola vez | guion | HECHO |
| H1.S1.M4 | Iniciar y ver el sorteo | todos ven el mismo orden | guion | HECHO |
| H1.S1.M5 | Extracto | los movimientos coinciden con el libro | guion y consulta | A MEDIAS |
| H1.S1.M6 | Cambiar y recuperar la clave | la nueva entra y la vieja no | guion | HECHO |
| H1.S1.M7 | Soporte | se abre un caso y se ve su estado | guion | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La versión web no es el teléfono | biometría y cámara quedan afuera | declararlo |
| Datos sintéticos | no aparecen casos de volumen | declararlo |
