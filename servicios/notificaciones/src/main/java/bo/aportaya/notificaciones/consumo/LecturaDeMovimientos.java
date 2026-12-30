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
    static final String RECARGA_RECHAZADA = "aportaya.nucleo_financiero.recarga_rechazada";
    static final String RECARGA_SIN_ACREDITAR = "aportaya.nucleo_financiero.recarga_sin_acreditar";
    static final String RECARGO_GENERADO = "aportaya.aportes.recargo_generado";
    static final String RECARGO_ANULADO = "aportaya.aportes.recargo_anulado";
    static final String RECARGO_REPUESTO = "aportaya.aportes.recargo_repuesto";
    static final String RECARGO_POR_DEVOLVER = "aportaya.aportes.recargo_por_devolver";
    static final String ENTREGA_ACREDITADA = "aportaya.entregas.desembolso_acreditado";
    static final String ENTREGA_RECHAZADA = "aportaya.entregas.desembolso_rechazado";
    static final String ENTREGA_DEVUELTA = "aportaya.entregas.desembolso_devuelto";
    static final String CUENTA_REGISTRADA = "aportaya.entregas.cuenta_destino_registrada";
    static final String CUENTA_EN_REVISION = "aportaya.entregas.cuenta_destino_revision_pedida";
    static final String ENTREGA_EN_ESPERA = "aportaya.entregas.entrega_en_espera";
    static final String COBRO_SIN_CUENTA = "aportaya.entregas.cobro_sin_cuenta";
    static final String PAGO_PEDIDO = "aportaya.entregas.desembolso_ordenado";
    static final String COMPRA = "aportaya.publicidad.compra_actualizada";
    static final String VENTA_EN_LOCAL = "aportaya.publicidad.venta_en_local";
    static final String CUENTA_DEL_NEGOCIO = "aportaya.publicidad.cuenta_de_negocio_cambiada";
    static final String APORTE_COMPENSADO = "aportaya.aportes.aporte_compensado";
    static final String APORTE_REVERTIDO = "aportaya.aportes.aporte_revertido";
    static final String RECLAMO_ABIERTO = "aportaya.publicidad.reclamo_de_entrega_abierto";
    static final String RECLAMO_TERMINADO = "aportaya.publicidad.reclamo_de_entrega_terminado";
    static final String CICLO_CERRADO = "aportaya.grupos.ciclo_cerrado";
    static final String PAGO_AUTOMATICO_APAGADO = "aportaya.aportes.pago_automatico_apagado";
    static final String PAGO_AUTOMATICO_CAMBIADO = "aportaya.aportes.pago_automatico_cambiado";
    static final String PAGO_SIN_APLICAR = "aportaya.aportes.pago_sin_aplicar";
    static final String PAGO_RESUELTO = "aportaya.aportes.pago_sin_aplicar_resuelto";
    static final String REEMBOLSO_ATENDIDO = "aportaya.aportes.reembolso_atendido_por_reversa";
    static final String GRUPO_INICIADO = "aportaya.grupos.grupo_iniciado";
    static final String REPARTO = "aportaya.nucleo_financiero.reparto_pagado";
    static final String TURNOS = "aportaya.grupos.turnos_asignados";
    static final String VOTACION_FRENADA = "aportaya.grupos.votacion_frenada";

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
                    case RECARGA_SIN_ACREDITAR ->
                        deDinero("RECARGA_SIN_ACREDITAR", "usuarioId", "ordenId", cuerpo, agregado);
                    case RECARGO_GENERADO -> deDinero("MORA_APLICADA", "usuarioId", null, cuerpo, agregado);
                    case RECARGO_ANULADO -> deRecargoAnulado(cuerpo, agregado);
                    case RECARGO_REPUESTO ->
                        deDinero("RECARGO_REPUESTO", "usuarioId", "obligacionId", cuerpo, agregado);
                    case RECARGO_POR_DEVOLVER ->
                        deDinero("RECARGO_POR_DEVOLVER", "usuarioId", "obligacionId", cuerpo, agregado);
                    case ENTREGA_ACREDITADA ->
                        deDinero("ENTREGA_ACREDITADA", "usuarioId", "entregaId", cuerpo, agregado);
                    case ENTREGA_RECHAZADA -> LecturaDeRechazos.entrega(cuerpo, agregado);
                    case ENTREGA_DEVUELTA -> LecturaDeRechazos.devuelta(cuerpo, agregado);
                    case CUENTA_REGISTRADA ->
                        List.of(new Aviso(
                                "CUENTA_DE_RETIRO_REGISTRADA",
                                uuid(cuerpo, "usuarioId"),
                                Map.of(
                                        "cuenta", texto(cuerpo, "numeroEnmascarado"),
                                        "entidad", texto(cuerpo, "entidad"))));
                    case CUENTA_EN_REVISION ->
                        List.of(new Aviso("CUENTA_DE_COBRO_EN_REVISION", uuid(cuerpo, "titularId"), Map.of()));
                    case COMPRA -> LecturaDeCompras.compra(cuerpo);
                    case VENTA_EN_LOCAL -> LecturaDeCompras.ventaEnLocal(cuerpo);
                    case CUENTA_DEL_NEGOCIO -> LecturaDeCompras.cuentaDelNegocio(cuerpo);
                    case RECLAMO_ABIERTO -> LecturaDeCompras.reclamoAbierto(cuerpo);
                    case RECLAMO_TERMINADO -> LecturaDeCompras.reclamoTerminado(cuerpo);
                    case PAGO_SIN_APLICAR -> deDinero("PAGO_SIN_APLICAR", "usuarioId", "ordenId", cuerpo, agregado);
                    case PAGO_RESUELTO -> dePagoResuelto(cuerpo);
                    case REPARTO -> LecturaDelGrupo.reparto(cuerpo, agregado);
                    case CICLO_CERRADO -> deCicloCerrado(cuerpo);
                    case PAGO_AUTOMATICO_APAGADO -> aSuPersona("PAGO_AUTOMATICO_APAGADO", cuerpo);
                    case PAGO_AUTOMATICO_CAMBIADO ->
                        aSuPersona(
                                LecturaDeExpedientes.booleano(cuerpo, "activo")
                                        ? "PAGO_AUTOMATICO_ENCENDIDO"
                                        : "PAGO_AUTOMATICO_DESACTIVADO",
                                cuerpo);
                    // El pago automatico reintenta cada dia y solo avisa el primer fallo y el ultimo: lo decide
                    // aportes.
                    case APORTE_COMPENSADO ->
                        cuerpo.path("avisar").asBoolean(true)
                                ? deDinero("APORTE_RECHAZADO", "usuarioId", "pagoId", cuerpo, agregado)
                                : List.of();
                    case APORTE_REVERTIDO -> deDinero(deReversa(cuerpo), "usuarioId", "pagoId", cuerpo, agregado);
                    case ENTREGA_EN_ESPERA -> aSuPersona("ENTREGA_EN_ESPERA", cuerpo);
                    case PAGO_PEDIDO -> aSuPersona("ENTREGA_DESTRABADA", cuerpo);
                    // A quien pago, nunca a quien pidio el reembolso: puede ser alguien de soporte.
                    case REEMBOLSO_ATENDIDO -> aSuPersona("REEMBOLSO_ATENDIDO_POR_REVERSA", cuerpo);
                    case COBRO_SIN_CUENTA -> LecturaDelCobro.sinCuenta(cuerpo);
                    case GRUPO_INICIADO -> LecturaDelGrupo.completo(cuerpo);
                    case TURNOS -> LecturaDelGrupo.turnos(cuerpo);
                    case VOTACION_FRENADA -> LecturaDelGrupo.votacionFrenada(cuerpo);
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
     * Lo que identifica al hecho para no avisarlo dos veces. Casi siempre es el agregado del evento. Los demas: el pago
     * automatico apagado se avisa por persona y no por grupo; volver a
     * registrar la misma cuenta del negocio avisa OTRA vez (acordado con publicidad), y una cuota puede fallar con mas de
     * un pago. La entrega se sigue por su periodo: antes del pago todavia no hay orden.
     */
    private static UUID hecho(ConsumerRecord<String, String> registro, JsonNode cuerpo, UUID evento) {
        return switch (registro.topic()) {
            // Cada pedido y cada cambio es otro hecho: la misma cuenta se puede volver a pedir despues de otro rechazo.
            case CUENTA_DEL_NEGOCIO, CUENTA_EN_REVISION, PAGO_AUTOMATICO_CAMBIADO -> evento;
            // Llega uno por grupo: la corrida que los apago es la misma, y a la persona se le dice una vez.
            case PAGO_AUTOMATICO_APAGADO ->
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "correlation_id"));
            case APORTE_COMPENSADO, APORTE_REVERTIDO -> uuid(cuerpo, "pagoId");
            case PAGO_SIN_APLICAR, PAGO_RESUELTO -> uuid(cuerpo, "ordenId");
            case RECLAMO_ABIERTO, RECLAMO_TERMINADO -> uuid(cuerpo, "reclamoId");
            case PAGO_PEDIDO ->
                cuerpo.hasNonNull("periodoId") ? uuid(cuerpo, "periodoId") : UUID.fromString(registro.key());
            default -> UUID.fromString(registro.key());
        };
    }

    /**
     * Cada anulacion real se avisa una vez. La que viene despues de haber repuesto el recargo es otro hecho: con su propia
     * clave sale aunque ya se haya avisado la primera, y el «vuelve a quedar por pagar» atrasado ya no.
     */
    private static List<Aviso> deRecargoAnulado(JsonNode cuerpo, UUID agregado) {
        String tipo = "true".equals(cuerpo.path("porSuspension").asText())
                ? "RECARGO_ANULADO_POR_SUSPENSION"
                : "RECARGO_ANULADO";
        boolean otraVez = "true".equals(cuerpo.path("despuesDeReponer").asText());
        return deDinero(tipo, "usuarioId", "obligacionId", cuerpo, agregado).stream()
                .map(a -> otraVez ? new Aviso(tipo, a.usuarioId(), a.variables(), "RECARGO_ANULADO_OTRA_VEZ") : a)
                .toList();
    }

    /** Todos dicen cuando paso: el aviso se guarda aunque llegue tarde. */
    private static Aviso conFecha(Aviso aviso, Instant ocurridoEn) {
        Map<String, String> variables = new HashMap<>(aviso.variables());
        variables.put("fecha", VariablesDelAviso.fechaYHora(ocurridoEn));
        return new Aviso(aviso.tipo(), aviso.usuarioId(), variables, aviso.clave());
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

    /** Un hecho sin mas datos que de quien es: ni importe, ni quien falta. */
    private static List<Aviso> aSuPersona(String tipo, JsonNode cuerpo) {
        return cuerpo.hasNonNull("usuarioId")
                ? List.of(new Aviso(tipo, uuid(cuerpo, "usuarioId"), Map.of()))
                : List.of(); // el productor no sabe de quien es, o el evento es anterior al pacto: no se adivina
    }

    /** El pago que habia entrado sin poder aplicarse: quedo en la cuota o se devolvio. */
    private static List<Aviso> dePagoResuelto(JsonNode cuerpo) {
        return switch (texto(cuerpo, "resultado")) {
            case "APLICADO" -> aSuPersona("PAGO_APLICADO_DESPUES", cuerpo);
            case "DEVUELTO" -> aSuPersona("PAGO_DEVUELTO", cuerpo);
            default -> throw new IllegalArgumentException("resultado fuera del pacto");
        };
    }

    /** El grupo termino: a cada persona que seguia en el. Sin la lista (evento anterior al pacto) no se avisa a nadie. */
    private static List<Aviso> deCicloCerrado(JsonNode cuerpo) {
        List<Aviso> avisos = new ArrayList<>();
        cuerpo.path("usuarioIds")
                .forEach(id -> avisos.add(new Aviso("PASANAKU_TERMINADO", UUID.fromString(id.asText()), Map.of())));
        return avisos;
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
    static Instant ocurridoEn(ConsumerRecord<String, String> registro) {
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

    static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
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

    static String texto(JsonNode cuerpo, String campo) {
        String valor = cuerpo.path(campo).asText("");
        if (valor.isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return valor;
    }

    static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }
}
