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
**Estado:** TODO

### H1.S1 — Emisor (garantia)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | CU29 resuelve el usuario de cada beneficiario con `TitularDelParticipante` (doble 3 niveles) y lo agrega al evento (`devoluciones`) | Correcto: 2 beneficiarios con usuario; límite: fondo en cero sin evento; inválido: titular ausente → no se devuelve | `./gradlew :servicios:garantia:test --tests '*CU29*'` → PASS | TODO |

### H1.S2 — Consumidor (nucleo-financiero)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | El consumidor acredita cada billetera (transacción `DEVOLUCION`, idempotente) y el mayor cuadra con la suma | Mismo evento dos veces → 1 efecto; suma billeteras = asiento | `integrationTest --tests '*CU24FondoDevueltoEventosTest'` → PASS (Docker) | TODO |

## H2 — Intermitente e2e `invitacion.e2e.ts:71` (kong H6.S1.M10)
**CA:** Dada la captura que falla a veces, cuando se reproduce o se acota con evidencia, entonces hay causa demostrada o se declara no reproducible con la corrida.
**DoD:** corrida local serial con salida pegada.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reproducir en local N corridas del e2e | Causa demostrada o N/N verde declarado | salida en `evidencia/` | TODO |

## H3 — Filas que exigen stack completo (H3.S1.M4, H12.S1.M2/M4, H14.S1.M1/M4/M5, H16.S1.M2)
**CA:** Dado el arnés H14 obsoleto (ADR-056), cuando se acota qué parte es ejecutable aquí, entonces cada fila queda con su veredicto y lo que falta, sin presentar un doble como real.
**DoD:** veredicto por fila en REPORTE.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Medir qué del arnés `despliegue/ensayos/integracion` se puede reescribir al modelo vigente en este contenedor | Veredicto con evidencia | `evidencia/H3-arnes.md` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Gradle/Testcontainers lentos o sin red | Sin integración | Declarar BLOQUEADO con la salida |
| Proxy CA rompe builds Docker | Sin stack completo | H3 se cierra con veredicto honesto |
