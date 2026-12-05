# Reporte — Causa raíz del intermitente `deep_link_test 02` (Release iOS)

> **AVANCE: 0 / 9 — 0,0 %.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama(s): `claude/celular-deep-link-intermitente` (PR draft #628, diagnóstico)
- Peldaño de evidencia alcanzado: `DISCOVERED` (causa) · `WRITTEN` (instrumentación)
- Estado provisional: escrito mientras corre el CI instrumentado (run 47514758464). Se reescribe al cerrar.

## Completado
ninguna

## A medias
### H1.S1.M1 — Log nativo al recibir la URL
- Qué anda: `SceneDelegate.swift` registra `[enlace-diag] nativo …` (esquema + host) y reenvía al `sceneLifeCycleDelegate`, igual que `FlutterSceneDelegate.mm:73`.
- Qué no anda: sin verificar; no hay macOS local, solo CI.
- Qué falta exactamente: que termine el job Release iOS de la corrida 47514758464 y ver la línea en el log.
- Dónde quedó: rama `claude/celular-deep-link-intermitente`, PR #628. Sin compilar todavía (lo compila el job).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | TODO (código escrito en `_soporte.dart`, sin verificar) | log del job |
| H1.S1.M3 | TODO (test 03 + volcado en `ci.yml` escritos) | log del job |
| H1.S1.M4 | TODO | ≥1 falla y ≥1 éxito instrumentados |
| H1.S2.M1–M5 | TODO | causa demostrada |

## Evidencia
Las tres fallas previas tienen la misma firma (jobs 145555302605, 145599749027, 145647598410):
```text
Received action(s) in scene-update: UIOpenURLAction
«Invitación al grupo» no se vio en 10057 ms · en el árbol: 0 · tocables: 0 · ciclo de vida: null · ruta: /portada
```
Y no aparece `Enlace recibido por el enrutador` en el proceso del test 02 (sí en el del test 01, que no pasa por el SO: usa `initialLocation`).

## No cubierto
Todo lo de iOS: sin ejecutar todavía.

## Desvíos del plan
- AppDelegate sin log: con UIScene, UIKit entrega la URL a la escena, no a `application:openURL:`. Ver `FlutterSceneLifeCycle.mm:446-449`.
- `.claude` avisa que hay un `BLOQUEADO` en `docs/trabajo/2026-12-04-corr-b-alta/PLAN.md` (H9.S1.M5). No es de este trabajo y no lo toqué.

## Riesgos residuales
Puede que el intermitente no se reproduzca en las primeras corridas.

## Decisiones y ambigüedades
A1 y A2 del PLAN (a confirmar con el dueño del repo).
