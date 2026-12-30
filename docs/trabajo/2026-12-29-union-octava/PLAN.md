# Plan — Unión de la octava tanda y pase a dev y test

- Fecha: 2026-12-29 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-28-tanda-siete`
- Resultado observable: los once PR #1214 a #1224 están juntos en `dev` y en `test`, con la integración continua en verde.
- Kill-test: `git merge-base --is-ancestor <punta de cada PR> origin/test` falla para alguno.

## Alcance
- IN: unir las once ramas, resolver lo que choca entre ellas, numerar los contratos, probar el conjunto, guía de despliegue.
- OUT: tocar el servidor de TEST (lo hace el dueño), `main`, encender interruptores, las próximas ramas sin asignar.
- Ambigüedades registradas: ninguna nueva; las decisiones pendientes están en el REPORTE de cada PR.

## H1 — Los once PR en una rama
**CA:** Dado cada PR aprobado por quien no lo escribió, cuando se une, entonces los verificadores del repositorio pasan.
**DoD:** `for f in scripts/verificar_*.py; do python3 $f; done` sin fallas.
**Estado:** TODO

### H1.S1 — Unir y resolver
**CA:** no queda ninguna marca de conflicto ni una regla que contradiga a otra.
**DoD:** `git grep -nE '^(<<<<<<<|>>>>>>>) '` vacío y los verificadores en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir los nueve primeros (#1214, #1216 a #1221, #1223, #1224) | las nueve puntas están en la rama | `git merge-base --is-ancestor` por punta | HECHO |
| H1.S1.M2 | Unir #1222 | su punta aprobada está en la rama | ídem | HECHO |
| H1.S1.M3 | Unir #1215 | su punta aprobada está en la rama | ídem. Está `c009f3298`; falta la corrección del texto de la devolución pendiente | A MEDIAS |
| H1.S1.M4 | Una cuenta suspendida sigue pagando su cuota con saldo | la cuota sale y el retiro no | prueba de integración de núcleo financiero | TODO |
| H1.S1.M5 | Bitácora reservada: sin permiso no aparece, con permiso sale sin detalle | las dos reglas valen juntas | `:servicios:auditoria:integrationTest --tests '*Bitacora*'` | TODO |

## H2 — El conjunto probado
**CA:** Dado el conjunto, cuando corre la integración continua, entonces termina en verde sin saltear pruebas.
**DoD:** los checks de GitHub sobre la punta final.
**Estado:** TODO

### H2.S1 — Pruebas
**CA:** compila y pasa en la Mac y en la integración continua.
**DoD:** salidas en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Servicios en la Mac | compila, formato, barrido y pruebas de lo cruzado | `gradlew testClasses spotlessCheck testBarrido …` → 0 | TODO |
| H2.S1.M2 | Portal y app en la Mac | tipos, lint, análisis y pruebas | `yarn … typecheck/lint`, `dart analyze`, `flutter test` → 0 | TODO |
| H2.S1.M3 | Revisión independiente de la unión | veredicto APRUEBA sobre la punta exacta | informe de quien revisa | TODO |
| H2.S1.M4 | Integración continua completa | todos los checks en verde | `gh api …/check-runs` | TODO |

## H3 — En dev y en test
**CA:** Dado el verde, cuando se fusiona, entonces `dev` y `test` tienen el mismo contenido.
**DoD:** `git diff origin/dev origin/test` vacío.
**Estado:** TODO

### H3.S1 — Fusiones
**CA:** las dos fusiones hechas por PR.
**DoD:** los dos PR en estado `merged`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Fusionar a `dev` | PR fusionado y `dev` en verde | `gh api …/pulls/<n>` → merged | TODO |
| H3.S1.M2 | Fusionar a `test` | PR fusionado y contenido igual al de `dev` | `git diff origin/dev origin/test` vacío | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Dos ramas correctas por separado que se contradicen juntas | plata o permisos mal | revisión de cada cruce y pruebas del conjunto |
| `test` sin despliegue automático | el código queda en la rama y no en el servidor | la guía `DESPLIEGUE.md`; el servidor lo mueve el dueño |
