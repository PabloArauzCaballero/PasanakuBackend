package bo.aportaya.publicidad.socios.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Un producto del socio (publicacion + su pieza) para el portal (CU-147), sin dependencia de la base ni de la web. */
public record ProductoDelSocio(
        UUID publicacionId,
        String titulo,
        String texto,
        UUID piezaId,
        String claveImagen,
        BigDecimal precio,
        String moneda,
        Integer stock,
        int stockReservado,
        int entregaEstimadaDias,
        String categoria,
        String estado,
        String estadoModeracion,
        String motivoRechazo,
        OffsetDateTime vigenteHasta,
        OffsetDateTime creadaEn) {

    /** Brecha L1-B11: {@code pieza_creativa.url_recurso} es NOT NULL y el alta uno a uno llega sin imagen. */
    public static final String SIN_IMAGEN = "socios/sin-imagen";

    /** Los datos del alta o de la edicion; en la edicion, null = sin cambio. */
    public record Datos(
            String titulo,
            String texto,
            BigDecimal precio,
            Integer stock,
            Integer entregaEstimadaDias,
            String categoria,
            LocalDate vigenteHasta) {}
}
