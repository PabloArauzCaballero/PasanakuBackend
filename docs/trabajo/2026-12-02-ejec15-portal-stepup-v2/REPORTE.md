# Reporte — EJEC-15 · portal backoffice al step-up v2 (B-59)

> **AVANCE: 1 / 7 — 14,3 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec15-portal-stepup-v2`
- Peldaño de evidencia alcanzado: `TESTED` (H1, contra doble de identidad 1.1.0); resto `DISCOVERED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `paso-de-seguridad-v2.ts`: el desafío se abre con `proposito=ADMIN` + `audiencia` (derivada del acto) + `acto` + `recurso` + `monto` + `moneda`; atadura fuera de contrato se rechaza sin red; AP-CU04-12 mapeado al campo del código | `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts --reporters=verbose` | PASS 16/16 **contra doble** (correcto ×2, límite ×5 incl. `999999999999.99` y desafío vencido AP-CU04-08, inválido ×9 incl. 422 AP-CU04-12, 401, 403) · `evidencia/h1-paso-de-seguridad-v2.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 · H2.S1.M2 · H3.S1.M1 · H3.S1.M2 · H4.S1.M1 · H4.S1.M2 | TODO | — (en curso en esta sesión) |

## Evidencia
- `evidencia/h1-paso-de-seguridad-v2.txt` — salida verbose del spec del step-up v2.
- Clientes: `./gradlew generateOpenApiClients --no-parallel --no-build-cache` exit 0 (como el CI). Efecto colateral: modifica
  6 clientes Dart versionados (`clientes/dart/*`, +70 líneas); se restauraron con `git checkout -- clientes/dart` porque
  están fuera de alcance (anotado como deuda: los Dart commiteados no coinciden con su contrato).
- Tokens: `yarn workspace @aportaya/tokens build` (genera `tokens.css`, gitignored) necesario para compilar las pruebas.
- Entorno: `yarn install --immutable` exit 0 con `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (corepack no
  resuelve `repo.yarnpkg.com` desde la nube: `getaddrinfo ENOTFOUND repo.yarnpkg.com`).

## No cubierto
Todo (recién planificado).

## Desvíos del plan
ninguno

## Riesgos residuales
Ver PLAN, A1–A5.

## Decisiones y ambigüedades
Ver PLAN, A1–A5.
