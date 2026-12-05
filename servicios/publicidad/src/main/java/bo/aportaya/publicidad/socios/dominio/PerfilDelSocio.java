package bo.aportaya.publicidad.socios.dominio;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;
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

    /**
     * Lo que el ADMIN puede cambiar (lista blanca). {@code null} = sin cambio. El logo se sirve en la tienda y el portal:
     * solo {@code https} con host (ni {@code javascript:}, ni {@code data:}, ni {@code http:}); si no, 400 AP-VAL-01 con
     * {@code campo = logoUrl} (R0-641 #8).
     */
    public record Cambios(
            String logoUrl,
            String descripcion,
            String rubro,
            String categoriaPrincipal,
            String emailContacto,
            String telefonoContacto) {

        public Cambios {
            if (logoUrl != null && !esHttpsConHost(logoUrl)) {
                throw new ErrorDeSocio(
                        400, "AP-VAL-01", "El logo tiene que ser una direccion https.", Map.of("campo", "logoUrl"));
            }
        }

        private static boolean esHttpsConHost(String url) {
            try {
                URI u = new URI(url);
                return "https".equalsIgnoreCase(u.getScheme())
                        && u.getHost() != null
                        && !u.getHost().isBlank();
            } catch (URISyntaxException malFormada) {
                return false;
            }
        }
    }
}
