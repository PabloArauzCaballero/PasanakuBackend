package bo.aportaya.cumplimiento.cribados.dominio;

import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Lo que ve Cumplimiento para decidir sobre el cribado de una persona. No sale de ahi. */
public record CribadoDePersona(
        UUID cribadoId,
        String tipo,
        UUID usuarioId,
        Situacion situacion,
        String resultado,
        Optional<String> fuerza,
        boolean documentoComparado,
        int coincidencias,
        String versionesListas,
        boolean frenada,
        OffsetDateTime creadoEn,
        Optional<OffsetDateTime> resueltoEn,
        Optional<UUID> resueltoPor,
        Optional<String> fundamento) {

    public enum Situacion {
        POR_RESOLVER,
        /** Descartada, y todavia no la libero la segunda persona. */
        POR_LIBERAR,
        CERRADO
    }

    /** {@code fecha} vacia: la lista o la persona no la tienen. */
    public record ConLaLista(
            String nombreEnLista,
            DocumentoNormalizado.Comparacion documento,
            Optional<Boolean> mismaFecha,
            Cotejo.Fuerza fuerza) {}

    /** {@code nombre} y {@code coincidencias} vacios: una fuente no contesto; no es que no haya. */
    public record Detalle(
            CribadoDePersona cribado,
            Optional<String> nombre,
            Optional<List<ConLaLista>> coincidencias,
            boolean puedeResolver,
            boolean puedeLiberar) {}
}
