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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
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
    static final String RECARGA_RECHAZADA = "aportaya.nucleo_financiero.recarga_rechazada";
    static final String ENTREGA_RECHAZADA = "aportaya.entregas.desembolso_rechazado";
    static final String CUENTA_REGISTRADA = "aportaya.entregas.cuenta_destino_registrada";
    static final String ENTREGA_EN_ESPERA = "aportaya.entregas.entrega_en_espera";
    static final String PAGO_PEDIDO = "aportaya.entregas.desembolso_ordenado";
    static final String COMPRA = "aportaya.publicidad.compra_actualizada";
    static final String VENTA_EN_LOCAL = "aportaya.publicidad.venta_en_local";
    static final String CUENTA_DEL_NEGOCIO = "aportaya.publicidad.cuenta_de_negocio_cambiada";
    static final String APORTE_COMPENSADO = "aportaya.aportes.aporte_compensado";
    static final String APORTE_REVERTIDO = "aportaya.aportes.aporte_revertido";
    static final String TURNOS = "aportaya.grupos.turnos_asignados";

    private static final ObjectMapper JSON = new ObjectMapper();

    private LecturaDeMovimientos() {}

    static Movimiento leer(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        UUID evento = UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id"));
        UUID agregado = hecho(registro, cuerpo, evento);
        List<Aviso> avisos =
                switch (registro.topic()) {
                    case RECARGA -> deDinero("RECARGA_ACREDITADA", "usuarioId", "transaccionId", cuerpo, agregado);
                    case TRANSFERENCIA ->
                        deDinero("TRANSFERENCIA_RECIBIDA", "destinoUsuarioId", null, cuerpo, agregado);
                    case RETIRO_SOLICITADO ->
                        deDinero(deRetiro("SOLICITADO", cuerpo), "usuarioId", null, cuerpo, agregado);
                    case RETIRO_PAGADO ->
                        deDinero(deRetiro("EJECUTADO", cuerpo), "usuarioId", "transaccionId", cuerpo, agregado);
                    case RETIRO_RECHAZADO -> deDinero(deRetiro("FALLIDO", cuerpo), "usuarioId", null, cuerpo, agregado);
                    case RECARGA_RECHAZADA -> LecturaDeRechazos.recarga(cuerpo, agregado);
                    case ENTREGA_RECHAZADA -> LecturaDeRechazos.entrega(cuerpo, agregado);
                    case CUENTA_REGISTRADA ->
                        List.of(new Aviso(
                                "CUENTA_DE_RETIRO_REGISTRADA",
                                uuid(cuerpo, "usuarioId"),
                                Map.of(
                                        "cuenta", texto(cuerpo, "numeroEnmascarado"),
                                        "entidad", texto(cuerpo, "entidad"))));
                    case COMPRA -> deCompra(cuerpo);
                    case VENTA_EN_LOCAL -> deVentaEnLocal(cuerpo);
                    case CUENTA_DEL_NEGOCIO -> {
                        List<Aviso> alNegocio = new ArrayList<>();
                        alNegocio(alNegocio, "CUENTA_DE_NEGOCIO_CAMBIADA", destinatariosDelNegocio(cuerpo), Map.of());
                        yield alNegocio;
                    }
                    // El pago automatico reintenta cada dia y solo avisa el primer fallo y el ultimo: lo decide
                    // aportes.
                    case APORTE_COMPENSADO ->
                        cuerpo.path("avisar").asBoolean(true)
                                ? deDinero("APORTE_RECHAZADO", "usuarioId", "pagoId", cuerpo, agregado)
                                : List.of();
                    case APORTE_REVERTIDO -> deDinero(deReversa(cuerpo), "usuarioId", "pagoId", cuerpo, agregado);
                    case ENTREGA_EN_ESPERA -> deLaEntrega("ENTREGA_EN_ESPERA", cuerpo);
                    case PAGO_PEDIDO -> deLaEntrega("ENTREGA_DESTRABADA", cuerpo);
                    case TURNOS -> deTurnos(cuerpo);
                    default -> throw new IllegalArgumentException("Topico sin aviso: " + registro.topic());
                };
        Instant ocurridoEn = ocurridoEn(registro);
        return new Movimiento(
                evento,
                agregado,
                ocurridoEn,
                avisos.stream().map(a -> conFecha(a, ocurridoEn)).toList());
    }

    /**
     * Lo que identifica al hecho para no avisarlo dos veces. Casi siempre es el agregado del evento, salvo tres: volver a
     * registrar la misma cuenta del negocio avisa OTRA vez (acordado con publicidad), y una cuota puede fallar con mas de
     * un pago. La entrega se sigue por su periodo: antes del pago todavia no hay orden.
     */
    private static UUID hecho(ConsumerRecord<String, String> registro, JsonNode cuerpo, UUID evento) {
        return switch (registro.topic()) {
            case CUENTA_DEL_NEGOCIO -> evento;
            case APORTE_COMPENSADO, APORTE_REVERTIDO -> uuid(cuerpo, "pagoId");
            case PAGO_PEDIDO ->
                cuerpo.hasNonNull("periodoId") ? uuid(cuerpo, "periodoId") : UUID.fromString(registro.key());
            default -> UUID.fromString(registro.key());
        };
    }

    /** Todos dicen cuando paso: el aviso se guarda aunque llegue tarde. */
    private static Aviso conFecha(Aviso aviso, Instant ocurridoEn) {
        Map<String, String> variables = new HashMap<>(aviso.variables());
        variables.put("fecha", VariablesDelAviso.fechaYHora(ocurridoEn));
        return new Aviso(aviso.tipo(), aviso.usuarioId(), variables);
    }

    /**
     * El retiro de un negocio (CU-149) se avisa a quien lo pidio, pero la plata es del negocio: decirle «volvio a tu
     * billetera» seria falso. Un titular que no se conoce no se adivina.
     */
    private static String deRetiro(String paso, JsonNode cuerpo) {
        return switch (cuerpo.path("titularTipo").asText("")) {
            case "NEGOCIO" -> "RETIRO_DEL_NEGOCIO_" + paso;
            case "PERSONA" -> "RETIRO_" + paso;
            case "" -> {
                if (cuerpo.hasNonNull("usuarioId")) {
                    throw new IllegalArgumentException(
                            "El retiro no dice si el saldo es de una persona o de un negocio");
                }
                yield "RETIRO_" + paso; // anterior al pacto: no trae a quien avisar y no sale nada
            }
            default -> throw new IllegalArgumentException("titularTipo fuera del pacto");
        };
    }

    /**
     * Solo lo que se pago con saldo vuelve al saldo. Lo que entro por QR vuelve a la cuenta puente, y decirle a la persona
     * que lo tiene en su saldo seria falso: con otro canal, o sin saberlo, el aviso no lo afirma.
     */
    private static String deReversa(JsonNode cuerpo) {
        return "BILLETERA_MOVIL".equals(cuerpo.path("canal").asText()) ? "APORTE_REVERTIDO" : "APORTE_ANULADO";
    }

    /** Sin persona (evento anterior al pacto, o una transferencia a la billetera de un socio) no hay a quien avisar: lista vacia. */
    static List<Aviso> deDinero(String tipo, String titular, String comprobante, JsonNode cuerpo, UUID agregado) {
        if (cuerpo.path(titular).asText("").isBlank()) {
            return List.of();
        }
        UUID referencia = comprobante == null ? agregado : uuid(cuerpo, comprobante);
        return List.of(new Aviso(tipo, uuid(cuerpo, titular), importeYComprobante(cuerpo, referencia)));
    }

    /** Lo que pasa con la entrega de un turno: sin importe, sin fecha y sin decir quien falta. */
    private static List<Aviso> deLaEntrega(String tipo, JsonNode cuerpo) {
        return cuerpo.hasNonNull("usuarioId")
                ? List.of(new Aviso(tipo, uuid(cuerpo, "usuarioId"), Map.of()))
                : List.of(); // anterior al pacto: no dice a quien avisar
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
            case "PAGO_REVERTIDO" -> {
                avisos.add(new Aviso("COMPRA_REEMBOLSADA", comprador, variables));
                alNegocio(avisos, "VENTA_REVERTIDA", negocio, variables);
            }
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

    /**
     * Los turnos de un grupo recien ordenado: un aviso por persona, con todos los suyos. Un evento con UN solo turno es un
     * cambio de titular (el grupo mas chico tiene tres cupos): quienes lo acordaron ya lo saben.
     */
    private static List<Aviso> deTurnos(JsonNode cuerpo) {
        JsonNode turnos = cuerpo.path("turnos");
        if (!turnos.isArray()) {
            throw new IllegalArgumentException("turnos no cumple el pacto");
        }
        if (turnos.size() <= 1) {
            return List.of();
        }
        Map<UUID, TreeSet<Integer>> porPersona = new LinkedHashMap<>();
        for (JsonNode turno : turnos) {
            int numero = turno.path("numero").asInt();
            if (numero < 1 || numero > turnos.size()) {
                throw new IllegalArgumentException("El numero de turno no cumple el pacto");
            }
            if (turno.hasNonNull("titularUsuarioId")) { // pacto v1: sin el usuario no se adivina de quien es
                porPersona
                        .computeIfAbsent(uuid(turno, "titularUsuarioId"), u -> new TreeSet<>())
                        .add(numero);
            }
        }
        List<Aviso> avisos = new ArrayList<>();
        porPersona.forEach((usuario, suyos) -> avisos.add(new Aviso(
                "TURNO_ASIGNADO",
                usuario,
                Map.of("turno", VariablesDelAviso.enumerar(suyos), "total", String.valueOf(turnos.size())))));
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
