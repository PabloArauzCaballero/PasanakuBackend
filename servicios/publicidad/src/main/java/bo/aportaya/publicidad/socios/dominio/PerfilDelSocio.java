package bo.aportaya.publicidad.socios.dominio;

import java.util.List;
import java.util.UUID;

/** El perfil del socio para el portal (CU-146), sin dependencia de la base ni de la web. */
public record PerfilDelSocio(
        UUID socioId,
        String razonSocial,
        String nit,
        String matriculaSeprec,
        String domicilioLegal,
        boolean conRepresentante,
        String logoUrl,
        String descripcion,
        String rubro,
        String categoriaPrincipal,
        String emailContacto,
        String telefonoContacto,
        String estado) {

    /** Lo que identifica legalmente al socio: solo cambia por un expediente nuevo (CU-143), nunca desde el portal. */
    public static final List<String> PROTEGIDOS =
            List.of("numeroDocumento", "razonSocial", "matriculaSeprec", "domicilioLegal", "representanteLegalId");

    /** Lo que el ADMIN puede cambiar (lista blanca). {@code null} = sin cambio. */
    public record Cambios(
            String logoUrl,
            String descripcion,
            String rubro,
            String categoriaPrincipal,
            String emailContacto,
            String telefonoContacto) {}
}
