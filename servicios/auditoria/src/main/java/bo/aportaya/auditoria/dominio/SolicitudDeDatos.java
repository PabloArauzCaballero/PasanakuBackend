package bo.aportaya.auditoria.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Un pedido sobre los datos personales de alguien (CU-07), tal como esta guardado.
 *
 * @param respuesta lo que lee la persona: siempre un texto de {@link RespuestaFija}
 * @param notaInterna lo que quiso dejar escrito quien contesto. La persona nunca la ve
 */
public record SolicitudDeDatos(
        UUID id,
        UUID titularId,
        String tipo,
        String descripcion,
        String estado,
        OffsetDateTime limite,
        OffsetDateTime recibidaEn,
        Optional<String> respuesta,
        Optional<String> notaInterna,
        Optional<OffsetDateTime> atendidaEn,
        Optional<LocalDate> ultimaActividad,
        Optional<Borrado> borrado) {

    public static final String RECIBIDA = "RECIBIDA";
    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String ATENDIDA = "ATENDIDA";
    public static final String PARCIAL = "PARCIAL";
    public static final String RECHAZADA = "RECHAZADA";

    private static final Set<String> ABIERTAS = Set.of(RECIBIDA, EN_PROCESO);

    /** Las dos firmas de un borrado: quien lo propone y, si ya firmo, quien lo confirma. */
    public record Borrado(
            UUID propuestoPor, OffsetDateTime propuestoEn, String motivo, Optional<OffsetDateTime> confirmadoEn) {}

    public boolean abierta() {
        return ABIERTAS.contains(estado);
    }

    public boolean esBorrado() {
        return TipoDeSolicitud.CANCELACION.name().equals(tipo);
    }

    /** Dos personas ya lo aprobaron. No quiere decir que ya se haya borrado. */
    public boolean borradoConfirmado() {
        return borrado.flatMap(Borrado::confirmadoEn).isPresent();
    }
}
