package bo.aportaya.erp.dominio;

import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Lo que le paso a un documento del ERP y tiene que llegar al libro (ADR-096): que paso, cuanto y en que moneda. **Sin
 * cuentas**: las elige nucleo-financiero, para que las reglas contables vivan en un solo lugar.
 *
 * @param conceptos importes por concepto; TOTAL va siempre
 */
public record HechoContable(
        Tipo tipo,
        UUID origenId,
        LocalDate fecha,
        Moneda moneda,
        Map<String, BigDecimal> conceptos,
        Optional<UUID> centroCostoId,
        Optional<UUID> cuentaGastoId,
        Optional<Procedencia> procedencia) {

    /** De donde sale la cuenta por cobrar: dice que ingreso es. {@code tipo} es su {@code origen_tipo}. */
    public record Procedencia(String tipo, UUID id) {
        public Procedencia {
            Objects.requireNonNull(tipo, "tipo");
            Objects.requireNonNull(id, "id");
        }
    }

    public static final String TOTAL = "TOTAL";

    /** Como se guarda el enlace de un documento con su contra-asiento: la anulacion tambien se espera y se cuenta. */
    public static final String ANULACION = "ANULACION";

    /** Los hechos de una compra y de una cobranza. El origen es el de {@code asiento_contable.origen_tipo}. */
    public enum Tipo {
        FACTURA_APROBADA("FACTURA_PROVEEDOR"),
        PAGO_REGISTRADO("PAGO_PROVEEDOR"),
        CUENTA_ABIERTA("CUENTA_POR_COBRAR"),
        // No es COBRO_CXC: ese origen es de garantia, y el aviso de sus asientos se tomaria por propio.
        COBRO_REGISTRADO("COBRO_ERP"),
        NOTA_DE_CREDITO_EMITIDA("NOTA_DE_CREDITO");

        private final String origenTipo;

        Tipo(String origenTipo) {
            this.origenTipo = origenTipo;
        }

        public String origenTipo() {
            return origenTipo;
        }

        /** El hecho de ese origen: hay uno solo por documento. Vacio si no es de este servicio, que el libro tambien avisa. */
        public static Optional<Tipo> deOrigen(String origenTipo) {
            return Arrays.stream(values())
                    .filter(tipo -> tipo.origenTipo.equals(origenTipo))
                    .findFirst();
        }
    }

    public HechoContable {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(origenId, "origenId");
        Objects.requireNonNull(fecha, "fecha");
        Objects.requireNonNull(moneda, "moneda");
        Objects.requireNonNull(centroCostoId, "centroCostoId");
        Objects.requireNonNull(cuentaGastoId, "cuentaGastoId");
        Objects.requireNonNull(procedencia, "procedencia");
        conceptos = Map.copyOf(conceptos);
        if (!conceptos.containsKey(TOTAL)) {
            throw new IllegalArgumentException("Un hecho contable lleva su total");
        }
        conceptos.forEach((concepto, monto) -> {
            if (monto.signum() <= 0 || monto.stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("El concepto " + concepto + " no es un importe valido");
            }
        });
        // Lo que no es TOTAL es su detalle: tiene que cerrar al centavo, sin residuo que nadie explique.
        BigDecimal detalle = conceptos.entrySet().stream()
                .filter(c -> !TOTAL.equals(c.getKey()))
                .map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (conceptos.size() > 1 && detalle.compareTo(conceptos.get(TOTAL)) != 0) {
            throw new IllegalArgumentException("El detalle del hecho no suma su total");
        }
    }

    public static HechoContable facturaAprobada(
            UUID facturaId,
            LocalDate emision,
            String moneda,
            BigDecimal monto,
            UUID centroCostoId,
            UUID cuentaGastoId) {
        return new HechoContable(
                Tipo.FACTURA_APROBADA,
                facturaId,
                emision,
                Moneda.valueOf(moneda),
                Map.of(TOTAL, monto),
                Optional.ofNullable(centroCostoId),
                Optional.ofNullable(cuentaGastoId),
                Optional.empty());
    }

    public static HechoContable pagoRegistrado(UUID pagoId, LocalDate fecha, String moneda, BigDecimal monto) {
        return new HechoContable(
                Tipo.PAGO_REGISTRADO,
                pagoId,
                fecha,
                Moneda.valueOf(moneda),
                Map.of(TOTAL, monto),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    public static HechoContable cuentaAbierta(
            UUID cuentaId, LocalDate fecha, String moneda, BigDecimal monto, Procedencia procedencia) {
        return deCobranza(Tipo.CUENTA_ABIERTA, cuentaId, fecha, moneda, monto, procedencia);
    }

    public static HechoContable cobroRegistrado(
            UUID cobroId, LocalDate fecha, String moneda, BigDecimal monto, Procedencia procedencia) {
        return deCobranza(Tipo.COBRO_REGISTRADO, cobroId, fecha, moneda, monto, procedencia);
    }

    public static HechoContable notaDeCredito(
            UUID notaId, LocalDate fecha, String moneda, BigDecimal monto, Procedencia procedencia) {
        return deCobranza(Tipo.NOTA_DE_CREDITO_EMITIDA, notaId, fecha, moneda, monto, procedencia);
    }

    private static HechoContable deCobranza(
            Tipo tipo, UUID origenId, LocalDate fecha, String moneda, BigDecimal monto, Procedencia procedencia) {
        return new HechoContable(
                tipo,
                origenId,
                fecha,
                Moneda.valueOf(moneda),
                Map.of(TOTAL, monto),
                Optional.empty(),
                Optional.empty(),
                Optional.of(procedencia));
    }

    /** Los importes como viajan: cadena decimal con dos decimales, nunca un numero de JSON. */
    public Map<String, String> conceptosComoTexto() {
        var texto = new TreeMap<String, String>();
        conceptos.forEach((concepto, monto) ->
                texto.put(concepto, monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString()));
        return texto;
    }
}
