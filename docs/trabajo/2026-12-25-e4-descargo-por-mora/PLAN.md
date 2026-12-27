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
- Autorizado por la orquestadora: lectura propia, apertura a cuentas suspendidas, constancia del aviso y plazos hábiles en `servicios/garantia`.
- Ambigüedades:
  - ¿Quién programa la lectura en garantia? Supuesto: lo decide la orquestadora; mientras, doble del contrato propuesto (regla 65).
  - ¿Puede ver y pagar su cuota una cuenta suspendida? Supuesto provisorio de la orquestadora: no, y mientras tanto su plazo se frena. Lo decide el usuario; si puede, se quita una condición de `fn_gar_frenos`.
  - ¿Qué pasa con lo que ya estaba firme antes del bloqueo? Supuesto: sigue firme, porque tuvo su plazo entero. R5 está de acuerdo.
  - El contrato no pone tope al texto del descargo. Supuesto: 2000, el mismo de la apelación. A confirmar con quien lleve garantia.

## Contrato propuesto (el vigente es `garantia.yaml` 5.1.0: `abiertoEn` y las dos fechas pueden faltar)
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
**Estado:** HECHO, falta la segunda vuelta de revisión

### H1.S1 — Ver el caso
**CA:** monto, motivo, estado y fecha límite, en los cuatro estados. **DoD:** `flutter test test/pasanaku/expediente_test.dart`
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lectura del contrato, tolerante a lo desconocido | Una situación nueva no rompe ni promete nada | `flutter test test/pasanaku/expediente_test.dart` | HECHO |
| H1.S1.M2 | Lista «Tus casos» con sus cuatro estados | Vacía dice que está todo bien; con error se reintenta | ídem | HECHO |
| H1.S1.M3 | El caso, por situación | Cada una de las seis dice qué pasa y qué sigue | ídem | HECHO |
| H1.S1.M4 | Acceso desde «mi estado» | Con un caso abierto aparece arriba, con la fecha | ídem | HECHO |

### H1.S2 — Responder
**CA:** se manda una vez y no se pierde lo escrito. **DoD:** ídem
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contar qué pasó, con número de comprobante opcional | Viaja lo escrito; un corte lo conserva, también al salir y volver | ídem | HECHO |
| H1.S2.M2 | Pedir otra revisión | Solo dentro del plazo | ídem | HECHO |
| H1.S2.M3 | Fuera de plazo, ya presentado y ajeno | Cada rechazo lo explica y vuelve a mirar el caso | ídem | HECHO |

### H1.S3 — Cierre
**CA:** probado de punta a punta. **DoD:** evidencia y REPORTE
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Mirarla en tres anchos, dos temas y 320 px con letra al doble | Sin desbordes; la fecha límite a la vista | capturas | HECHO |
| H1.S3.M2 | La lectura propia y la cuenta suspendida en garantia | Otra persona recibe 404; suspendida entra a las tres rutas y a ninguna más | pruebas de garantia con el rol real | HECHO |
| H1.S3.M3 | Recorrido con un expediente real | Abrir, responder, rechazar, apelar | salida en `evidencia/` | HECHO |

## H2 — Nadie queda firme sin haberse enterado (garantia, R-GAR-21)
**CA:** Dado un expediente cuyo aviso no consta como guardado, cuando pasa cualquier tiempo, entonces no queda firme ni se restringe a la persona.
**DoD:** suites de garantia (`check integrationTest contractTest`), humo en base vacía y verificadores de la bóveda.
**Estado:** HECHO, falta la segunda vuelta de revisión

### H2.S1 — El plazo
**CA:** corre entero desde la constancia. **DoD:** `./gradlew :servicios:garantia:check :servicios:garantia:integrationTest :servicios:garantia:contractTest`
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Constancia del aviso, append-only y solo del sistema | Sin ella no queda firme en un año | `CU25ConstanciaDelAvisoTest` | HECHO |
| H2.S1.M2 | Cinco días hábiles, configurables | Vence a las 23:59:59 de La Paz del último día hábil | `PlazoDelExpedienteTest` | HECHO |
| H2.S1.M3 | Fechas imposibles (R5, P1-1) | Anterior al hecho o futura se rechaza, también en la base | `CU25FechaDelAvisoTest`, `InicioDelPlazoTest` | HECHO |
| H2.S1.M4 | Descargo contra restricción (R5, P1-2) | El que entró a tiempo gana, con las dos a la vez | `CU25DarleLaRazonTest` | HECHO |
| H2.S1.M5 | Darle la razón levanta la restricción (R5, P1-3) | Misma transacción, con motivo y evento | `CU25DarleLaRazonTest` | HECHO |

### H2.S2 — Los que ya estaban abiertos
**CA:** ninguno queda sin aviso ni se ejecuta solo. **DoD:** `CU25AvisarDeNuevoTest`
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Volver a avisar una vez por expediente | Dos corridas, una sola publicación más | `CU25AvisarDeNuevoTest` | HECHO |
| H2.S2.M2 | Lista de vencidos sin aviso y «Avisar de nuevo» (servidor) | Una vez por día, con quién lo pidió | ídem y `LecturaDeExpedienteWebTest` | HECHO |
| H2.S2.M3 | Botón «Avisar de nuevo» en el backoffice | Riesgos lo usa sin llamar a la API a mano | `expedientes-sin-aviso.spec.ts` y `expedientes-sin-aviso.e2e.ts` | HECHO |
| H2.S2.M4 | «Anular» con motivo y segunda persona | Cierra a favor de la persona | `CU25AnulacionTest`, `CU25AnulacionEnColasTest`, `AnulacionDeExpedienteWebTest`, `pantalla-de-anulacion.spec.ts` y su a11y, `scripts/verificar_*.py` | HECHO |
| H2.S2.M5 | Abrir el expediente propio en la app deja constancia (decisión de la orquestadora) | Una sola vez, aunque se abra dos veces a la vez; la lista no cuenta | `CU25MisExpedientesTest` | HECHO |
| H2.S2.M6 | «Expedientes sin aviso» desde el primer día hábil, con antigüedad y foco | Abierto el lunes, aparece al terminar el martes | `PrimerDiaSinAvisoTest`, `CU25AvisarDeNuevoTest`, E2E del backoffice | HECHO |
| H2.S2.M7 | Si constan el aviso y la app, vale la fecha más tardía (R5) | El descargo dentro de la fecha del aviso entra | `CU25MisExpedientesTest` | HECHO |
| H2.S2.M8 | Repetir el recorrido hasta que el caso salga de la lista | Con el aviso guardado, no aparece más | recorrido con servicios reales | HECHO |
| H2.S2.M9 | Confirmar la anulación pide segundo factor, atado al acto, el expediente y su importe | Sin firma, con firma de otra cosa o repetida en otro expediente: `AP-CU25-28` | `CU25AnulacionConSegundoFactorTest`, suites de garantia e identidad, `pantalla-de-anulacion.spec.ts` | HECHO |
| H2.S2.M10 | Proponer y confirmar dicen que anular no perdona la cuota | El texto se ve en los dos pasos | `pantalla-de-anulacion.spec.ts` | HECHO |

#### H2.S2.M4 — supuestos tomados (2026-12-27, R-GAR-32)

- Mismo servicio (`garantia`). Proponer y decidir exigen `INCUMPLIMIENTO_RESOLVER`; no hay permisos nuevos.
- Quien confirma no es quien propuso y ninguno es la persona del expediente, en el servicio y en la base. Rechazar lo hace una persona (quien propuso puede retirar).
- Proponer no publica ni cambia el estado. Confirmar manda el `propuestaId` visto; la propuesta no se edita.
- No se anula un expediente terminado ni, **a confirmar por el dueño**, uno por el que ya se movió dinero (cobertura no rechazada o deuda).
- Confirmar deja `ANULADO_POR_ERROR` (no reemplazable), revoca sanciones, levanta la restricción y publica `atraso_desestimado` con origen `ANULACION`, en una transacción.
- Desvío: el plan no se actualizó antes de escribir el código; se registra aquí al cerrar.

### H2.S4 — Con la cuenta bloqueada por seguridad el plazo se frena (R-GAR-22, P1 de R3)
**CA:** Dada una persona que no puede entrar a su cuenta, cuando vence el plazo que le corría, entonces su expediente no queda firme ni se la restringe, y al recuperar el acceso el plazo empieza entero con un aviso nuevo.
**DoD:** las cuatro microtareas en verde, base incluida; revisa R5. El evento de identidad es un doble hasta que E12 lo publique (tres niveles).
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S4.M1 | Guardar cada cambio de acceso | Vale el más nuevo aunque lleguen desordenados; repetido no suma | `CU25CuentaBloqueadaTest` | HECHO |
| H2.S4.M2 | La constancia cuyo plazo corría durante el bloqueo deja de valer | No firme ni restringible, tampoco escribiendo directo en la base; lo ya vencido antes sigue vencido | ídem | HECHO |
| H2.S4.M3 | Al recuperar el acceso se avisa de nuevo | Un solo aviso por recuperación, plazo entero | ídem | HECHO |
| H2.S4.M4 | Leer `identidad.cuenta_restringida` con `acceso` | Correcto, límite e inválido contra el pacto | `ConsumidorDeAccesosKafkaTest` | HECHO |
| H2.S4.M5 | Una cuota que venció con la cuenta suspendida queda retenida (provisorio, orquestadora) | Ni vencido el plazo ni rechazada la apelación queda firme; corre entera al volver | `CU25PlazoFrenadoTest` | HECHO |
| H2.S4.M6 | El freno, a la vista de Cumplimiento | La lista dice por qué, desde cuándo y cuántas veces, y no ofrece avisar | `expedientes-sin-aviso.spec.ts` y E2E | HECHO |
| H2.S4.M7 | Suspendida después de vencer la cuota: pausa y sigue con los días que le quedaban (orquestadora) | El último día y dos veces | `CU25PlazoFrenadoTest`, `DiasQueQuedabanTest` | HECHO |
| H2.S4.M8 | Si la constancia reabre el plazo, se levanta la restricción (R5, P1-2) | Misma transacción, con motivo e historial | `CU25ReaperturaDelPlazoTest` | HECHO |
| H2.S4.M9 | El esquema se aplica sobre una base con #1065, en los dos órdenes (R5, P1-1) | Termina igual a una base nueva | `evidencia/freno-del-plazo.txt` | HECHO |
| H2.S4.M10 | Una apelación rechazada con el freno puesto rige cuando consta el aviso (R5, P2) | Antes no se restringe, tampoco en la base | `CU25PlazoFrenadoTest` | HECHO |
| H2.S4.M11 | La limpieza de las pruebas con Kafka de `notificaciones` no compite con los avisos que se están guardando (R5, E8) | Con avisos en curso la limpieza termina y la clase siguiente parte de cero | `evidencia/limpieza-de-avisos.txt` | HECHO |

### H2.S3 — El aviso lleva al caso
**CA:** tocar el aviso abre «Tus casos». **DoD:** pruebas de destinos en app y servidor
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | El destino `/pasanaku/expedientes`, ejercitado contra el contrato de #978 en tres niveles (correcto, límite, inválido) | Las 11 rutas del servidor abren; el caso de alguien o una ruta ajena, no | `ruta_del_aviso_test.dart` y `:servicios:notificaciones:test`, `evidencia/destino-del-aviso.txt` | HECHO |
| H2.S3.M2 | Aplicar `evidencia/destino-del-aviso.patch` al unir con `dev` | El mismo resultado sobre la unión real | ídem, sobre la rama unida | HECHO |

M1 se cerró contra un doble: una copia de la rama de E12, que ya trae #978. M2 sigue pendiente porque los archivos que cambia no están en `dev`.

### H2.S5 — Avisar la anulación
**CA:** Dada una persona a la que se le avisó la apertura, cuando se anula su expediente por mora, entonces recibe un solo aviso, sin motivo interno, y lee que anular el caso no cancela la cuota.
**DoD:** microtareas en verde; `scripts/verificar_*.py`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S5.M1 | Plantillas `EXPEDIENTE_ANULADO` y texto de pantalla bloqueada | El catálogo las tiene en los tres canales | `generar_semillas.py`, `:servicios:notificaciones:test` | HECHO |
| H2.S5.M2 | Consumir `garantia.atraso_desestimado` (`ANULACION`) | Avisa una vez; sin apertura avisada no avisa; no afirma si debe; dice que anular no cancela la cuota | `AvisosDelExpedienteRepositorioTest` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin la lectura del servidor la pantalla muestra error | Nadie puede defenderse | No se publica sin H1.S3.M2 |
| Sin aviso, la persona no entra a tiempo | Queda firme sin saberlo | Pedido a E12; el acceso en «mi estado» lo muestra al entrar |
