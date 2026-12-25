package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * De un evento de dinero a los avisos que le tocan a cada persona. Puro: lee solo lo que exigen los pactos {@code
 * *-notificaciones-*} y rechaza con {@link IllegalArgumentException} lo que no cumple (cola de fallos, sin reintento).
 */
final class LecturaDeMovimientos {

    static final String RECARGA = "aportaya.nucleo_financiero.recarga_acreditada";
    static final String TRANSFERENCIA = "aportaya.nucleo_financiero.transferencia_ejecutada";
    static final String RETIRO_SOLICITADO = "aportaya.nucleo_financiero.retiro_solicitado";
    static final String RETIRO_PAGADO = "aportaya.nucleo_financiero.retiro_pagado";
    static final String RETIRO_RECHAZADO = "aportaya.nucleo_financiero.retiro_rechazado";
    static final String CUENTA_REGISTRADA = "aportaya.entregas.cuenta_destino_registrada";
    static final String COMPRA = "aportaya.publicidad.compra_actualizada";
    static final String VENTA_EN_LOCAL = "aportaya.publicidad.venta_en_local";

    private static final ObjectMapper JSON = new ObjectMapper();

    private LecturaDeMovimientos() {}

    static Movimiento leer(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        UUID agregado = UUID.fromString(registro.key());
        List<Aviso> avisos =
                switch (registro.topic()) {
                    case RECARGA -> deDinero("RECARGA_ACREDITADA", "usuarioId", "transaccionId", cuerpo, agregado);
                    case TRANSFERENCIA ->
                        deDinero("TRANSFERENCIA_RECIBIDA", "destinoUsuarioId", null, cuerpo, agregado);
                    case RETIRO_SOLICITADO -> deDinero("RETIRO_SOLICITADO", "usuarioId", null, cuerpo, agregado);
                    case RETIRO_PAGADO -> deDinero("RETIRO_EJECUTADO", "usuarioId", "transaccionId", cuerpo, agregado);
                    case RETIRO_RECHAZADO -> deDinero("RETIRO_FALLIDO", "usuarioId", null, cuerpo, agregado);
                    case CUENTA_REGISTRADA ->
                        List.of(new Aviso(
                                "CUENTA_DE_RETIRO_REGISTRADA",
                                uuid(cuerpo, "usuarioId"),
                                Map.of(
                                        "cuenta", texto(cuerpo, "numeroEnmascarado"),
                                        "entidad", texto(cuerpo, "entidad"))));
                    case COMPRA -> deCompra(cuerpo);
                    case VENTA_EN_LOCAL -> deVentaEnLocal(cuerpo);
                    default -> throw new IllegalArgumentException("Topico sin aviso: " + registro.topic());
                };
        Instant ocurridoEn = ocurridoEn(registro);
        return new Movimiento(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                agregado,
                ocurridoEn,
                avisos.stream().map(a -> conFecha(a, ocurridoEn)).toList());
    }

    /** Todos dicen cuando paso: el aviso se guarda aunque llegue tarde. */
    private static Aviso conFecha(Aviso aviso, Instant ocurridoEn) {
        Map<String, String> variables = new HashMap<>(aviso.variables());
        variables.put("fecha", VariablesDelAviso.fechaYHora(ocurridoEn));
        return new Aviso(aviso.tipo(), aviso.usuarioId(), variables);
    }

    /** Sin titular (evento anterior al pacto, o la billetera de un socio) no hay a quien avisar: lista vacia. */
    private static List<Aviso> deDinero(
            String tipo, String titular, String comprobante, JsonNode cuerpo, UUID agregado) {
        if (cuerpo.path(titular).asText("").isBlank()) {
            return List.of();
        }
        UUID referencia = comprobante == null ? agregado : uuid(cuerpo, comprobante);
        return List.of(new Aviso(tipo, uuid(cuerpo, titular), importeYComprobante(cuerpo, referencia)));
    }

    /** El contrato de {@code publicidad.compra_actualizada}: sin importes. Un hecho que no se conoce no avisa a nadie. */
    private static List<Aviso> deCompra(JsonNode cuerpo) {
        Map<String, String> variables =
                Map.of("comprobante", uuid(cuerpo, "compraId").toString());
        UUID comprador = uuid(cuerpo, "compradorId");
        JsonNode negocio = destinatariosDelNegocio(cuerpo);
        List<Aviso> avisos = new ArrayList<>();
        switch (texto(cuerpo, "hecho")) {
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
            default -> {}
        }
        return avisos;
    }

    /** Un pago por QR en el local: solo al negocio. A quien pago la app ya le mostro el comprobante. */
    private static List<Aviso> deVentaEnLocal(JsonNode cuerpo) {
        List<Aviso> avisos = new ArrayList<>();
        alNegocio(
                avisos,
                "VENTA_EN_LOCAL",
                destinatariosDelNegocio(cuerpo),
                Map.of("comprobante", uuid(cuerpo, "transaccionId").toString()));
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

    private static Map<String, String> importeYComprobante(JsonNode cuerpo, UUID comprobante) {
        String moneda = Moneda.valueOf(texto(cuerpo, "moneda")).name();
        BigDecimal monto = new BigDecimal(texto(cuerpo, "monto")); // NumberFormatException es IllegalArgument
        if (monto.signum() <= 0 || monto.scale() > 2) {
            throw new IllegalArgumentException("El importe del evento no es un monto valido");
        }
        return Map.of("monto", VariablesDelAviso.importe(monto, moneda), "comprobante", comprobante.toString());
    }

    /** Cuando ocurrio, segun el outbox del productor; sin esa cabecera, cuando se publico. */
    private static Instant ocurridoEn(ConsumerRecord<String, String> registro) {
        var cabecera = registro.headers().lastHeader("occurred_at");
        if (cabecera == null || cabecera.value() == null) {
            return Instant.ofEpochMilli(registro.timestamp());
        }
        try {
            return Instant.parse(new String(cabecera.value(), StandardCharsets.UTF_8));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("occurred_at no se puede leer", ilegible);
        }
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        String valor = cuerpo.path(campo).asText("");
        if (valor.isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return valor;
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }
}
