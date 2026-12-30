# Plan — Unir el cribado de personas contra listas, apagado

- Fecha: 2026-12-28 · Repo: pasanakubackend · Rama: claude/f1-cierre-dinero-20261227, sobre claude/f1-ensayo-septima-20261227
- Origen del código: claude/e18-cribado-personas-20261225 (hasta 2db18f79d6). Se trae y se adapta; no se rehace.
- Resultado observable: el código del cribado está unido, compila, sus pruebas pasan y en un ambiente sin configurar nada no frena ni cambia nada.
- Kill-test: con la configuración por defecto, una salida de dinero de una persona con coincidencia se comporta distinto que hoy.

## Alcance
- IN: unir la rama por etapas, resolver conflictos, regenerar derivados, renumerar reglas y códigos que chocan, correr las pruebas.
- OUT: encender nada; reglas de negocio nuevas; PR; dev, test, main.
- Condición: el freno nunca se enciende sin el aviso de que no corre el plazo de pago (49cfa68de2).
- Ambigüedad: R-UIF-22 y R-UIF-24 también están usados en ramas sin unir; 23 pasa a 27, 25 a 28 y 22 a 29 (choca con #1222); 24 y 26 quedan.

## H1 — Cribado unido y apagado
**CA:** Dado un ambiente sin configuración nueva · cuando corre el sistema · entonces todo se comporta como antes.
**DoD:** suites de los servicios tocados, testBarrido y verificar_*.py en verde.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Unión por etapas
**CA:** cada etapa deja un SHA que compila. **DoD:** compileJava de los servicios tocados con código 0.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Etapa base: hasta 68cf945347 | unida y compila | ./gradlew compileJava → 0 | HECHO |
| H1.S1.M2 | Etapa freno: hasta 98b038c395 (incluye 49cfa68de2) | unida y compila | ./gradlew compileJava → 0 | HECHO |
| H1.S1.M3 | Etapa encendido, bandeja y resto: hasta 2db18f79d6 | unida y compila | ./gradlew compileJava → 0 | HECHO |
| H1.S1.M4 | Renumerar R-UIF-23 y R-UIF-25 | sin choque de ids | git grep | HECHO |

### H1.S2 — Verificación
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Derivados regenerados | sin deriva | verificar_*.py → 0 | HECHO |
| H1.S2.M2 | Pruebas de los servicios tocados | en verde | test, integrationTest, webTest, contractTest, testBarrido | HECHO (2026-12-30, plata-hecha): `test`, `integrationTest`, `webTest`, `contractTest` y `testBarrido` de los servicios: 0 fallas (`*Cribado*` 133). `servicios/cumplimiento/src/test/java/bo/aportaya/cumplimiento/cribados/CU143ResolverCribadoTest.java:24`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M3 | Base de la séptima con datos se actualiza dos veces | sin pérdida | aplicar.sql y sembrar.sql | HECHO |
| H1.S2.M4 | Comprobar que apagado no cambia nada | kill-test no se cumple | prueba dirigida | HECHO |
| H1.S2.M5 | La cuota con saldo depende solo de cumplimiento (choque con #1216) | identidad en no: paga la cuota y no saca; plazo solo por cumplimiento | SalidasPorOrigenRepositorioTest, PlazosDePersonasRepositorioTest | HECHO |

