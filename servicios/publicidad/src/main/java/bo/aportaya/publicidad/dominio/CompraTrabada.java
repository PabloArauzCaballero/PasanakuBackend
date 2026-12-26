package bo.aportaya.publicidad.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-139 · una compra con dinero apartado que alguien tiene que mirar. Sin nada de quien compro. */
public record CompraTrabada(
        UUID compraId,
        UUID socioId,
        String negocio,
        String paso,
        OffsetDateTime desde,
        int intentos,
        Optional<String> ultimoError,
        Optional<OffsetDateTime> proximoIntentoEn,
        boolean seReintentaSola) {

    /** Donde siguio la pagina anterior. */
    public record Desde(OffsetDateTime marca, UUID id) {}
}
