package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Un vinculo persona ↔ socio con su rol en el portal (CU-145), sin dependencia de la base ni de la web. */
public record VinculoDelSocio(
        UUID id, UUID socioId, UUID usuarioId, String rol, String estado, OffsetDateTime creadoEn) {

    /** Un socio que la persona representa, para {@code listarMisSocios}. */
    public record MiSocio(UUID socioId, String razonSocial, String logoUrl, String estado, String rol) {}
}
