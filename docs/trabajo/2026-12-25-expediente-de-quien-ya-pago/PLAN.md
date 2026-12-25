# Plan — No abrir un expediente por mora a quien ya pagó

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h7` · Predecesor: #1002 (parte de su punta 43a7399c2)
- Resultado observable: a quien ya pagó su cuota no se le abre un expediente, aunque el aviso de mora llegue tarde.
- Kill-test: procesar un `cuota_en_mora` de una cuota ya pagada; hoy abre el expediente igual.

## Alcance
- IN: `servicios/garantia` (`ExpedientePorCuotaEnMora`, `AperturaAutomaticaDelExpediente`, la cuenta de reincidencias) y el pacto.
- OUT: `application.yml` (lo toca E12), `aportes`, la declaración manual (ya le pregunta al dueño).

## Hechos (con ruta)
| Hecho | Dónde |
|---|---|
| El expediente se abre con lo que dice el evento, sin mirar la deuda de hoy | `ExpedientePorCuotaEnMora.procesar` |
| Ya existe la pregunta a `aportes` por saldo y días de mora | `ObligacionesEnMora`, `ObligacionesEnMoraPorHttp` |
| Un expediente `ANULADO_POR_ERROR` ya cuenta a favor de la persona | `ResolucionDelAtraso` |
| La reincidencia cuenta todos los expedientes, también los anulados | `ExpedienteRepositorio.expedientesPreviosDe` |

## Decisiones
| Decisión | Por qué |
|---|---|
| Está en mora solo si `aportes` dice saldo mayor que cero **y** días de mora mayores que cero | Nunca suponer mora |
| Se vuelve a preguntar después de abrir, y no dentro de la transacción | Una llamada remota no va dentro de una transacción (regla 96.3.4) |
| La segunda pregunta queda marcada como pendiente al abrir, y se hace una sola vez | Si algo se corta, se retoma. Y un evento viejo releído no anula el expediente de quien pagó tarde |

## H1 — El expediente solo se abre con deuda de verdad
**CA:** Dado un aviso de mora, cuando la cuota ya no se debe, entonces no hay expediente vigente ni efecto en la reputación.
**DoD:** pruebas con PostgreSQL y rol real que fallan sin el arreglo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pagada antes | No abre, deja constancia | `CU25ExpedienteDeQuienYaPagoTest` | HECHO |
| H1.S1.M2 | Pagada en el medio | Se anula solo, sin reincidencia | ídem | HECHO |
| H1.S1.M3 | Dueño caído, antes o después de abrir | Reintenta; no supone mora | ídem | HECHO |
| H1.S1.M4 | Evento repetido y evento viejo | No anula ni abre otra vez | ídem | HECHO |
| H1.S1.M5 | Suite, guardias, reporte y PR | Todo en verde | suite | HECHO |

SIMULACION-65: el dueño (`aportes`) se simula por su puerto en los tres niveles: `aceptado` (con deuda), `limite` (saldo cero, días cero, pago en el medio) e `invalido` (sin respuesta, obligación inexistente o de otra persona).
