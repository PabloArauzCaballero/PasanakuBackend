> **AVANCE: 7 / 9 — 77,8 %.** Falta el CI de la punta nueva; el de la anterior tuvo un rojo, ya corregido.

# Reporte — Corrida 5: cuatro cambios en un solo PR

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h12`, sobre `7f2521afc6`
- Peldaño de evidencia: **TESTED**. Corrieron las suites de los 17 servicios y la etapa entera de frontend del CI. Sobre la punta nueva falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un merge por cada cambio, con un solo conflicto resuelto | `git log --merges` | PASS, [`union.txt`](./evidencia/union.txt) |
| H1.S1.M2 | Regenerado sin deriva | generadores y 8 verificadores | PASS, [`union.txt`](./evidencia/union.txt) |
| H1.S1.M5 | Sumadas la corrida 4 y #1161 | verificadores | PASS; solo chocaron cifras en documentos (ahora 257 restricciones) |
| H1.S1.M8 | Sumados los registros de nginx de D1, sin la consulta de la dirección (condición 191) | verificadores | PASS, [`antes-del-ci.txt`](./evidencia/antes-del-ci.txt) |
| H1.S1.M4 | Frontend entero | CI sobre `8c647da7f`: lint, pruebas, builds y E2E 1 a 3 | PASS, [`suites.txt`](./evidencia/suites.txt) |
| H1.S1.M7 | El diálogo dice qué período y grupo es | `playwright test e2e/entregas-detenidas` | PASS, 7 de 7; miré el de pedir en 390 y 1440 px |
| H1.S1.M9 | Sumados el turno de cálculo, #1171 y `dev` con #1165 | suites de identidad, grupos, conversaciones, entregas y plataforma | PASS; árbol `4d12b4c2a3`, igual al de F1 |

## A medias
### H1.S1.M3 — Backend entero
- Qué anda: 9.540 pruebas de los 17 servicios, una sola falla.
- Qué no anda: `CU153DosReplicasTest` (conversaciones) no recibió un evento en 20 s con la máquina cargada. Sola pasa 3 de 3, y también con la suite del servicio. La corrida 5 no toca ese servicio; F1 indica que la causa son eventos ajenos en la base de pruebas y que el arreglo de E5 (`60e19e775`) va en otra corrida.
- Qué falta exactamente: el CI de la punta nueva. La cobertura de dos módulos de plataforma no se midió bien acá, porque no corrí sus pruebas de integración.
- Dónde quedó: en la rama; compila.

### H1.S1.M6 — CI del PR
- Qué anda: sobre `8c647da7f`, todo verde menos un trabajo.
- Qué no anda: «Los cinco corredores» falló por `TurnosDeCalculoTest`: el código rechazaba con un turno libre (viene de #1143). Corregido en `9449f6a76`.
- Qué falta exactamente: la corrida sobre la punta nueva.
- Dónde quedó: subida con turno de F1.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna | | |

## Evidencia
- [`evidencia/suites.txt`](./evidencia/suites.txt): servicios, CI y E2E.
- [`evidencia/antes-del-ci.txt`](./evidencia/antes-del-ci.txt).
- [`evidencia/union.txt`](./evidencia/union.txt). Capturas: ninguna propia; cada PR trae las suyas.

## No cubierto
- TEST. El recorrido con los servicios reales juntos lo hizo R3 para la 181, no para el resto.

## Desvíos del plan
Se sumaron arreglos y `dev` después del primer CI (H1.S1.M9), a pedido de F1.

## Riesgos residuales
- La 183 cambia 422 por 503 ante un error de otro servicio: puede romper una prueba que esperaba el 422.

## Decisiones y ambigüedades
- Lo de E3 entra solo si trae su propio PR y permiso (F1).
