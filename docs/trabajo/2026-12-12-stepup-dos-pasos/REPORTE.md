# REPORTE — Segundo factor en dos pasos (2026-12-12)

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `wip/claude/stepup-dos-pasos-20261212`
- Microtareas: 3 HECHO de 3.

## Completado
- `dominio/desafio-en-curso.ts`: abre el desafío, lee `tipoDeFactor` (identidad.yaml 2.2.0) y verifica con ese factor.
  - Con TOTP, si no hay desafío vivo lo reabre sin preguntar.
  - Con un factor de mensaje (correo, SMS, WhatsApp) nunca verifica un código escrito antes del envío: corta con
    `CodigoRecienEnviado`.
- `compartido/dialogo-de-acto.ts`:
  - abre el desafío al abrirse el diálogo;
  - el campo dice de dónde sale el código;
  - con un factor de mensaje ofrece «Mandarme otro código»;
  - si el código de correo falla, manda uno nuevo y lo avisa en el campo.

## Evidencia (ejecutada)
- `yarn typecheck` (apps/backoffice): sale 0. Antes hubo que correr `./gradlew generateOpenApiClients` y
  `node packages/tokens/scripts/a-css.mjs`, porque los archivos generados no se versionan.
- `ng test` en `src/app/rutas/sistemas/**`: 54 archivos, **260/260** en verde.
- `ng test` en `cumplimiento/participantes`: **14/14** en verde.
- Suite completa `yarn test:front`: 1624 en verde y 12 en rojo.
  - Las 12 rojas eran de `nucleo/entrada-estricta.spec.ts` y `acciones-de-medida.spec.ts`.
  - **`entrada-estricta` ya falla en `dev` sin este cambio**: 9/9 en rojo con el cambio guardado en stash. Es
    preexistente y no se tocó.
  - `acciones-de-medida` se ajustó y quedó 14/14.
- `eslint` sobre los archivos tocados: limpio.
- `python3 scripts/verificar_frontend.py backoffice`: **TODO OK** (ningún archivo pasa de 200 líneas).
- Playwright `e2e/stepup-por-correo.e2e.ts`, escritorio en claro y oscuro: **2/2** en verde.
  - Backend simulado y declarado: `page.route` con datos sintéticos.
  - Comprueba el texto «Te enviamos un código a tu correo», un solo desafío, la verificación sobre `d1` con
    `{tipo: CORREO, valor}` y el POST del alta con la evidencia.

## A medias / pendiente
- **No probado contra identidad real.** Falta repetirlo en TEST con el super admin D39, mirando el correo recibido.
- `FirmaAtada` (actos de dinero) sigue en un paso. Tiene el mismo defecto para una operadora D39. Va en otro PR.
- Hallazgo fuera de alcance: en modo oscuro el botón primario del diálogo («Crear usuario») sale sin texto legible.
  Es el ítem 5.4 del catálogo (token `accent`).
- PR: la puerta de pre-push de esta sesión es la del repo de AloVida (`yarn pw`, `check-max-lines.mjs`). Bloquea el
  envío a la rama de trabajo y también `gh api`. Por eso todo quedó en `wip/…`, y el PR lo abre una persona desde
  GitHub.
