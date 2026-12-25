> **AVANCE: 2 / 4 — 50,0 %.** (microtareas de este plan; M3 A MEDIAS, M4 en curso hasta abrir el PR). Filas de origen cerradas: **0 de 14**; `recorrido-real-local` H2.S2.M2 avanzó (recorrido 3×2 hecho) pero sigue A MEDIAS por mutaciones/rutas con parámetro.

# Reporte — dec4 atlas

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec4-atlas-20261209`
- Peldaño de evidencia: **VERIFIED** (solo recorrido de lectura del backoffice, stack local, Chromium). Cambio de código: un spec nuevo `apps/backoffice/e2e-real/recorrido-3x2.real.ts` (no corre en CI).
- No hay decisión D1–D32 que cierre estas filas. D25 ya cerró H3.S1.M1/M2 antes.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Docker + stack de 8 servicios UP + `ng serve` backoffice 200 | `levantar.sh`; `curl :4300/ingreso` | PASS |
| H1.S1.M2 | 57 rutas × 3 viewports × claro/oscuro = 342 celdas, sin errores 4xx/5xx salvo ENVIRONMENT | `yarn playwright test -c playwright.real.config.ts recorrido-3x2 --trace off` → `1 passed (3.8m)` | PASS · `evidencia/recorrido-3x2.md`, `matriz-3x2.json` |

## A medias
### H1.S1.M3 — filas de dispositivo y campaña
- Qué anda: clasificación con causa para cada fila (`evidencia/clasificacion.md`).
- Qué no anda: no se ejecutó ningún doble de tres niveles en esta sesión (cámara, perfil de rendimiento, `kyc`).
- Qué falta: Android/iOS con cámara (H10.S2.M2, M4 arranque, H6.S3.M8); levantar `kyc`+almacén (H7.S1.M3); decisión de Pablo sobre candado en arranque en frío web; H6.S2.M3 es de Pablo.
- Dónde quedó: solo docs + spec.
### H2.S2.M2 (recorrido-real-local) — avance parcial
- Anda: 342 celdas de lectura. No anda/falta: rutas con parámetro, mutaciones por UI, doble revisión de todas las capturas (se miraron 3 de 342).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | EN CURSO | PR a dev |
Filas 14 de origen (H6.S3.M8, H10.S2.M2, H10.S2.M4, dec3 M4/M6/M8/M9, campaña H2.S2.M2/H3.S3.M1/H4.S1.M1): sin cambio de estado.

## Evidencia
`evidencia/recorrido-3x2.md`, `evidencia/matriz-3x2.json`, `evidencia/clasificacion.md`. Las 342 capturas no se versionan (regla 40).

## No cubierto
Mutaciones, rutas con parámetro, otros roles en 3×2, TEST, Android/iOS, regresión del backoffice, `kyc`/`notificaciones`/`tarifas`.

## Desvíos del plan
Hubo que regenerar a mano el cliente Angular de `publicidad` (faltaba `conjunto.ts` tras `levantar.sh`) y correr `operadores.py` (pip `argon2-cffi`). Un primer guion descartaba los errores de carga; corregido y repetido.

## Riesgos residuales y deuda (hallazgos, sin corregir)
1. `/ayuda` a 390 px desborda 252 px en horizontal.
2. `levantar.sh` no deja el cliente de `publicidad` completo ni crea las cuentas en un contenedor limpio.
3. Proxy local manda `/identidad/verificaciones` (servicio `kyc`) a `identidad`: 404.

## Decisiones y ambigüedades
Candado en arranque en frío web (no-op por `kIsWeb`): confirmar con Pablo.
