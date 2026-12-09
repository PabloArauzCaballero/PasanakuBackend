> **AVANCE: 5 / 8 — 62,5 %.** (HECHO 5: H5.S4.M5, H5.S5.M1, H7.S1.M3, H7.S2.M1, H4.S4.M1 · A MEDIAS 3: H6.S8.M1, H4.S3.M3, H7.S2.M4). Cada microtarea de este trabajo es una fila de los planes de origen; `plan_status.py` de esos planes: campaña 88/117, recarga 23/55.

# Reporte — dec3: cierre de filas de campaña y recarga simulada

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-campania-recarga-20261209`
- Peldaño de evidencia: backend `TESTED` (integrationTest/webTest con Testcontainers) y `VERIFIED` en stack local para H7.S1.M3, H7.S2.M1 y la recarga (sin gateway Kong real); frontend `VERIFIED` con capturas de la cola en 2 viewports × 2 temas (la tableta no se capturó).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H5.S4.M5 (D12/D25 no la tocan) | CU-63/CU-64 con PostgreSQL real | `./gradlew :servicios:grupos:integrationTest --tests '*CU63Test' '*CU64Test' '*CU64HeredaElTurnoTest' '*CU64AcuerdoDelTitularTest'` | PASS 31/0 · `evidencia/h1m1-cu63-cu64.txt` |
| H5.S5.M1 | B17 (D2), B18 (permiso + endpoint ya en dev, D6), B19 (etiqueta con espacio) | `:servicios:grupos:webTest --tests '*GruposBandejaWebTest' '*GruposDeBackofficeWebTest'` + captura | PASS 19/0 · `h1m2-*`, `h7s2m1-cola-*.png` |
| H7.S1.M3 | La cuenta aprobada entra | `python3 h7_flujo_aprobada.py` | PASS: `ACTIVO/BASICO`, login 200, sesión usable, credencial mala 422 · `h7s1m3-salida.txt` |
| H7.S2.M1 | Cola «Por decidir» con expedientes reales | `node capturas_backoffice.cjs` | 4 capturas miradas · `h7s2m1-*` |
| H4.S4.M1 | Recorrido de recarga sin fallos | `yarn exec postman collection run postman/recorrido.postman_collection.json …` | 5 req, 6 aserciones, 0 fallos · `h2m2-postman.txt` |

Las filas «EN TEST/EN VIVO» (H7.S1.M3, H7.S2.M1, H4.S4.M1) quedaron «verificado en stack local; el recorrido en TEST lo hace el orquestador desde la Mac».

## A medias
### H6.S8.M1 — campaña completa
- Qué anda: reconstrucción de JAR, base nueva, `campania_todo.py` corrido entero; 0 respuestas 5xx; matriz en `evidencia/h1m3-matriz.md`.
- Qué no anda: los guiones `h2_*`/`h3_*` son de antes de D25 (organizador), D28 (`cobrarAporte` 410) y de los operadores con TOTP: 4xx por TEST_BUG.
- Qué falta exactamente: actualizar esos guiones al contrato vigente y repetir la corrida.
- Dónde quedó: solo evidencia; rama compila.
### H4.S3.M3 — nueve escenarios
- Qué anda: 10/0 en `CU10SimulacionEscenariosTest` (8 de 9 escenarios, banco como doble programable, regla 65).
- Qué no anda: EXCEDE_SALDO_MAXIMO: el pago que pasa el tope no se acredita y la orden queda PENDIENTE sin discrepancia.
- Qué falta exactamente: decisión de negocio (DECISION_REQUIRED a Pablo/Justin): ¿se acredita hasta el tope o se rechaza? Recomendado: no acreditar, registrar discrepancia `EXCEDE_SALDO_MAXIMO` y ofrecer CU-02. Luego: tipo nuevo en el modelo, DDL regenerado, rama en `RecargasConProveedor.pendiente`, deriva verificada.
- Dónde quedó: sin cambios de código.
### H7.S2.M4 — recarga con capturas de la app
- Qué anda (91.6): pedir 201 con QR; solicitud idempotente (mismo id); pago de prueba 200/200/200 con una sola transacción; saldo 625,00 → 650,00 una sola vez; asiento `1.1.01 D 25,00 / 2.1.01 H 25,00` cuadrado (`h7-local-recarga.txt`); reversa: CU14 integrationTest 99/0 (`h7-local-reversa.txt`).
- Qué no anda: no hay capturas de la app Flutter (sin SDK de Flutter en este entorno).
- Qué falta exactamente: el mismo recorrido desde la app con capturas (orquestador).
- Redondeo: importes de 2 decimales sin división; no hay residuo.

## Pendiente
Ninguno fuera de las 3 filas anteriores.

## Evidencia
Carpeta `evidencia/`: `aplicar-sql.txt`, `h1m1-*`, `h1m2-*`, `h1m3-*`, `h2m1-escenarios.txt`, `h2m2-postman.txt`, `h7s1m3-salida.txt`, `h7s2m1-*` (png + texto), `h7-local-recarga.txt`, `h7-local-reversa.txt`; scripts: `proxy_local.py`, `lanzar_extra.py`, `h7_flujo_aprobada.py`, `h7_recarga_local.py`, `capturas_backoffice.cjs`.

- Artifact de capturas: ninguno publicado. Las 4 capturas de la cola (`h7s2m1-cola-{escritorio,movil}-{light,dark}.png`) no se versionan (regla 95.7.1) y quedaron solo en el contenedor de la sesión, que es efimero; hay que regenerarlas con `node capturas_backoffice.cjs` (stack local) para adjuntarlas al PR.

## No cubierto
- Kong/gateway real (se usó `proxy_local.py`); solo 10 de 17 servicios; MinIO de otra distribución (`bitnamilegacy`).
- Captura en tableta; B18 sin captura (cubierto por webTest y la base).
- Deriva de esquema: no se tocó el esquema ni el modelo. Gates de CI completos no corridos a mano salvo los indicados abajo.

## Desvíos del plan
- DoD de H4.S4.M1 decía `yarn newman`; el repo ya no trae newman: se usó `postman collection run` (postman-cli).
- Se corrigió `scripts/generar_postman.py` (cuenta sintética, `tokenAcceso`, cuerpo de recarga vigente) y se quitaron del recorrido los pasos de grupo y sorteo: ya fallaban con el contrato vigente (alta con OTP, grupo sin organizador por D25). Justificado por escrito (regla 80.5.5); cobertura vigente en las pruebas de grupos.
- Colecciones y entornos de `postman/` regenerados.

## Riesgos residuales y deuda
- Los guiones de la campaña siguen viejos (H6.S8.M1). La recarga de las semillas de dev (la del seed) no tiene asiento; las recargas nuevas sí.

## Decisiones y ambigüedades
- EXCEDE_SALDO_MAXIMO: acreditar parcial o rechazar (CU-10 deja las dos). Confirmar con Pablo/Justin.
- Se dejó sin commitear una modificación local ajena de `gradlew.bat` (copia en el scratchpad).
