# Plan — Dec6: endurecimiento, filas abiertas

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec3-endurecimiento-2`, `2026-12-09-dec4-endurecimiento`
- Rama: `claude/dec6-endurecimiento-20261210` (desde `origin/pablo/tren-20261209`)
- Resultado observable: la devolución del fondo de garantía acredita la billetera de cada participante (cierra `2026-12-08-mayor-otras-operaciones` H1.S2.M4, D24) y quedan clasificadas con evidencia las demás filas abiertas de los seis planes.
- Kill-test: un `garantia.fondo_devuelto` consumido deja `SALDO_USUARIOS` (mayor) distinto de la suma de lo acreditado a las billeteras de los beneficiarios.

## Alcance
- IN: `servicios/garantia` (CU29), `servicios/nucleo-financiero` (consumidor del evento), contrato del evento, este directorio, y notas de estado en los planes de origen.
- OUT: H15.S1.*, H16.S1.M3/M4 (externas); iPhone real (H3.S1.M2 deep-link); ticket a GitHub Support (H1.S3.M5, lo ejecuta Pablo, D20); acciones sobre TEST/producción; merge/push a dev/test/main.
- Estado real de las filas de origen (extraído por columna Estado, no por texto): abiertas = H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1/M4/M5, H16.S1.M2, H17.S7.M3 (plan 2026-10-08); H1.S3.M5, H6.S1.M10 (kong); H3.S1.M2 (deep-link); H1.S2.M4 (mayor). H4.S5.M1–M3 de kong ya están HECHO (REV-I PASS, PR #575).
- Ambigüedades registradas (supuesto tomado → a confirmar con Pablo):
  - A1. Si `grupos` no responde el titular de algún beneficiario al devolver el fondo → **falla cerrado**: la devolución entera no se ejecuta y se reintenta (nada se acredita a medias). Supuesto a confirmar con Pablo.
  - A2. La billetera se acredita con una transacción `DEVOLUCION` por beneficiario, igual que el reembolso (D22), una vez por evento y beneficiario.

## H1 — Fondo de garantía llega a cada billetera (mayor H1.S2.M4)
**CA:** Dado un fondo cerrado con dos aportantes, cuando se devuelve, entonces el evento lleva usuario y monto por beneficiario, el mayor asienta una vez y cada billetera recibe su parte una sola vez; si falta el titular de alguno no se devuelve nada.
**DoD:** tests de `garantia` y `nucleo-financiero` en verde con salida pegada; esquema del evento actualizado; gates a mano.
**Estado:** HECHO (peldaño TESTED; la fila de origen del mayor sigue A MEDIAS por los tipos de movimiento sin emisor)

### H1.S1 — Emisor (garantia)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | CU29 resuelve el usuario de cada beneficiario con `TitularDelParticipante` (doble 3 niveles) y lo agrega al evento (`devoluciones`) | Correcto: 2 beneficiarios con usuario; límite: fondo en cero sin evento; inválido: titular ausente → no se devuelve | `./gradlew :servicios:garantia:integrationTest --tests '*CU29*'` → PASS | HECHO · 24/24 en `evidencia/H1.S1.M1-garantia-integracion.txt`; contra un DOBLE de `grupos` (el adaptador real ya tiene su pacto `garantia-grupos-titular-del-participante`, 10/10) |

### H1.S2 — Consumidor (nucleo-financiero)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | El consumidor acredita cada billetera (transacción `DEVOLUCION`, idempotente) y el mayor cuadra con la suma | Mismo evento dos veces → 1 efecto; suma billeteras = asiento | `integrationTest --tests '*CUConsumoDeDevolucionDelFondoTest'` → PASS (Docker) | HECHO · 3+3+3/3 en `evidencia/H1.S2.M1-nucleo.txt` (libro A=130.00 B=80.00, fondo −200.00, 3 entregas → 2 transacciones) |

## H2 — Intermitente e2e `invitacion.e2e.ts:71` (kong H6.S1.M10)
**CA:** Dada la captura que falla a veces, cuando se reproduce o se acota con evidencia, entonces hay causa demostrada o se declara no reproducible con la corrida.
**DoD:** corrida local serial con salida pegada.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reproducir en local N corridas del e2e | Causa demostrada o N/N verde declarado | salida en `evidencia/` | HECHO (N/N verde declarado, causa NO demostrada) · 2026-12-10 (dec9-lote2): 150/150 verdes bajo estrés (8 bucles de CPU sobre 4 núcleos, 1 worker, build SSR local), `evidencia/h2-s1-m1-estres-150.txt` en `docs/trabajo/2026-12-10-dec9-lote2/evidencia/`; el síntoma (`Page.captureScreenshot` bajo carga del runner) no se reproduce; la config ya conserva trace en fallo (80.3.8), así que la próxima ocurrencia en CI deja evidencia. Historial previo: Qué anda: revisé los fallos de CI posteriores (`gh api`): ninguno es este síntoma (run 48440565610 falla en `playwright install`, apt del runner). Qué no anda: sin trace nuevo no hay causa; las 4 sesiones previas dieron 0/360 en local. Qué falta: un trace de CI con el síntoma. Dónde quedó: sin cambios de código · **2026-12-10 (dec8-lote9):** 2026-12-10: revisados los 6 fallos de CI de hoy (`gh api actions/runs/*/jobs`): ninguno es `invitacion.e2e.ts:71` (f2 test:front x4, 6i narrativas, 14 integrationTest, release-ios deep link). Sin trace con el sintoma no hay causa; sigue sin reproducirse en local |

## H3 — Filas que exigen stack completo (H3.S1.M4, H12.S1.M2/M4, H14.S1.M1/M4/M5, H16.S1.M2)
**CA:** Dado el arnés H14 obsoleto (ADR-056), cuando se acota qué parte es ejecutable aquí, entonces cada fila queda con su veredicto y lo que falta, sin presentar un doble como real.
**DoD:** veredicto por fila en REPORTE.
**Estado:** HECHO (las filas de origen siguen A MEDIAS)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Medir qué del arnés `despliegue/ensayos/integracion` se puede reescribir al modelo vigente en este contenedor | Veredicto con evidencia | `evidencia/H3-arnes.md` | HECHO · veredicto por fila; ninguna fila de origen se cierra (el arnés describe el respaldo empresarial retirado por ADR-055 E7) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle/Testcontainers lentos o sin red | Sin integración | Declarar BLOQUEADO con la salida |
| Proxy CA rompe builds Docker | Sin stack completo | H3 se cierra con veredicto honesto |

## H4 — Pausa del piloto frena la activación (H16.S1.M2; trabajo hallado en el camino, agregado al plan)
**CA:** Dado `PILOTO_MAX_GRUPOS=0`, cuando se inicia un grupo ya conformado, entonces responde AP-CU20-09 sin escribir nada, un reintento de un inicio ya hecho devuelve lo mismo, y al reanudar el grupo se inicia.
**DoD:** `./gradlew :servicios:grupos:integrationTest --tests '*CU69*' --tests '*CU20LimiteDelPilotoTest' --tests '*CU137*'` en verde.
**Estado:** HECHO (supuesto A3: la pausa también frena CU-69, a confirmar con Pablo)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | `CU69IniciarGrupo` consulta la pausa y responde AP-CU20-09 | 3 niveles: rechaza en pausa / reintento no se toca / autorización va primero | `evidencia/H4.S1.M1-pausa-activacion.txt` | HECHO · 28 suites CU69/CU137/CU20 en verde |

## H5 — Gates y PR
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Gates a mano, merge de `origin/dev` y PR a dev | testBarrido, verificar_criterios, verificar_matriz_negativa, spotless, catalogo_de_datos y generadores sin diff | `evidencia/H5-gates.txt` | HECHO · ver archivo |
