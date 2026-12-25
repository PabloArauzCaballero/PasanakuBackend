package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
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

    /** Lo que cada rol podia antes de los permisos por accion (1.4.0): la migracion no le quita nada a nadie. */
    @Test
    @DisplayName("correcto: las plantillas conservan lo que cada rol ya podía, y no dan lo que no podía")
    void plantillasEquivalentes() {
        assertThat(RolDelSocio.ADMIN.permisos()).containsExactlyInAnyOrder(PermisoDelSocio.values());
        assertThat(RolDelSocio.OPERADOR.permisos()).isEqualTo(RolDelSocio.ADMIN.permisos());
        assertThat(RolDelSocio.VENTAS.permisos())
                .contains(
                        PermisoDelSocio.PRODUCTOS_EDITAR,
                        PermisoDelSocio.PRODUCTOS_PUBLICAR,
                        PermisoDelSocio.VENTAS_VER,
                        PermisoDelSocio.VENTAS_ENTREGAR,
                        PermisoDelSocio.BILLETERA_VER,
                        PermisoDelSocio.RESENAS_VER,
                        PermisoDelSocio.ANALITICA_VER,
                        PermisoDelSocio.PERFIL_VER)
                .doesNotContain(
                        PermisoDelSocio.USUARIOS_ADMINISTRAR,
                        PermisoDelSocio.BILLETERA_RETIRAR,
                        PermisoDelSocio.RESENAS_RESPONDER,
                        PermisoDelSocio.PERFIL_EDITAR,
                        PermisoDelSocio.CHAT_ATENDER);
        assertThat(RolDelSocio.ATENCION.permisos())
                .contains(
                        PermisoDelSocio.RESENAS_RESPONDER,
                        PermisoDelSocio.CHAT_ATENDER,
                        PermisoDelSocio.ANALITICA_VER,
                        PermisoDelSocio.PERFIL_VER)
                .doesNotContain(
                        PermisoDelSocio.PRODUCTOS_VER,
                        PermisoDelSocio.VENTAS_VER,
                        PermisoDelSocio.VENTAS_ENTREGAR,
                        PermisoDelSocio.BILLETERA_VER,
                        PermisoDelSocio.USUARIOS_ADMINISTRAR);
        assertThat(RolDelSocio.A_MEDIDA.permisos()).isEmpty();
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
        assertThat(roles.resolver(null, SOCIO, sesion(), true).rol()).isEqualTo(RolDelSocio.VENTAS);
    }

    @Test
    @DisplayName("correcto: sin vínculo, el operador admitido por la ruta actúa como OPERADOR")
    void operadorAdmitido() {
        var roles = new RolesDelSocio(vinculos(Optional.empty(), true));
        assertThat(roles.resolver(null, SOCIO, sesion(), true).rol()).isEqualTo(RolDelSocio.OPERADOR);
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
            public Optional<AccesoDelSocio> acceso(DSLContext dsl, UUID socioId, UUID usuarioId) {
                return rol.flatMap(RolDelSocio::delVinculo).map(AccesoDelSocio::de);
            }

            @Override
            public boolean activoSinRol(DSLContext dsl, UUID socioId, UUID usuarioId) {
                return false;
            }

            @Override
            public boolean existeSocio(DSLContext dsl, UUID socioId) {
                return existe;
            }
        };
    }
}
