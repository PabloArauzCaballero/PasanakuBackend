# Propuesta de contrato — tienda de aliados (A5 · A-C1) — DECISION_REQUIRED (Pablo)

> Propuesta, no implementación. Nada de esto existe en el código. Se escribe para que Pablo
> decida y el carril de M16 (planes/21 §3) lo especifique. No se inventan comercios, precios
> ni comisiones: todos los ejemplos son de forma, no de valor.

## 0. La decisión que falta

| Opción | Qué pasa con el dinero | Encaje en el repo |
|---|---|---|
| **A · Vale de descuento** (maqueta `mis-vales.html`) | El participante no paga en la app. Reclama un vale; paga en caja al comercio, con su plata, fuera de AportaYa. El comercio asume el descuento y paga comisión a la plataforma por venta atribuida | Reusa `conversion_anuncio` para atribución y `cuenta_publicitaria`/`factura_publicidad` para cobrarle al aliado. **No mueve saldo**: no toca la regla 91 del lado del participante |
| **B · Compra con saldo** (D1 tal como se pidió) | La billetera del participante se debita y la plata va al aliado | Exige un flujo de dinero nuevo en `nucleo-financiero`: asiento, idempotencia, reversa, liquidación al aliado, cuenta verificada del aliado y conciliación. Es un *payout* a terceros: regla 91.3.3 (cuenta verificada con enfriamiento), 91.5 (el organizador nunca interviene) y probablemente cumplimiento (UIF: pagos a comercios) |

Preguntas concretas para Pablo:
1. ¿A, B o ambas (B solo para algunos aliados)?
2. Si B: ¿el saldo que se usa es el de la **billetera** del participante (lo que ya cobró) o se
   permite comprometer un **cobro futuro** del pozo? La segunda es crédito y abre otra regulación.
3. ¿Quién fija el precio y quién lo aprueba (¿`revision_creativa` de M14?), y con qué vigencia?
4. ¿Cuándo recibe la plata el aliado (inmediato, T+N, al validar la entrega) y quién asume la
   devolución si el producto no llega?

## 1. Lectura del catálogo (común a A y B) — `publicidad`

`GET /api/v1/publicidad/catalogo?cursor=&limite=` (rol participante, sesión obligatoria)

```yaml
SalidaCatalogo:
  items: [ PublicacionDelCatalogo ]   # paginado, orden estable: publicadaEn desc, id
  siguienteCursor: string|null
PublicacionDelCatalogo:
  publicacionId: uuid        # reusa anuncio/pieza_creativa APROBADA (planes/21 §1.1)
  aliado: { socioId: uuid, nombre: string }   # socio_comercial ACTIVO
  titulo: string
  descripcion: string
  imagenUrl: string|null
  # A: beneficio: { tipo: PORCENTAJE|MONTO_FIJO, valor: "8.00", tope: "960.00"|null, moneda: "BOB" }
  # B: precio:    { monto: "10700.00", moneda: "BOB" }      # DECIMAL como cadena, nunca number
  vigenteHasta: date-time
  stock: { disponible: int }|null
```

Errores: 401, 403 (participante restringido), 422 `FILTRO_DE_LISTADO_INVALIDO`. Segmentación
por `segmento_audiencia` sin exponer al aliado quién es la persona (90.2.8).

## 2. Opción B — pago con saldo (`nucleo-financiero`, orquestado como saga)

`POST /api/v1/compras-a-aliados` con `Idempotency-Key` (UUID por intento, índice `UNIQUE`):

```yaml
EntradaCompra: { publicacionId: uuid, montoEsperado: "10700.00", moneda: "BOB" }
SalidaCompra:  { compraId: uuid, estado: RETENIDA|CONFIRMADA|REVERTIDA, asientoId: uuid }
```

Rechazos 422: `SALDO_INSUFICIENTE`, `PRECIO_CAMBIO` (montoEsperado ≠ precio vigente),
`PUBLICACION_NO_VIGENTE`, `SIN_STOCK`, `IDENTIDAD_REQUERIDA` (403 por ruta, como `/billetera/transferir`).

Asientos (partida doble, desde el mayor; 91.1.5):

| Momento | Debe | Haber |
|---|---|---|
| Compra (retención) | Billetera del participante (pasivo con el participante) ↓ | Obligación con el aliado por liquidar |
| Entrega confirmada por el aliado | — (cambia estado, sin asiento) | — |
| Liquidación al aliado (lote T+N) | Obligación con el aliado por liquidar | Banco / cuenta puente de salida |
| Comisión de la plataforma (si la hay; es tarifa, `concepto_tarifa`, nunca constante) | Obligación con el aliado | Ingreso por comisión |
| **Reversa** (no entregado, cancelado antes de liquidar) | Obligación con el aliado por liquidar | Billetera del participante ↑ (contra-asiento, nunca `UPDATE`) |

Invariantes: `monto >= 0` con el signo dado por la cuenta; `SUM(debe)=SUM(haber)` por asiento;
la compra y el evento `compra_a_aliado.retenida` salen por outbox; la liquidación va solo a la
cuenta **verificada** del aliado con enfriamiento tras cambiarla (91.3.3); nunca pasa por el
organizador (91.5). Redondeo: importes en Bs con 2 decimales, `HALF_EVEN`; si hay comisión
porcentual, el residuo queda en la obligación con el aliado (no se pierde).

Evidencia mínima antes de cerrar (91.6): asientos pegados, doble envío con la misma clave →
mismo `compraId`, cuadre desde el mayor, reversa ejercitada, redondeo declarado.

## 3. Lo que la app hace hoy y hará

- Hoy: pestaña «Tienda» con estado «Próximamente», sin precios ni pago.
- Con §1: catálogo y detalle con cargando, vacío, error y sin permiso (cliente Dart generado de
  `publicidad`).
- Con §2: botón «Pagar con mi saldo» con hoja de confirmación (monto, de dónde sale, qué pasa si
  no llega), doble envío bloqueado y clave por intento (mismo patrón que `cu64_traspasar_cupo.dart`).
