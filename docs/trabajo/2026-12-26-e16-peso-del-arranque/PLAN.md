# Plan — La primera carga del backoffice entra en su tope

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (`apps/backoffice`) · Predecesor: ninguno
- Base: b4ab9e043 · Rama: `claude/e16-peso-del-arranque-20261226`
- Resultado observable: el build de producción termina bien y la primera carga pesa 535 kB o menos.
- Kill-test: `ng build` corta con «bundle initial exceeded maximum budget».

## Alcance
- IN: lo que entró a la primera carga sin hacer falta ahí.
- OUT: el tope de `angular.json`, que no se toca; `packages/ui`; `tareas-por-rol`.
- Ambigüedades registradas: ninguna.

## H1 — Primera carga liviana
**CA:** Dado el backoffice, cuando se compila para producción, entonces la primera carga pesa 535 kB o menos y nada cambia para quien lo usa.
**DoD:** build, lint, unitarias y recorridos de las piezas tocadas.
**Estado:** HECHO

### H1.S1 — Sacar lo que no hace falta al abrir
**CA:** el mismo. **DoD:** las microtareas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Las explicaciones se piden después de la primera carga | no están en el paquete inicial y «Ver procedimiento» sigue | `ng build --stats-json`, `visual-guia-procedimientos.e2e.ts` → verde | HECHO |
| H1.S1.M2 | El buscador global no trae el cliente de auditoría | no está en el paquete inicial y el buscador sigue | `ng build --stats-json`, `shell.e2e.ts` → verde | HECHO |
| H1.S1.M3 | Si la guía no se puede bajar, la pantalla sigue y se recupera | el enlace lleva a la guía entera y al navegar vuelve la sección | `nota-de-la-vista.spec.ts`, `shell.e2e.ts` → verde | HECHO |
| H1.S1.M4 | Si se navega con un pedido de la guía en vuelo y ese falla, se vuelve a pedir (rojo de la CI) | vuelve la sección sin otra navegación | `nota-de-la-vista.spec.ts` 8/0, `shell.e2e.ts` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| No llega el archivo de la guía | el enlace no apunta a la sección | lleva a la guía entera y se vuelve a pedir al navegar |
