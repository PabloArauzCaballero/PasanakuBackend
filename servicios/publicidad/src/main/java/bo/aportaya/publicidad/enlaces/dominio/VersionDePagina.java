package bo.aportaya.publicidad.enlaces.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** La foto de una pagina en el momento en que se pidio publicarla. No se edita (R-ENL-05). */
public record VersionDePagina(
        UUID id,
        UUID paginaId,
        int numero,
        String estado,
        String via,
        Integer restauradaDe,
        List<Bloque> bloques,
        UUID propuestaPor,
        OffsetDateTime propuestaEn,
        UUID resueltaPor,
        OffsetDateTime resueltaEn,
        String motivoDecision) {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String PUBLICADA = "PUBLICADA";
    public static final String RECHAZADA = "RECHAZADA";
    public static final String REEMPLAZADA = "REEMPLAZADA";
    public static final String LISTA_PERMITIDA = "LISTA_PERMITIDA";
    public static final String OTRA_PERSONA = "OTRA_PERSONA";
}
