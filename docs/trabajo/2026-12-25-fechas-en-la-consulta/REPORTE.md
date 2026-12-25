> **AVANCE: 5 / 5 — 100 %.** El Extracto de la billetera fallaba siempre desde la app; con esto el servidor real acepta el pedido. No se probó en TEST ni en un teléfono.

# Reporte — Las fechas que la app manda en la consulta

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h4`
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en el contenedor (servidores reales y suite de la app)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El error reproducido contra `nucleo-financiero` y `cumplimiento` reales | `curl` | 400 `AP-VAL-02` · `evidencia/servidores-reales.txt` |
| H1.S1.M2 | Prueba que mira el texto que sale por la red | `flutter test test/contrato/fechas_en_la_consulta_test.dart` | sin el arreglo: 4 rojas de 5 |
| H1.S1.M3 | El formato sale del contrato: un `date` como día y un `date-time` como instante UTC | ídem, con `TZ` en UTC, La Paz y Tokio | 5 de 5 en las tres |
| H1.S1.M4 | Pantallas afectadas | búsqueda en los 17 contratos y en la app | ver abajo |
| H1.S1.M5 | Regresión de la app | `test:front`, como en el CI | 1987 en verde |

**La causa.** El cliente Dart generado ponía el `DateTime` tal cual en la consulta y salía `2026-12-25 04:00:00Z`, con un espacio. El servidor espera ISO-8601. Un interceptor que pusiera la «T» no alcanzaba: el Extracto espera solo el día, y eso lo sabe el contrato, no la app. Por eso el arreglo es la plantilla `query_param` del generador, una línea. En los 17 clientes cambian 52 líneas: 23 de día y 29 de instante.

**Pantallas de la app en `dev` que mandan fechas en la consulta:**
| Pantalla | Operación | Estado antes |
|---|---|---|
| **Extracto de la billetera** (CU-15) | `emitirExtracto`, dos días obligatorios | **fallaba siempre con 400** |
| Tienda de aliados | `/publicidad/catalogo`, a mano | bien: ya la convertía |
| Cuotas abiertas (aportar) | `listarMisObligacionesAbiertas` | bien: no manda el cursor |
| Movimientos, retiros, tickets y chat | sin fechas en la consulta | bien |

«Mis reclamos» (rama `-h2`, todavía sin PR) también caía y queda cubierta. Otras 41 operaciones de los contratos tienen el mismo parámetro y la app no las usa hoy.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/servidores-reales.txt`: antes y después, con zona horaria, microsegundos y el signo `+`.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Un extracto emitido de punta a punta: el servidor aceptó las fechas y contestó que esa billetera (inventada) no existe.
- Las fechas dentro del cuerpo de un pedido: no pasan por esta plantilla y no se revisaron.
- El cliente Angular: usa texto, no `Date`.

## Desvíos del plan
- El plan se escribió después de reproducir el error y de probar el arreglo, no antes.

## Riesgos residuales
- Una lista de fechas en la consulta no quedaría convertida. Hoy ningún contrato tiene una.

## Decisiones y ambigüedades
- Un `date` sale con el día que la persona eligió, sin pasarlo a UTC: convertirlo podría correr el período un día.
