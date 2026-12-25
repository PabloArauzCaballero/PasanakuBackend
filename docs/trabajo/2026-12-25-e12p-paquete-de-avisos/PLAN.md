# Plan — Paquete de avisos: push por hecho, avisos de dinero, correo comprobado y tope de correo

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: #978, #1070, #1083 y la rama `-h12`
- Resultado observable: los cuatro trabajos ya revisados entran a `dev` juntos y andan juntos
- Kill-test: uno de los commits revisados no está en la punta, o un servicio que tocan falla

## Alcance
- IN: unir `9dba9bd29` (#978), `8eae52ca3` (-h12), `8730d28ad` (#1070) y `1ac1e1d90` (#1083) sobre `dev` `9046448f5`; regenerar lo generado
- OUT: cambios de comportamiento nuevos
- Ambigüedades registradas: ninguna

## H1 — Unión
**CA:** todo lo revisado está y pasa. **DoD:** la tabla. **Estado:** HECHO
### H1.S1 — Unir y probar
**CA:** nada se pierde al unir. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Los cuatro commits enteros | son antecesores de la punta | `git merge-base --is-ancestor` por cada uno → 0 | HECHO |
| H1.S1.M2 | Generados al día | no cambia nada al regenerar | `bash scripts/regenerar.sh` → «Todo al día» | HECHO |
| H1.S1.M3 | Esquema dos veces, desde `dev` y desde `test` | la segunda vez no cambia nada | aplicar `sql/` y comparar → diferencia 0 | HECHO |
| H1.S1.M4 | Suites completas de los servicios tocados | cero fallos | `./gradlew :servicios:<s>:{test,webTest,contractTest,testBarrido,integrationTest,bootJar}` → rc 0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cargar `CONTACTO_LLAVES` antes de desplegar esto | el correo pasa el tope de Gmail | el orden está en el PR y en la guía |
