> **AVANCE: 8 / 10 — 80,0 %.** A MEDIAS 1 · DESCARTADO 1 (no suman).

# Reporte — Lote `compras`

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-compras-20261230` (desde `dev` 737e740c3f)
- Peldaño: **VERIFIED** en el reclamo de punta a punta (pila local real). El resto, **TESTED**. Sin CI, sin TEST, sin teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| M1, M2 | `publicidad` 5.14.0 muestra el reclamo en «mis compras» y acepta una respuesta; la app lo pinta y contesta | `gradlew :servicios:publicidad:{test,webTest,integrationTest}` · `flutter test` | 268 + 266 + 699, 0 fallas; app: alianzas 243, goldens 546, a11y 36 |
| M3, M4 | Compra → reclamo del negocio → respuesta desde la app → Soporte propone → Tesorería confirma con segundo factor → devolución y pago | `evidencia/recorrido_reclamo.py --app` | 41/41 · [salida](./evidencia/recorrido_reclamo.txt) |
| M5 | «Mis reclamos» ya estaba en `dev` | ver `e5-soporte/evidencia/cien-mis-reclamos.txt` | PASS |
| M6 | El alta de un negocio entera sin ratón (backend simulado) | `playwright test alta-con-teclado.e2e.ts` | PASS; specs de socios 77/77 |
| M7 | axe del tablero | `--repeat-each=5` | 5/5 |
| M8 | Anular factura: en `dev`, dos personas, apagado | `*AnulacionDeFactura*` | 7 + 10, 0 fallas |

## A medias
### M10 — SBOM aunque falle el escaneo
- Qué anda: el paso tiene `!cancelled()` (`.github/workflows/ci.yml:1544`) y genera el SBOM en las corridas verdes.
- Qué no anda: nada conocido.
- Qué falta exactamente: ver una corrida de CI con «19b · escaneo de secretos» en rojo y comprobar que «19d» corrió.
- Dónde quedó: en `dev`. No se forzó ese rojo.

## Pendiente
Ninguna. M9 está descartada: el dueño retiró la comisión por QR de la cuota (2026-12-30); la emisión se conserva sin comisión.

## Antes de usar el reclamo con personas
El interruptor `PUBLICIDAD_RECLAMOS_HABILITADOS` sigue apagado; solo se encendió en la pila local descartable. Faltan dos cosas que
no son filas de este lote:
1. **El portal del negocio no tiene pantalla para abrir el reclamo** (`reclamarEntregaDeVenta` solo por API).
2. **Tesorería no tiene dónde ver los reclamos por confirmar**: entra a la ficha solo si le pasan el enlace del ticket.

## Fuera del lote, visto al pasar
`test/capturas/rediseno/inventario_test.dart` falla porque la ruta `/identidad/perfil/nivel-completo` (c311c9e415, ya en `dev`) no
está en el inventario de capturas. No es de esta rama y no se tocó; el CI de la app va a salir rojo por eso.

## Evidencia
- `evidencia/recorrido_reclamo.{py,txt}`, `app_reclamo.sh`, `app_reclamo_test.dart.txt`.
- El resto, en la carpeta `evidencia/` de cada plan (`cien-*.txt`).

### Dinero (regla 91.6)
- Asiento del pago al negocio: 2.1.01 debe 45,00 BOB · 2.3.02 haber 45,00 BOB (cuadra).
- Idempotencia: repetir la respuesta no publica otro evento; la decisión duplicada paga una vez (`CU162ReclamoDeCompraTest`).
- Reversa: a favor de quien compró se libera la retención y el saldo vuelve entero; no hay asiento porque no se había movido.
- Redondeo: ningún cálculo; se paga o libera el importe retenido entero.

### Cruce de servicios (regla 98.8)
- Saltos: publicidad → (outbox/Kafka) conversaciones; conversaciones → (Kafka) publicidad → núcleo.
- Caída probada: `conversaciones` apagado al responder; la respuesta llegó sola al volver.
- No se miró la traza del `correlationId` de punta a punta.

### Seguridad (regla 90.6)
Contestar o leer el reclamo de otra persona: 404 (`CU162RespuestaDelCompradorTest`, `RespuestaDeReclamoWebTest`, recorrido). Sin rol de
participante: 403. El texto no va a registros. Riesgo residual: el texto es libre y lo lee soporte.

## No cubierto
- TEST, un teléfono, la CI de esta rama, lector de pantalla, y el backoffice en navegador contra los servicios reales.
- El recorrido no pasó por las pantallas de la app: usó sus proveedores; las pantallas, con pruebas de widget y capturas.
- Carga.

## Desvíos del plan
El guion del recorrido se corrigió sobre la marcha (ruta del saldo, destino de la compra, forma de la bandeja, lectura del mayor);
por esas corridas fallidas la base local tenía una compra pendiente, y los saldos se comparan en relativo.

## Riesgos residuales
- Si la persona contesta por el hilo de soporte y no desde la compra, «mis compras» sigue ofreciendo «No la recibí»: `publicidad`
  no se entera. Contestar otra vez solo suma un mensaje al hilo.

## Decisiones y ambigüedades
| # | Pregunta | Supuesto tomado | Recomendación | Confirma |
|---|---|---|---|---|
| 1 | ¿Se admite contestar con el plazo vencido? | Sí, mientras nadie decidió (igual que en el hilo) | Dejarlo | Dueño |
| 2 | «Soporte o Reclamos investiga»: ¿qué cargo es «Reclamos»? Hoy solo los de Soporte tienen `TICKET_ATENDER` | Alcanza con Soporte | No ampliar: daría todos los tickets | Dueño |
| 3 | ¿Se hacen la pantalla del portal y la lista de Tesorería antes de encender el reclamo? | No se hicieron (no son filas) | Sí, las dos | Dueño |
