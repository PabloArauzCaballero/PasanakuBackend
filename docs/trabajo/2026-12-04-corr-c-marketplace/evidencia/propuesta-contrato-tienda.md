# Diseño del contrato — tienda de aliados: catálogo y compra con retención

> **Estado: DISEÑO, no implementado.** Nada de esto está en el código ni en los OpenAPI todavía.
> Se implementa en los PRs siguientes (ver `PLAN.md`, H4 y H5). Ningún comercio, precio ni
> comisión de este documento es real: los valores son de forma.

## 0. Decisión de Pablo (2026-12-04, vía orquestadora; resuelve A5 y A-C1)

- **Pago contra entrega.** Al comprar, el saldo queda **RETENIDO**. Se le paga al aliado cuando
  **confirma la entrega**; si no entrega, la retención **se libera sola** y la plata vuelve a la persona.
- **Sin comisión por ahora**, con el cálculo preparado: la comisión es un **parámetro con fuente**
  (`concepto_tarifa` de `tarifas`, versionado), nunca un valor en el código. Hoy vale 0 porque así
  lo decidió Pablo, y eso se registra como la fuente.
- **Sale de la billetera personal**, nunca de la parte del pozo.
- Consecuencia: el modelo de «vale de descuento» de la maqueta queda **fuera** de este alcance.

## 1. Lo que se reusa (buscado antes de diseñar)

| Pieza | Dónde | Uso |
|---|---|---|
| Retención de saldo CU-13 | `nucleo-financiero.yaml` `POST /billetera/retenciones` (`retenerSaldo`), `EntradaRetencion{cuentaBilleteraId, monto, motivo, referenciaTipo, referenciaId, expiraEn}` | la compra **retiene**; motivo nuevo `COMPRA_A_ALIADO`, `referenciaId = compraId` |
| Liberación al vencer | `RetencionRepositorio.vencerLasCaducadas` (trabajo programado → `LIBERADA`) | «si no entrega, se libera sola» sin código nuevo |
| Cierre único | `cerrarRetencion` / R-BIL-24 (`RETENCION_YA_EJECUTADA`) | la carrera «confirma entrega» vs «vence» la gana uno solo |
| Patrón de pago a tercero | `pagarAlTercero` (retirado 410 en 1.1.0, D-L2-1): solo servicio, beneficiario derivado en el servidor, idempotente, una línea por destino | molde de la ejecución a favor del aliado |
| Aliado | `publicidad.socio_comercial` (ACTIVO = verificado, CU-110) | dueño del catálogo y beneficiario |
| Publicación | `planes/21` §1.1: `CommercialPublication` reusa `anuncio`/`pieza_creativa` + `revision_creativa` | el precio y el stock son lo genuinamente nuevo (M16) |

## 2. Catálogo (PR de catálogo) — `publicidad` 1.1.0, cambio aditivo

```yaml
/publicidad/catalogo:
  get:
    operationId: listarCatalogoDeAliados   # CU nuevo (M16), rol participante con sesión
    parameters: [cursor, limite (1..50, por omisión 20)]
    responses:
      '200': SalidaCatalogo        # orden estable: publicadaEn desc, publicacionId
      '401', '403', '422' FILTRO_DE_LISTADO_INVALIDO
/publicidad/catalogo/{publicacionId}:
  get:
    operationId: verPublicacionDeAliado
    responses: { '200': PublicacionDelCatalogo, '404': no existe o no vigente }

PublicacionDelCatalogo:
  publicacionId: uuid
  aliado: { socioId: uuid, nombre: string }          # solo socio ACTIVO
  titulo: string · descripcion: string · imagenUrl: string|null
  precio: { monto: "120.00", moneda: "BOB" }          # Importe como cadena, nunca number
  stockDisponible: integer|null                       # null = sin tope
  vigenteHasta: date-time
  entregaEstimadaDias: integer                        # alimenta el vencimiento de la retención
```

Esquema (regla 97): tabla nueva `publicidad.publicacion_comercial` (id, socio_comercial_id FK,
pieza_creativa_id FK, precio NUMERIC(14,2) CHECK > 0, moneda CHAR(3), stock_total/stock_reservado
CHECK 0 ≤ reservado ≤ total, vigente_desde/hasta, entrega_estimada_dias, estado). Fuente de verdad
y deriva según el mecanismo del repo; índices con nombre. **Aliados de TEST sintéticos y
declarados** (`sql/60_semillas/…` separado de las semillas base, nombres tipo «Aliado de prueba 1»),
seeder idempotente con segunda corrida pegada.

## 3. Compra con retención (PR de compra) — saga

Saltos (regla 98.8): app → `publicidad` (orquesta) → `nucleo-financiero` (retiene / ejecuta).

```yaml
# publicidad 1.2.0 (aditivo)
/publicidad/compras:
  post:
    operationId: comprarAAliado            # participante; Idempotency-Key obligatoria
    requestBody: EntradaCompra { publicacionId: uuid, montoEsperado: Importe, moneda: "BOB" }
    responses:
      '201': SalidaCompra { compraId, estado: RETENIDA, retencionId, monto, venceEn }
      '422': SALDO_INSUFICIENTE · PRECIO_CAMBIO · PUBLICACION_NO_VIGENTE · SIN_STOCK
      '403': IDENTIDAD_REQUERIDA (como /billetera/transferir)
/publicidad/compras/{compraId}/entrega:
  post:
    operationId: confirmarEntregaDeCompra  # SOLO el usuario del aliado dueño de la publicación (BOLA)
    responses: { '200': SalidaCompra{estado: PAGADA}, '422': COMPRA_YA_CERRADA }
/publicidad/compras/{compraId}/cancelacion:
  post: { operationId: cancelarCompra }    # la persona, mientras esté RETENIDA → libera

# nucleo-financiero 1.9.0 (aditivo; no reactiva pagarAlTercero, que sigue en 410)
/billetera/retenciones/{retencionId}/pago-a-aliado:
  post:
    operationId: pagarAlAliado             # SOLO servicio (SERVICIO_PUBLICIDAD); sin cuerpo
    # beneficiario, precio y comisión se derivan en el servidor: retención COMPRA_A_ALIADO →
    # publicidad informa socio y precio; tarifas informa la comisión vigente (hoy 0, fuente: decisión
    # de Pablo 2026-12-04). Si alguno no responde, NO se paga (falla cerrado).
```

Estados de la compra: `RETENIDA → PAGADA` (entrega confirmada) · `RETENIDA → LIBERADA` (venció o
canceló). Stock: se reserva con la compra y se devuelve al liberar.

### Asientos (desde el mayor, regla 91.1.5)

| Momento | Movimiento | Debe | Haber |
|---|---|---|---|
| Compra | retención CU-13 (no es asiento: el saldo sigue siendo de la persona) | — | — |
| Entrega confirmada | ejecución de la retención | Billetera de la persona (pasivo con la persona) `precio` | Obligación con el aliado por liquidar `precio − comisión` · Ingreso por comisión `comisión` (hoy 0, línea omitida si es 0) |
| Liquidación al aliado (lote) | desembolso | Obligación con el aliado `precio − comisión` | Banco / puente de salida |
| No entrega / cancelación | liberación CU-13 (no hay asiento que revertir) | — | — |
| Reversa tras pagar (devolución acordada) | **contra-asiento**, nunca `UPDATE` | Obligación con el aliado (o cuenta por cobrar al aliado si ya se liquidó) | Billetera de la persona |

Invariantes en base: `SUM(debe) = SUM(haber)` por asiento; montos `>= 0`; `UNIQUE(clave_idempotencia)`
en compra y en ejecución; `retencion_saldo` se cierra con `UPDATE … WHERE estado = 'VIGENTE'`
(la precondición en la escritura). La liquidación va solo a la **cuenta verificada del aliado** con
enfriamiento tras cambiarla (91.3.3). El organizador no aparece en ningún flujo (91.5). Redondeo:
2 decimales, `HALF_EVEN`; el residuo de una comisión porcentual queda en la obligación con el aliado.

### Idempotencia

- `comprarAAliado`: clave por intento (mismo patrón que `cu64_traspasar_cupo.dart`); repetida →
  mismo `compraId`, sin segunda retención (la retención usa la misma clave hacia núcleo).
- `confirmarEntregaDeCompra` y `pagarAlAliado`: repetidas → mismo resultado, un solo asiento.
- Vence y confirma a la vez: gana el primer `UPDATE` sobre `VIGENTE`; el otro recibe
  `RETENCION_YA_EJECUTADA` / `COMPRA_YA_CERRADA`.
- Eventos `compra_a_aliado.*` por outbox; consumidores deduplican por `message_id`.

### Evidencia exigida para cerrar el PR de compra (91.6 y 98.8)

Asientos pegados con su suma · misma compra dos veces → mismo `compraId` · cuadre desde el mayor ·
liberación por vencimiento ejercitada (reloj) · reversa con contra-asiento · redondeo declarado ·
`publicidad` con `nucleo-financiero` apagado (la compra no queda a medias) · matriz negativa
(otro participante, otro aliado confirma, sin token, rol insuficiente) · traza con `correlationId`.

## 4. Lo que queda abierto (no bloquea el catálogo)

- Plazo de la retención: `entregaEstimadaDias` + margen. ¿Cuánto margen? (Pablo)
- Plazo de liquidación al aliado (T+N) y quién responde por una devolución después de pagar. (Pablo)
- Si pagarle a comercios exige reporte a la UIF o alta del aliado como sujeto obligado (cumplimiento).
