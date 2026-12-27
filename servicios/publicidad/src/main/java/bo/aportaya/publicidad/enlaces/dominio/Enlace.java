package bo.aportaya.publicidad.enlaces.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Un enlace corto tal como esta guardado, con su propuesta pendiente si la hay. */
public record Enlace(
        UUID id,
        String codigo,
        String nombre,
        String destinoVigente,
        String estado,
        OffsetDateTime venceEn,
        int version,
        UUID creadoPor,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn,
        String sinApp,
        Optional<Propuesta> pendiente) {

    public static final String SIN_DESTINO = "SIN_DESTINO";
    public static final String ACTIVO = "ACTIVO";
    public static final String PAUSADO = "PAUSADO";
    public static final String VENCIDO = "VENCIDO";
    /** A donde va un telefono sin la app. En la base, vacio es WEB. */
    public static final String WEB = "WEB";

    public static final String TIENDA = "TIENDA";

    /** Lo que ve una persona: un enlace activo cuya fecha paso esta VENCIDO aunque nadie lo haya tocado. */
    public String situacion(OffsetDateTime ahora) {
        return ACTIVO.equals(estado) && venceEn != null && !ahora.isBefore(venceEn) ? VENCIDO : estado;
    }

    /** Un destino propuesto que todavia espera a otra persona. */
    public record Propuesta(
            UUID id, String destino, String anfitrion, String motivo, UUID propuestaPor, OffsetDateTime propuestaEn) {}

    /** Una fila del historial. */
    public record Cambio(
            UUID id,
            String accion,
            String antes,
            String despues,
            String motivo,
            UUID hechoPor,
            OffsetDateTime hechoEn) {}
}
