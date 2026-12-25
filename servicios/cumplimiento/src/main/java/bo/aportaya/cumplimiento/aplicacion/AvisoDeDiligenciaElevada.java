package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

/**
 * {@code cumplimiento.diligencia_elevada}: {@code nucleo-financiero} cambia con el los topes de la persona
 * (contratos/pactos/cumplimiento-nucleo-financiero-diligencia-elevada.json). Lo arman la aprobacion y la puesta al dia.
 *
 * <p>{@code elevadaEn} es cuando se DECIDIO, no cuando se publico: con el se ordenan dos decisiones de la misma persona que llegan
 * cruzadas, y volver a publicar una vieja no pisa una nueva.
 */
final class AvisoDeDiligenciaElevada {

    static final String TIPO = "cumplimiento.diligencia_elevada";

    private AvisoDeDiligenciaElevada() {}

    static EventoDominio evento(
            UUID diligenciaId,
            UUID usuarioId,
            String nivel,
            String riesgo,
            OffsetDateTime elevadaEn,
            UUID correlacion) {
        return new EventoDominio(
                TIPO,
                "debida_diligencia",
                diligenciaId,
                Map.of(
                        "usuarioId",
                        usuarioId.toString(),
                        "nivel",
                        nivel,
                        "nivelRiesgo",
                        riesgo,
                        "elevadaEn",
                        elevadaEn.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                correlacion);
    }
}
