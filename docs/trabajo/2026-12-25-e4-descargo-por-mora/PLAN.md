# Plan — Defenderse de un expediente por mora, desde la app (E4, condición 66)

- Fecha: 2026-12-25 · Repo: PasanakuBackend, rama `claude/e4-app-marketplace-20261225-h4` desde `dev` 82d310dad · Predecesor: `2026-12-25-e4-app-marketplace`
- Resultado observable: quien tiene un expediente por mora lo ve en la app con su fecha límite, cuenta qué pasó, lee la respuesta y pide otra revisión.
- Kill-test: con un expediente abierto de verdad, entrar a la app y no encontrar cómo responder.

## Hallazgos (leídos en `dev`, sin ejecutar)
- `GET /incumplimientos` y `/{expedienteId}` exigen `INCUMPLIMIENTO_RESOLVER` (`IncumplimientosController.java`): **la persona no puede leer su expediente**. La política de fila sí le deja leer lo suyo (`restricciones.sql`, R-GAR-16).
- `garantia.incumplimiento_declarado` lleva la fecha límite, pero notificaciones no escucha ningún tema de garantia: **no sale aviso y el plazo corre** (5 días, `plazo-de-descargo`).
- `presentarDescargo` y `apelarDescargo` ya son de `PARTICIPANTE` y repetirlos devuelve el que existe. No piden clave de idempotencia.
- La evidencia del descargo es `evidenciasJson`, referencias en texto: no hay cómo subir un archivo.
- La cuenta suspendida entra con alcance restringido y solo llega a rutas con `@PermitidoEnRestriccion` (E17). garantia no tiene ninguna.
- Cuándo está firme lo deduce `Firmeza`: con un descargo o una apelación sin resolver no se restringe.

## Alcance
- IN: `apps/movil/lib/pantallas/pasanaku/expediente/`, su acceso desde «mi estado», las rutas y sus pruebas.
- OUT: resolver descargos (backoffice), subir archivos, el aviso (E12), abrir expedientes.
- Pendiente de autorización: la lectura propia y la apertura a cuentas suspendidas en `servicios/garantia`.
- Ambigüedades:
  - ¿Quién programa la lectura en garantia? Supuesto: lo decide la orquestadora; mientras, doble del contrato propuesto (regla 65).
  - El contrato no pone tope al texto del descargo. Supuesto: 2000, el mismo de la apelación. A confirmar con quien lleve garantia.

## Contrato propuesto (garantia, solo agrega)
```yaml
GET /incumplimientos/mios?pagina&limite → {items: [MiExpediente], pagina, limite, total}   # del más nuevo al más viejo
GET /incumplimientos/mios/{expedienteId} → MiExpediente                                    # ajeno o inexistente: 404 AP-CU25-02
MiExpediente:
  expedienteId, codigoExpediente, tipo, montoInvolucrado {monto, moneda}, notificadoEn
  obligacionId: uuid | null
  situacion: [EN_PLAZO_DE_DESCARGO, DESCARGO_SIN_RESOLVER, EN_PLAZO_DE_APELACION, EN_APELACION, TERMINADO, FIRME]
  descargoHasta: date-time
  apelarHasta: date-time | null
  evidencias: [{tipo, descripcion, fechaHora}]          # sin URL ni hash
  descargo: {argumento, estado, presentadoEn, resolucion, resueltoEn} | null
  apelacion: {argumento, estado, presentadaEn, resolverAntesDe, resolucion, resueltaEn} | null
```

## H1 — La persona se defiende desde la app
**CA:** Dado alguien con un expediente abierto, cuando entra a «mi estado», entonces llega a su caso, ve hasta cuándo puede responder, responde y ve en qué quedó.
**DoD:** pruebas de las pantallas, gates de la app, capturas miradas y recorrido contra el servidor real.
**Estado:** EN CURSO

### H1.S1 — Ver el caso
**CA:** monto, motivo, estado y fecha límite, en los cuatro estados. **DoD:** `flutter test test/pasanaku/expediente_test.dart`
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lectura del contrato, tolerante a lo desconocido | Una situación nueva no rompe ni promete nada | `flutter test test/pasanaku/expediente_test.dart` | TODO |
| H1.S1.M2 | Lista «Tus casos» con sus cuatro estados | Vacía dice que está todo bien; con error se reintenta | ídem | TODO |
| H1.S1.M3 | El caso, por situación | Cada una de las seis dice qué pasa y qué sigue | ídem | TODO |
| H1.S1.M4 | Acceso desde «mi estado» | Con un caso abierto aparece arriba, con la fecha | ídem | TODO |

### H1.S2 — Responder
**CA:** se manda una vez y no se pierde lo escrito. **DoD:** ídem
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contar qué pasó, con número de comprobante opcional | Viaja lo escrito; un corte lo conserva, también al salir y volver | ídem | TODO |
| H1.S2.M2 | Pedir otra revisión | Solo dentro del plazo | ídem | TODO |
| H1.S2.M3 | Fuera de plazo, ya presentado y ajeno | Cada rechazo lo explica y vuelve a mirar el caso | ídem | TODO |

### H1.S3 — Cierre
**CA:** probado de punta a punta. **DoD:** evidencia y REPORTE
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Mirarla en tres anchos, dos temas y 320 px con letra al doble | Sin desbordes; la fecha límite a la vista | capturas | TODO |
| H1.S3.M2 | La lectura propia y la cuenta suspendida en garantia | Otra persona recibe 404; suspendida entra a las tres rutas y a ninguna más | pruebas de garantia con el rol real | TODO |
| H1.S3.M3 | Recorrido con un expediente real | Abrir, responder, rechazar, apelar | salida en `evidencia/` | TODO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin la lectura del servidor la pantalla muestra error | Nadie puede defenderse | No se publica sin H1.S3.M2 |
| Sin aviso, la persona no entra a tiempo | Queda firme sin saberlo | Pedido a E12; el acceso en «mi estado» lo muestra al entrar |
