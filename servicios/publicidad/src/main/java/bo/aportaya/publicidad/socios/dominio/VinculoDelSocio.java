package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Un vinculo persona ↔ socio con lo que puede en el portal (CU-145), sin dependencia de la base ni de la web. */
public record VinculoDelSocio(
        UUID id,
        UUID socioId,
        UUID usuarioId,
        String rol,
        String estado,
        OffsetDateTime creadoEn,
        AccesoDelSocio acceso,
        int version) {

    public boolean activo() {
        return "ACTIVO".equals(estado);
    }

    /** Un socio que la persona representa, para {@code listarMisSocios}. */
    public record MiSocio(UUID socioId, String razonSocial, String logoUrl, String estado, AccesoDelSocio acceso) {}
}
