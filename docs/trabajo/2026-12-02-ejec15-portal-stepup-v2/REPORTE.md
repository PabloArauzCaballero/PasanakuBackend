# Reporte — EJEC-15 · portal backoffice al step-up v2 (B-59)

> **AVANCE: 5 / 7 — 71,4 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec15-portal-stepup-v2`
- Peldaño de evidencia alcanzado: `TESTED` contra doble (H1, H2, H3: identidad 1.1.0 / nucleo 1.7.0 / entregas 2.5 no integrados). Sin prueba visual: `VERIFIED_FUNCTIONAL_ONLY` no alcanzado (ver No cubierto)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `paso-de-seguridad-v2.ts`: el desafío se abre con `proposito=ADMIN` + `audiencia` (derivada del acto) + `acto` + `recurso` + `monto` + `moneda`; atadura fuera de contrato se rechaza sin red; AP-CU04-12 mapeado al campo del código | `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts --reporters=verbose` | PASS 16/16 **contra doble** (correcto ×2, límite ×5 incl. `999999999999.99` y desafío vencido AP-CU04-08, inválido ×9 incl. 422 AP-CU04-12, 401, 403) · `evidencia/h1-paso-de-seguridad-v2.txt` |
| H2.S1.M1 | Dominio CU-11: `ataduraDeRetiro` firma `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + orden + **lo solicitado** (de la orden del servidor); `rechazoDeRetiro` manda AP-CU11-02/07 y AP-CU04-* al campo del código y AP-CU11-17 a un mensaje accionable; `evidenciaMfa` en la entrada | `yarn ng test --include=src/app/rutas/operacion/retiros/dominio/cu11-aprobacion-de-retiro.spec.ts --reporters=verbose` | PASS 10/10 contra contrato-espejo nucleo 1.7.0 · `evidencia/h2-dominio-retiro.txt` |
| H2.S1.M2 | Pantalla CU-11: campo de código (`ap-campo-de-firma` sobre `ap-campo-otp`), firma atada antes de aprobar, sin doble envío (un solo desafío en vuelo), evidencia reusada tras respuesta perdida (misma clave, sin otro desafío), rechazo del segundo factor al campo con código borrado y desenlace/motivo conservados, AP-CU11-17 como aviso | `yarn ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 45/45 (6 archivos, incl. a11y axe) · typecheck y lint exit 0 · `evidencia/h2-pantalla-retiro.txt`, `evidencia/h2-typecheck-lint.txt` |
| H3.S1.M1 | Dominio de la mesa: `consultar` (`GET /entregas/{id}`, doble de entregas 2.5), `ConsultaDeEntrega` (cargando/hallada/404/503/error), `ataduraDeEntrega` (entrega + **neto**), `autorizar` con `{ evidenciaMfa }`, `EnvioDeMesa.enviarFirmado` (rechazos AP-CU22-13/14, AP-CU28-10/11, AP-CU04-* al código; AP-CU22-22/AP-CU28-14 como aviso) | `yarn ng test --include=src/app/rutas/operacion/entregas/dominio/firma-de-mesa.spec.ts --reporters=verbose` | PASS 14/14 contra doble · `evidencia/h3-dominio-mesa.txt` |
| H3.S1.M2 | Pasos de la mesa: autorizar y emitir traen la entrega del servidor (cuatro estados en `ap-entrega-a-firmar`, neto en el diálogo de confirmación), piden el código (`ap-campo-de-firma`) y firman atado a entrega + neto; el cuerpo de autorizar es `{ evidenciaMfa }` y el de emitir suma `evidenciaMfa`; AP-CU22-14 al código; 503 AP-CU22-20 no firma | `yarn ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 37/37 (5 archivos, incl. a11y axe de la mesa) · typecheck y lint exit 0 · `evidencia/h3-pasos-mesa.txt`, `evidencia/h3-typecheck-lint.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M1 · H4.S1.M2 | TODO | — (en curso en esta sesión) |

## Evidencia
- `evidencia/h1-paso-de-seguridad-v2.txt` — salida verbose del spec del step-up v2.
- `evidencia/h2-dominio-retiro.txt` — salida verbose del dominio CU-11.
- `evidencia/h2-pantalla-retiro.txt` — los 6 specs de retiros (45 pruebas).
- `evidencia/h2-typecheck-lint.txt` — typecheck y lint del backoffice.
- `evidencia/h3-dominio-mesa.txt` — dominio de la firma de la mesa (14 pruebas).
- `evidencia/h3-pasos-mesa.txt` — los 5 specs de la mesa (37 pruebas).
- `evidencia/h3-typecheck-lint.txt` — typecheck y lint tras H3.
- Clientes: `./gradlew generateOpenApiClients --no-parallel --no-build-cache` exit 0 (como el CI). Efecto colateral: modifica
  6 clientes Dart versionados (`clientes/dart/*`, +70 líneas); se restauraron con `git checkout -- clientes/dart` porque
  están fuera de alcance (anotado como deuda: los Dart commiteados no coinciden con su contrato).
- Tokens: `yarn workspace @aportaya/tokens build` (genera `tokens.css`, gitignored) necesario para compilar las pruebas.
- Entorno: `yarn install --immutable` exit 0 con `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (corepack no
  resuelve `repo.yarnpkg.com` desde la nube: `getaddrinfo ENOTFOUND repo.yarnpkg.com`).

## No cubierto
- Integración real con identidad (EJEC-13) y núcleo (EJEC-10): todo lo de H1/H2 corre **contra doble**.
- Prueba visual (capturas en 3 viewports y 2 temas) de la pantalla de retiro con el campo nuevo: no ejecutada todavía.
- P-25, P-12 y los 19 actos de gobierno: sin empezar (ver Pendiente).
- `ANULAR_DESEMBOLSO` (anulación de orden, R10-18/B6 de EJEC-10): el portal no tiene pantalla de anulación en esta rama; no se migró.

## Desvíos del plan
- H2.S1.M2: se extrajeron `firma-atada.ts` y `campo-de-firma.ts` (tope de 200 líneas del verificador; segundo uso real en H3) y el spec del retiro se partió en `.step-up.spec.ts` (se movió la prueba «respuesta perdida», no se borró ni se debilitó).
- Las pruebas preexistentes del retiro se adaptaron al requisito nuevo (B-59: sin código no hay firma): cada envío pasa por el desafío atado con aserción exacta del cuerpo; las aserciones de cuerpo se volvieron más estrictas (`toEqual` con `evidenciaMfa`).

## Riesgos residuales
Ver PLAN, A1–A5.

## Decisiones y ambigüedades
Ver PLAN, A1–A5.
