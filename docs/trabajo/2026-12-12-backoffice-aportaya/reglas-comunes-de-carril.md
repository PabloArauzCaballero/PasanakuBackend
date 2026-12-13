

---
REGLAS COMUNES (valen para toda esta tarea; copiá esta sección en el prompt de toda sesión o subagente que lances)

Regla fuerte — subir todo de inmediato, aunque sea borrador:
1. Cada avance se sube a GitHub en cuanto existe, aunque esté incompleto o con pruebas en rojo. Nunca termines un turno con trabajo sólo local.
2. Si un gate de pre-push bloquea tu rama, subí lo mismo a `wip/<tu-rama>`. Nunca uses `--no-verify`.
3. Abrí el PR hacia `dev` como borrador apenas haya un primer commit.
4. El estado de tu trabajo (PLAN.md con hitos) se sube a medida que cambia.
5. Toda sesión o subagente que lances lleva esta regla escrita en su prompt.
6. La tarea es idempotente: antes de cada paso mirá en GitHub ramas, PRs y archivos de tu carril y continuá desde ahí, sin duplicar.

Contexto: repo PasanakuBackend (rama base `dev`). Backoffice Angular en `apps/backoffice`, microservicios Java 21 Spring Boot en `servicios/*`. Seguí AGENTS.md y `.claude/rules/*` del repo: PLAN.md en `docs/trabajo/2026-12-12-<carril>/` antes del código, REPORTE.md al cerrar, archivos ≤200 líneas (`python scripts/verificar_frontend.py backoffice`), comentarios de código en inglés. Prohibido presentar datos ficticios como reales y decir «funciona» o «probado» sin evidencia ejecutada. Ningún secreto en el repo ni en mensajes.
Antes de typecheck y pruebas del front: `./gradlew generateOpenApiClients --no-parallel --no-build-cache` y `node packages/tokens/scripts/a-css.mjs`.

Carriles en paralelo (archivos disjuntos). No toques archivos de otro carril:
- L2 (en curso): QR del autenticador, identidad/TOTP y su pantalla de ingreso/perfil.
- L6 (en curso): sistemas/despliegues, sistemas/respaldos, sistemas/incidentes y su backend.
- L9 tarifario · L10 parámetros · L11 mensajería y proveedores · L12 catálogos operativos · L13 reportes · L14 guía de procedimientos.
Archivos compartidos (`configuracion/configuracion.routes.ts`, `configuracion/textos.ts`, contratos OpenAPI comunes, `ci.yml`): tocalos sólo si es imprescindible, con el cambio mínimo, y traé `dev` justo antes de empujar. Si necesitás un archivo de otro carril, dejalo escrito en el PR como dependencia, no lo edites.

Al cerrar: PR listo para revisión (no borrador) con qué, por qué, cómo probar, evidencia (pruebas ejecutadas con su resultado y capturas Playwright claro/oscuro en `.playwright/backoffice/visual/<carril>/`), riesgos y dependencias. Después mandale a la sesión padre (send_message a "@parent") un resumen corto: número de PR, rama, resultado de pruebas, qué quedó bloqueado y archivos que tocaste fuera de tu carril.
