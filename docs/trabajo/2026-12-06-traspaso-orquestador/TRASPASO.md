# Traspaso del orquestador del marketplace — 2026-12-06 00:05 (hora de Bolivia)

> Lo escribe la sesión que orquestaba el marketplace (fork «continua sin parar carajo (Branch)» [dfd61a]) antes de
> cambiar de cuenta porque se le terminan los tokens. Leé esto entero antes de lanzar nada: hay sesiones de nube
> corriendo y relanzar sin mirar duplica trabajo.

## Quién lleva qué
- **Marketplace (Olas 1, 2 y 3):** este orquestador. pasanaku-49, que lo orquestaba antes, ya no responde.
- **Kong** (`docs/trabajo/2026-12-02-kong-capturas-microservicios/`): lo lleva **otro fork** de la misma conversación,
  «continua sin parar carajo (Branch)» [f3c93b] (PLAN, REPORTE, regresión final, documentos a dev/test). No tocar.
- **Tablero:** «Avance total · AportaYa» https://claude.ai/artifact/F7k811tXuFwownoDB4apbi (slug
  `7250fa59-bddb-412d-b018-f563c8df8f11`). Última versión (del fork de Kong, después de las 00:05): **265 / 378 (70,1 %)**, versión `1796529889-1f48`.
  Cifras con `.claude/hooks/plan_status.py --path <PLAN>` sobre la copia más reciente de cada plan (dev, test o rama de la ola):
  celular = suma de los 6 `docs/trabajo/2026-12-04-corr-*/PLAN.md` (121/131); Kong 76/98 (regresión final en verde y REPORTE final, según el fork de Kong); Ola 1 `2026-12-05-marketplace-socios/PLAN.md` 19/34;
  Ola 2 `…/OLA-2/PLAN.md` 22/60 (rama `claude/marketplace-ola2-plan`); Ola 3 `…/OLA-3/PLAN.md` 27/55 (rama `claude/marketplace-ola3-plan`).
  Ojo: `plan_status.py` cuenta HECHO si la palabra aparece en el texto de una fila A MEDIAS.

## Decisiones de Pablo (no volver a preguntar)
- 14 categorías aprobadas tal cual (#622, D7): Almacén, Tecnología, Hogar, Salud, Belleza, Moda, Educación, Bebés,
  Mascotas, Deportes, Ferretería, Restaurantes, Movilidad, Servicios.
- Íconos (#614): excepción ACOTADA en `scripts/ci/sin_capturas.sh` para `packages/diseno_flutter/assets/categorias/` (solo WebP)
  y, por respuesta explícita aparte, para `herramientas/iconos-3d/maestros/` (solo PNG). Ampliar una guarda de CI exige
  preguntarle explícitamente: el clasificador bloquea inferirlo.
- Firebase para push del chat: «ahorita lo consigo». Hasta entonces, sustituto declarado (regla 65).
- Sesiones de nube en **Sonnet** (`claude-sonnet-5-5`), lo más rápido posible.
- Kong: #609 ya aplicado en TEST con su OK; H1.S3 (reescritura del historial) al final.

## Acuerdo con el fork de Kong
Si la sesión nueva del marketplace tarda, el fork de Kong [f3c93b] mergea **#620** cuando tenga R2 PASS con CI en verde y, después, **#637**. No toca nada más del marketplace. Antes de mergear vos, fijate si ya lo hizo (`gh pr view 620 --json state`).

## Ya en dev
#613 (contrato y modelo Ola 1), #618 (tienda nueva en la app, R1 PASS), #622 (semilla de 14 categorías, R1 PASS),
#664 (minimatch 11.0.10: arregla el rojo de OSV-Scanner que tenían varias líneas). Espejo `frontend-mirror/dev` sincronizado tras cada merge.

## Estado por PR (06/12 00:05)
| PR | Línea | Estado | Próximo paso |
|---|---|---|---|
| #637 | Ola 2 · L4 portal del socio | **R1 PASS** (head a187b440d) | mergear DESPUÉS de #620 (trae copia vieja de los contratos de su orquestadora) |
| #620 | Ola 2 orquestadora | R1 FAIL; arregló el e2e intermitente `catalogo-gobierno.e2e.ts:151` (`allSettled`) | sesión de cierre `trig_012b4Hr338VnTuEF7XVdnwU2` → «LISTO PARA R2» → lanzar R2 |
| #639 | Ola 2 · L3 cumplimiento y backoffice | LISTO PARA R1 | revisora `trig_016PVzbh9tfgv3df8LyrFiaf` corriendo |
| #641 | Ola 2 · L1 socios | LISTO PARA R1 | revisora `trig_01KBchSguL1DCa4j7j1an4UL` corriendo |
| #642 | Ola 3 · L2 tiempo real | LISTO PARA R1 | revisora `trig_018nhYQsN2XprcUx2Yf1xR9u` corriendo |
| #636 | Ola 2 · L2 billetera (DINERO, regla 91) | R0 FAIL, arreglando | arregladora `trig_01CmruPHsKhX6QviiVSyiw28` |
| #638 | Ola 3 · L1 conversaciones | R1 FAIL, arreglando | arregladora `trig_0143Qr17a6shSP6FCVTnJPbu` → «LISTO PARA R2» |
| #640 | Ola 3 · L3 chat en la app | R0 FAIL, arreglando | `trig_01LyPtNBm8QNdzfwiYnu95aW` |
| #633 | Ola 3 · L4 bandeja del socio | R0 FAIL, arreglando (relevo) | `trig_01Qwn2QsyPqnVA3x6ucDBhqP` |
| #619 | Ola 3 orquestadora | R2 FAIL, arreglando | `trig_01KJ4mWR4WEHMR3Y4fWBxUBE` → «LISTO PARA R3» |
| #616 | Ola 1 · L1 tienda | R2 FAIL, arreglando | `trig_01Q8jPHrsdHSwp5Z5Bu3RQK8` → «LISTO PARA R3» |
| #630 | Ola 1 · L2 reseñas | R1 FAIL, arreglando (último rojo: «La bóveda y el esquema no divergen») | `trig_01CNFsww5vixK4BRneT1tuNf` |
| #614 | Ola 1 · L4 íconos | excepción aplicada; nuevo rojo «Frontend — Flutter y Angular» | `trig_01T29zeVaj1ha7JSoDL4kZfG` (maestros + cierre) |
| #670 | integración anticipada | PR DRAFT de referencia, NO MERGEAR | guía para el merge final; ver también `ORDEN-DE-MERGE.md` (#655) |

Los triggers están en la cuenta «Daniel» (uuid 8c652bcb…), entorno `env_01VBYQNXLQ58TpEiRm9abXru`. Desde otra cuenta
no se ven: juzgar por GitHub (comentarios y pushes de cada rama). La cuenta «Pablo» (ab40f226…) usa `env_014AAHJZ2DL2to6aHEWJ4WXa`.
Para encontrar el entorno de una cuenta nueva: `RemoteTrigger list` y leer `job_config.ccr.environment_id`.

## Cómo se trabaja (el ciclo)
1. Arregladora (Sonnet) corrige hallazgos del último veredicto, merge de dev (nunca rebase), CI verde, comenta `## LISTO PARA R<n>`.
2. Revisora independiente (Sonnet) reproduce y comenta `## R<n> · PASS · head <sha>` o `## R<n> · FAIL · head <sha>`.
3. PASS + CI verde + `git merge-tree` limpio contra dev + orden de #655 respetado (orquestadora antes que sus líneas) → `gh pr merge --merge`
   y sincronizar el espejo:
   `git fetch origin dev && git fetch frontend-mirror dev && if git merge-base --is-ancestor frontend-mirror/dev origin/dev; then git push frontend-mirror origin/dev:refs/heads/dev; else sha=$(git commit-tree "origin/dev^{tree}" -p frontend-mirror/dev -p origin/dev -m sync); git push frontend-mirror "$sha:refs/heads/dev"; fi`
4. Cuando una ola entera esté en dev: promoción a test por cherry-pick `-m 1` (el VPS autodespliega `test`), y TestFlight 7 desde la Mac.

Vigía (avisa al primer comentario nuevo de veredicto o LISTO; relanzarlo tras cada evento):
`for n in <PRs>; do gh pr view $n --json comments -q '.comments[]|select(.createdAt > "<T0>")|"\(.id)|\(.body|split("\n")[0])"' | grep -E '\|(## )?(LISTO PARA R[0-9]|R[0-9] · (PASS|FAIL))'; done` (guardando los ids ya vistos).

Prompts de arregladora y revisora: copiarlos de cualquier trigger `MKT …· sonnet` (`RemoteTrigger get`); llevan setup de Docker
(`mirror.gcr.io/library/postgres:16` re-etiquetada), reglas, «commit + push tras cada hallazgo», «no mergees», «no cambies guardas de CI».
`run_once_at` a 1–2 min; si a los 3 min `list_runs` sigue vacío y `get` no muestra `last_fired_at`, `action: run`.

## Lo que espera a Pablo
Firebase (push del chat) · probar TestFlight 5 y 6 · cuenta de TEST con segundo factor (celular, CORR-B) · confirmar «Tu sesión se cerró/venció» ·
token de operador en `~/.aportaya-test-token-operador` (Kong H3.S4.M8) · OK de H1.S3 al final.
