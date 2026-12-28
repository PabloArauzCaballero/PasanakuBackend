package bo.aportaya.notificaciones.consumo;

import static bo.aportaya.notificaciones.consumo.LecturaDeMovimientos.texto;
import static bo.aportaya.notificaciones.consumo.LecturaDeMovimientos.uuid;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Los eventos de {@code publicidad}: compras, cobros en el local, la cuenta de cobro del negocio y los reclamos de entrega. */
final class LecturaDeCompras {

    private LecturaDeCompras() {}

    /** El contrato de {@code publicidad.compra_actualizada}: sin importes. Un hecho que no se conoce se rechaza. */
    static List<Aviso> compra(JsonNode cuerpo) {
        Map<String, String> variables =
                Map.of("comprobante", uuid(cuerpo, "compraId").toString());
        UUID comprador = uuid(cuerpo, "compradorId");
        JsonNode negocio = destinatariosDelNegocio(cuerpo);
        List<Aviso> avisos = new ArrayList<>();
        switch (texto(cuerpo, "hecho")) {
            case "EN_CONFIRMACION" -> avisos.add(new Aviso("COMPRA_EN_CONFIRMACION", comprador, variables));
            case "CONFIRMADA" -> avisos.add(new Aviso("COMPRA_CONFIRMADA", comprador, variables));
            case "NO_REALIZADA" -> avisos.add(new Aviso("COMPRA_NO_REALIZADA", comprador, variables));
            // A quien compro no se le avisa lo que acaba de hacer en la app.
            case "APARTADA" -> alNegocio(avisos, "VENTA_NUEVA", negocio, variables);
            case "ENTREGADA" -> avisos.add(new Aviso("COMPRA_ENTREGADA", comprador, variables));
            case "CANCELADA" -> {
                avisos.add(new Aviso("COMPRA_CANCELADA", comprador, variables));
                alNegocio(avisos, "VENTA_ANULADA", negocio, variables);
            }
            case "VENCIDA" -> {
                avisos.add(new Aviso("COMPRA_DEVUELTA", comprador, variables));
                alNegocio(avisos, "VENTA_ANULADA", negocio, variables);
            }
            case "PAGO_ACREDITADO" -> alNegocio(avisos, "VENTA_COBRADA", negocio, variables);
            case "PAGO_RECHAZADO" -> alNegocio(avisos, "VENTA_PAGO_EN_REVISION", negocio, variables);
            case "PAGO_REVERTIDO" -> {
                avisos.add(new Aviso("COMPRA_REEMBOLSADA", comprador, variables));
                alNegocio(avisos, "VENTA_REVERTIDA", negocio, variables);
            }
            // Un hecho nuevo del productor no se descarta callado: va a la cola de fallos.
            default -> throw new IllegalArgumentException("Hecho de compra desconocido");
        }
        return avisos;
    }

    /** Un pago por QR en el local: solo al negocio. A quien pago la app ya le mostro el comprobante. */
    static List<Aviso> ventaEnLocal(JsonNode cuerpo) {
        List<Aviso> avisos = new ArrayList<>();
        alNegocio(
                avisos,
                "VENTA_EN_LOCAL",
                destinatariosDelNegocio(cuerpo),
                Map.of("comprobante", uuid(cuerpo, "transaccionId").toString()));
        return avisos;
    }

    /** Se registro la cuenta bancaria donde cobra el negocio: a cada persona con permiso sobre su dinero. */
    static List<Aviso> cuentaDelNegocio(JsonNode cuerpo) {
        List<Aviso> avisos = new ArrayList<>();
        alNegocio(avisos, "CUENTA_DE_NEGOCIO_CAMBIADA", destinatariosDelNegocio(cuerpo), Map.of());
        return avisos;
    }

    /** El negocio dice que entrego y quien compro no mostro el codigo: tiene hasta esa fecha para contestar. */
    static List<Aviso> reclamoAbierto(JsonNode cuerpo) {
        try {
            var hasta = OffsetDateTime.parse(texto(cuerpo, "responderHasta")).toInstant();
            return List.of(new Aviso(
                    "RECLAMO_DE_ENTREGA_ABIERTO",
                    uuid(cuerpo, "clienteId"),
                    Map.of(
                            "comprobante", uuid(cuerpo, "compraId").toString(),
                            "fecha_limite", VariablesDelAviso.fechaYHora(hasta))));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("responderHasta no se puede leer", ilegible);
        }
    }

    /** Como termino, a los dos. No afirma que la plata ya se movio: eso lo dice el aviso del movimiento. */
    static List<Aviso> reclamoTerminado(JsonNode cuerpo) {
        String alCliente;
        String alNegocio;
        switch (texto(cuerpo, "resultado")) {
            case "A_FAVOR_DEL_NEGOCIO" -> {
                alCliente = "Se confirmó que recibiste la compra.";
                alNegocio = "Se resolvió a favor del negocio.";
            }
            case "A_FAVOR_DEL_CLIENTE" -> {
                alCliente = "Se resolvió a tu favor.";
                alNegocio = "Se resolvió a favor del cliente.";
            }
            case "ENTREGADA_CON_CODIGO" -> {
                alCliente = "Mostraste el código y la entrega quedó confirmada.";
                alNegocio = "El cliente mostró el código y la entrega quedó confirmada.";
            }
            default -> throw new IllegalArgumentException("resultado fuera del pacto");
        }
        String compra = uuid(cuerpo, "compraId").toString();
        List<Aviso> avisos = new ArrayList<>();
        avisos.add(new Aviso(
                "RECLAMO_DE_ENTREGA_RESUELTO",
                uuid(cuerpo, "clienteId"),
                Map.of("comprobante", compra, "respuesta", alCliente)));
        alNegocio(
                avisos,
                "RECLAMO_DE_ENTREGA_RESUELTO",
                destinatariosDelNegocio(cuerpo),
                Map.of("comprobante", compra, "respuesta", alNegocio));
        return avisos;
    }

    private static JsonNode destinatariosDelNegocio(JsonNode cuerpo) {
        JsonNode negocio = cuerpo.path("destinatariosDelNegocio");
        if (!negocio.isArray()) {
            throw new IllegalArgumentException("destinatariosDelNegocio no cumple el pacto");
        }
        return negocio;
    }

    private static void alNegocio(List<Aviso> avisos, String tipo, JsonNode negocio, Map<String, String> variables) {
        negocio.forEach(id -> avisos.add(new Aviso(tipo, UUID.fromString(id.asText()), variables)));
    }
}
