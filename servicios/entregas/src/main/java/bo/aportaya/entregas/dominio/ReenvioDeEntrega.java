package bo.aportaya.entregas.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * CU-28 · R-DES-11 · las reglas para volver a enviar una orden que el banco rechazo, sobre las ordenes de UNA entrega
 * ordenadas de la mas vieja a la mas nueva. Sin base ni red: lo que decide la pantalla y lo que decide la escritura es
 * esto mismo.
 */
public record ReenvioDeEntrega(
        String estadoDeLaEntrega, List<Orden> ordenes, boolean avisoSinConciliar, boolean cuentaRechazada) {

    private static final Pattern REFERENCIA = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 ./_-]{3,59}");
    private static final List<String> SIN_VIDA =
            List.of("RECHAZADA", "FALLIDA", "REVERSADA", "CANCELADA", "DEVUELTA_POR_BANCO");

    public enum Impedimento {
        REENVIO_APAGADO,
        YA_ENVIADA,
        NO_RECHAZADA,
        HAY_OTRA_ORDEN,
        PAGO_INFORMADO,
        AVISO_SIN_CONCILIAR,
        ENTREGA_NO_AUTORIZADA,
        CUENTA_RECHAZADA
    }

    public record Constancia(String referencia, LocalDate fecha, UUID cargadaPor, OffsetDateTime cargadaEn) {}

    public record Pedido(UUID id, UUID por, OffsetDateTime en) {}

    public record ConstanciaPedida(UUID ordenId, String referencia, LocalDate fecha) {}

    /** {@code constancia}, {@code pedido}, {@code aprobadoPor} y {@code ordenNueva} nulos mientras no existan. */
    public record Orden(
            UUID id,
            String estado,
            OffsetDateTime creadaEn,
            UUID proveedorId,
            boolean pagoInformado,
            Constancia constancia,
            Pedido pedido,
            UUID aprobadoPor,
            UUID ordenNueva) {}

    public Optional<Orden> orden(UUID id) {
        return ordenes.stream().filter(o -> o.id().equals(id)).findFirst();
    }

    /** Las rechazadas que ningun reenvio anterior ya cubrio: cada una necesita su constancia. */
    public List<Orden> porDocumentar() {
        int desde = 0;
        for (int i = 0; i < ordenes.size(); i++) {
            if (ordenes.get(i).aprobadoPor() != null) {
                desde = i + 1;
            }
        }
        return ordenes.subList(desde, ordenes.size()).stream()
                .filter(o -> "RECHAZADA".equals(o.estado()))
                .toList();
    }

    public Optional<Impedimento> impedimento(UUID ordenId) {
        var orden = orden(ordenId).orElseThrow();
        if (orden.aprobadoPor() != null) {
            return Optional.of(Impedimento.YA_ENVIADA);
        }
        if (!"RECHAZADA".equals(orden.estado())) {
            return Optional.of(Impedimento.NO_RECHAZADA);
        }
        if (!ordenes.get(ordenes.size() - 1).id().equals(ordenId)
                || ordenes.stream().anyMatch(o -> !SIN_VIDA.contains(o.estado()))) {
            return Optional.of(Impedimento.HAY_OTRA_ORDEN);
        }
        // Una orden rechazada de la que el banco informo un pago contradice la constancia de que no se pago.
        if (ordenes.stream().anyMatch(o -> "RECHAZADA".equals(o.estado()) && o.pagoInformado())) {
            return Optional.of(Impedimento.PAGO_INFORMADO);
        }
        // Una devolucion u otra diferencia sin conciliar: puede haber plata movida que la constancia no cuenta.
        if (avisoSinConciliar) {
            return Optional.of(Impedimento.AVISO_SIN_CONCILIAR);
        }
        if (!"AUTORIZADA".equals(estadoDeLaEntrega)) {
            return Optional.of(Impedimento.ENTREGA_NO_AUTORIZADA);
        }
        // El banco rechazo esa cuenta por algo que no cambia esperando: a ella no se le vuelve a enviar.
        if (cuentaRechazada) {
            return Optional.of(Impedimento.CUENTA_RECHAZADA);
        }
        return Optional.empty();
    }

    /** Ni quien pidio ni quien cargo alguna de las constancias que lo sostienen. */
    public boolean puedeAprobar(UUID persona, Pedido pedido) {
        return !persona.equals(pedido.por())
                && porDocumentar().stream()
                        .noneMatch(o -> o.constancia() != null
                                && persona.equals(o.constancia().cargadaPor()));
    }

    public boolean todasDocumentadas() {
        return porDocumentar().stream().allMatch(o -> o.constancia() != null);
    }

    /** Una constancia valida por cada orden por documentar, y ninguna de mas. */
    public boolean cubren(Map<UUID, ConstanciaPedida> pedidas, LocalDate hoy, ZoneId zona) {
        var pendientes = porDocumentar();
        return pedidas.size() == pendientes.size()
                && pendientes.stream().allMatch(o -> {
                    var c = pedidas.get(o.id());
                    return c != null
                            && constanciaValida(
                                    c.referencia(),
                                    c.fecha(),
                                    o.creadaEn().atZoneSameInstant(zona).toLocalDate(),
                                    hoy);
                });
    }

    /** Repetir el mismo pedido no lo cambia: el que se miro sigue valiendo. */
    public boolean yaPedidoAsi(UUID ordenId, Map<UUID, ConstanciaPedida> pedidas, UUID quien) {
        var pedido = orden(ordenId).orElseThrow().pedido();
        return pedido != null
                && pedido.por().equals(quien)
                && porDocumentar().stream()
                        .allMatch(o -> o.constancia() != null
                                && Objects.equals(
                                        o.constancia().referencia(),
                                        pedidas.get(o.id()).referencia().strip())
                                && Objects.equals(
                                        o.constancia().fecha(),
                                        pedidas.get(o.id()).fecha()));
    }

    /** La constancia del banco: una referencia legible y una fecha entre la orden y hoy. */
    public static boolean constanciaValida(String referencia, LocalDate fecha, LocalDate deLaOrden, LocalDate hoy) {
        return referencia != null
                && REFERENCIA.matcher(referencia.strip()).matches()
                && fecha != null
                && !fecha.isBefore(deLaOrden)
                && !fecha.isAfter(hoy);
    }
}
