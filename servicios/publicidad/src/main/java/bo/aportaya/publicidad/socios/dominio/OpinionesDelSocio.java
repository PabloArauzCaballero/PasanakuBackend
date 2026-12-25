package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Reseñas, sugerencias y la analitica del socio para su portal (CU-150), sin dependencia de la base ni de la web. */
public final class OpinionesDelSocio {

    private OpinionesDelSocio() {}

    public record Resena(
            UUID id,
            UUID publicacionId,
            UUID socioId,
            int estrellasProducto,
            int estrellasSocio,
            String texto,
            boolean textoFiltrado,
            String estado,
            String respuesta,
            OffsetDateTime respondidaEn,
            OffsetDateTime creadaEn) {}

    public record Sugerencia(
            UUID id,
            UUID socioId,
            String tipo,
            int estrellas,
            String texto,
            boolean textoFiltrado,
            String estado,
            OffsetDateTime creadaEn) {}

    public record PuntoDeTendencia(LocalDate semana, CalificacionAgregada calificacion, int positivas, int negativas) {}

    public record TerminoFrecuente(String termino, String polaridad, int menciones) {}

    public record Analitica(
            LocalDate desde,
            LocalDate hasta,
            CalificacionAgregada socio,
            CalificacionAgregada productos,
            int positivas,
            int neutras,
            int negativas,
            List<PuntoDeTendencia> tendencia,
            List<TerminoFrecuente> terminos,
            int sugerenciasRecibidas,
            int sugerenciasSinLeer,
            CalificacionAgregada estrellasDeSugerencias,
            int ventasConfirmadas) {}
}
