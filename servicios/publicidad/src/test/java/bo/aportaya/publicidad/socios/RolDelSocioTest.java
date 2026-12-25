package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L1.M0 · el rol por socio en tres niveles (regla 65): correcto (cada rol con sus capacidades), limite (vinculo sin rol,
 * operador que ademas es representante) e invalido (sin vinculo → 404, nunca 403). Datos SINTETICOS.
 */
class RolDelSocioTest {

    private static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-000000000001");
    private static final UUID PERSONA = UUID.fromString("5a000000-0000-4000-8000-0000000000a1");

    @Test
    @DisplayName("correcto: ATENCION no gestiona productos ni ve ventas, pero responde reseñas")
    void capacidadesDeAtencion() {
        assertThat(RolDelSocio.ATENCION.gestionaProductos()).isFalse();
        assertThat(RolDelSocio.ATENCION.veVentas()).isFalse();
        assertThat(RolDelSocio.ATENCION.respondeResenas()).isTrue();
        assertThat(RolDelSocio.ATENCION.administra()).isFalse();
    }

    @Test
    @DisplayName("correcto: VENTAS gestiona productos y ve ventas, pero no responde reseñas ni administra")
    void capacidadesDeVentas() {
        assertThat(RolDelSocio.VENTAS.gestionaProductos()).isTrue();
        assertThat(RolDelSocio.VENTAS.veVentas()).isTrue();
        assertThat(RolDelSocio.VENTAS.respondeResenas()).isFalse();
        assertThat(RolDelSocio.VENTAS.administra()).isFalse();
    }

    @Test
    @DisplayName("correcto: ADMIN y OPERADOR administran; OPERADOR no es un rol del portal")
    void capacidadesDeAdmin() {
        assertThat(RolDelSocio.ADMIN.administra()).isTrue();
        assertThat(RolDelSocio.OPERADOR.administra()).isTrue();
        assertThat(RolDelSocio.OPERADOR.esDelPortal()).isFalse();
        assertThat(RolDelSocio.ADMIN.esDelPortal()).isTrue();
    }

    @Test
    @DisplayName("limite: un vínculo sin rol (CU-139 previo) o con un rol desconocido no entra al portal")
    void vinculoSinRol() {
        assertThat(RolDelSocio.delVinculo(null)).isEmpty();
        assertThat(RolDelSocio.delVinculo("OPERADOR")).isEmpty();
        assertThat(RolDelSocio.delVinculo("ADMIN ")).contains(RolDelSocio.ADMIN);
    }

    @Test
    @DisplayName("limite: el operador que además representa al socio actúa con su rol del vínculo")
    void operadorQueRepresenta() {
        var roles = new RolesDelSocio(vinculos(Optional.of("VENTAS"), true));
        assertThat(roles.resolver(null, SOCIO, sesion(), true)).isEqualTo(RolDelSocio.VENTAS);
    }

    @Test
    @DisplayName("correcto: sin vínculo, el operador admitido por la ruta actúa como OPERADOR")
    void operadorAdmitido() {
        var roles = new RolesDelSocio(vinculos(Optional.empty(), true));
        assertThat(roles.resolver(null, SOCIO, sesion(), true)).isEqualTo(RolDelSocio.OPERADOR);
    }

    @Test
    @DisplayName("invalido: sin vínculo y ruta solo del portal → 404, nunca 403")
    void sinVinculo404() {
        var roles = new RolesDelSocio(vinculos(Optional.empty(), true));
        assertThatThrownBy(() -> roles.resolver(null, SOCIO, sesion(), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName("invalido: el operador sobre un socio que no existe → 404")
    void socioInexistente() {
        var roles = new RolesDelSocio(vinculos(Optional.empty(), false));
        assertThatThrownBy(() -> roles.resolver(null, SOCIO, sesion(), true))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName("invalido: el error del socio no acepta detalle nulo ni código nulo")
    void errorSinCodigo() {
        assertThatThrownBy(() -> new ErrorDeSocio(409, null, "x", Map.of())).isInstanceOf(NullPointerException.class);
        assertThat(ErrorDeSocio.rolInsuficiente("AP-CU147-04").estado()).isEqualTo(403);
    }

    private static ContextoSesion sesion() {
        return ContextoSesion.de(
                PERSONA, "ANUNCIANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Doble declarado del repositorio de vinculos: responde lo fijado, sin base. */
    private static VinculosDelSocioRepositorio vinculos(Optional<String> rol, boolean existe) {
        return new VinculosDelSocioRepositorio() {
            @Override
            public Optional<String> rolActivo(DSLContext dsl, UUID socioId, UUID usuarioId) {
                return rol;
            }

            @Override
            public boolean existeSocio(DSLContext dsl, UUID socioId) {
                return existe;
            }
        };
    }
}
