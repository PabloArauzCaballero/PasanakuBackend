package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Lo que el ERP aviso de un documento: que paso, cuanto y cuando (R-CTB-23). No dice cuentas, salvo la de gasto que eligio quien
 * cargo la factura. Un aviso mal formado no llega a existir.
 */
public record HechoDelErp(
        Tipo tipo,
        UUID origenId,
        LocalDate fecha,
        Map<String, Dinero> conceptos,
        Optional<String> documentoTipo,
        Optional<UUID> documentoId,
        Optional<UUID> cuentaGastoId,
        Optional<UUID> centroCostoId) {

    public static final String TOTAL = "TOTAL";

    /** Termina en el nombre de una cuenta logica: no puede ser cualquier texto. */
    private static final Pattern NOMBRE = Pattern.compile("[A-Z][A-Z_]{0,24}");

    public enum Tipo {
        FACTURA_APROBADA(OrigenAsiento.FACTURA_PROVEEDOR),
        PAGO_REGISTRADO(OrigenAsiento.PAGO_PROVEEDOR),
        CUENTA_ABIERTA(OrigenAsiento.CUENTA_POR_COBRAR),
        COBRO_REGISTRADO(OrigenAsiento.COBRO_ERP),
        NOTA_DE_CREDITO_EMITIDA(OrigenAsiento.NOTA_DE_CREDITO);

        private final OrigenAsiento origen;

        Tipo(OrigenAsiento origen) {
            this.origen = origen;
        }

        public OrigenAsiento origen() {
            return origen;
        }
    }

    public HechoDelErp {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(origenId, "origenId");
        Objects.requireNonNull(fecha, "fecha");
        conceptos = Map.copyOf(conceptos);
        Dinero total = conceptos.get(TOTAL);
        if (total == null) {
            throw new IllegalArgumentException("El hecho no trae su total");
        }
        Dinero detalle = Dinero.cero(total.moneda());
        for (var c : conceptos.entrySet()) {
            if (!NOMBRE.matcher(c.getKey()).matches() || c.getValue().monto().signum() <= 0) {
                throw new IllegalArgumentException("Un concepto del hecho no es valido");
            }
            if (!TOTAL.equals(c.getKey())) {
                detalle = detalle.mas(c.getValue());
            }
        }
        if (conceptos.size() > 1 && !detalle.equals(total)) {
            throw new IllegalArgumentException("El detalle del hecho no suma su total");
        }
        if (documentoTipo.filter(d -> !NOMBRE.matcher(d).matches()).isPresent()) {
            throw new IllegalArgumentException("El tipo de documento del hecho no es valido");
        }
    }

    public Dinero total() {
        return conceptos.get(TOTAL);
    }

    /** Las dos cuentas logicas del asiento. Vacio si todavia no hay una regla para este hecho. */
    public Optional<Regla> regla() {
        if (conceptos.size() > 1) {
            // Un detalle (un impuesto, un descuento) pide su propia linea: asentar solo el total lo esconderia.
            return Optional.empty();
        }
        return switch (tipo) {
            case FACTURA_APROBADA -> Optional.of(new Regla("GASTO_DE_COMPRAS", "PROVEEDORES_POR_PAGAR"));
            case PAGO_REGISTRADO -> Optional.of(new Regla("PROVEEDORES_POR_PAGAR", "BANCO_PROPIO"));
            case CUENTA_ABIERTA -> documentoTipo.map(d -> new Regla("POR_COBRAR_" + d, "INGRESO_" + d));
            case COBRO_REGISTRADO -> documentoTipo.map(d -> new Regla("BANCO_PROPIO", "POR_COBRAR_" + d));
            // El inverso de CUENTA_ABIERTA, por lo que dice la nota: baja el ingreso y lo que falta cobrar.
            case NOTA_DE_CREDITO_EMITIDA -> documentoTipo.map(d -> new Regla("INGRESO_" + d, "POR_COBRAR_" + d));
        };
    }

    public record Regla(String debe, String haber) {}
}
