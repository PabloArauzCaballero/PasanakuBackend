# Plan — Cuarta corrida del tramo 2 de TEST: dinero

- Fecha: 2026-12-25 · Servicios: `nucleo-financiero`, `grupos`, `aportes`, `cumplimiento` · Predecesor: tramo 2B (#1075)
- Resultado observable: siete cambios ya hechos por separado entran juntos a `dev`, con un solo control completo.
- Kill-test: un servicio no compila, una base que ya existe no se actualiza, o dos cambios usan el mismo código para decir cosas distintas.

## Alcance
- IN: un merge por cada uno: #1153, #1081, #1057, #1033, #1159, #1160 y la base del 2B. Lo que haya que resolver para que convivan.
- OUT: código nuevo. Lo que se encuentre va a su PR.
- Ambigüedades: ninguna.

## Lo que se resolvió a mano
| Dónde | Qué quedó |
|---|---|
| No se sabe a quién va una transferencia | #1057 (422) y #1153 (503) lo decían distinto. Queda el 503 AP-CU12-19: se repite con la misma clave. AP-CU12-21 es «el destino sos vos» |
| `nucleo-financiero` | Contrato 3.23.0 con las notas de todos |
| `prueba_humo.sql` | 76 tablas selladas: 73, la de #1159 y las dos del 2B |
| Cifras de los documentos | Las del verificador: 407 tablas, 256 restricciones, 147 casos |

## H1 — Los siete juntos
**CA:** Dado los siete cambios unidos, cuando se levanta sobre una base nueva o una que ya existe, entonces todo compila y ninguna prueba falla. **DoD:** los de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — La unión
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Compila | Todo el repo, con sus pruebas | `./gradlew compileJava compileTestJava` | HECHO |
| H1.S1.M2 | Base | Nueva y sobre las de `dev` y `test`; humo; semillas dos veces | Los pasos del CI, en local | HECHO |
| H1.S1.M3 | Front | Clientes y simulado al día; 0 fallas | `generateOpenApiClients`, `test:front` | HECHO |
| H1.S1.M4 | Servicios | 0 fallas | `nucleo-financiero`, `grupos`, `aportes`, `cumplimiento`, `auditoria`, `testBarrido` | HECHO (2026-12-30, plata-hecha): `nucleo-financiero`, `grupos`, `aportes`, `cumplimiento`, `auditoria` y `testBarrido`: 0 fallas. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M5 | App | Compila | `flutter analyze` (E4) | HECHO (2026-12-30, plata-hecha): `flutter analyze` en `apps/movil`: No issues found. `apps/movil/scripts/test_front.sh:1`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M6 | CI | Todos los controles en verde | El CI del PR | HECHO (2026-12-30, plata-hecha): PR #1162 fusionado, `9ab76f4d8c` en `dev` (ancestro de `origin/dev`, comprobado con git). PR #1162, CI 23 en verde y 2 salteados. |
