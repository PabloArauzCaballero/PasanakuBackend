package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.OpinionesDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.RespuestaDeResenaTransitoria;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** ADR-093 · el portal del negocio con {@code svc_publicidad} y la sesion real: cada quien ve y administra SU negocio. */
class CU145UsuariosDelSocioRolRealTest extends BaseDeSocios {

    private VentasDelSocio ventas;

    @BeforeEach
    void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_publicidad");
        var servicio = new TransaccionDeSocios(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new DataSourceTransactionManager(fuente));
        // cu145 y cambios ya entran con el rol real: los arma BaseDeSocios sobre ComoElServicio.conRol.
        cu150 = new CU150AnaliticaDelSocio(
                servicio,
                roles,
                new OpinionesDelSocioRepositorio(),
                new RespuestaDeResenaTransitoria(),
                Reloj.delSistema());
        ventas = new VentasDelSocio(servicio, roles);
    }

    @Test
    @DisplayName("rls: el operador da el primer acceso y el ADMIN invita, lista, cambia el rol y revoca en su negocio")
    void administraSuNegocio() {
        UUID socio = socioActivoConProducto();
        var primero = invitar(socio, "primera@ejemplo.bo", "ADMIN", ComoElServicio.operador(persona(usuario())), true);
        var admin = persona(primero.vinculo().usuarioId());

        var otra = invitar(socio, "segunda@ejemplo.bo", "VENTAS", admin, false).vinculo();

        assertThat(cu145.misSocios(admin))
                .singleElement()
                .satisfies(m -> assertThat(m.acceso().rol().name()).isEqualTo("ADMIN"));
        assertThat(cu145.listar(socio, admin, false, "10.0.0.8")).hasSize(2);
        assertThat(cambios.editar(socio, otra.id(), rol("ATENCION"), otra.version(), admin, false)
                        .vinculo()
                        .rol())
                .isEqualTo("ATENCION");
        assertThat(cambios.revocar(socio, otra.id(), UUID.randomUUID().toString(), admin, false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
        assertThatThrownBy(() -> cambios.revocar(
                        socio, primero.vinculo().id(), UUID.randomUUID().toString(), admin, false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-04"));
    }

    @Test
    @DisplayName("rls: el negocio ve todas sus ventas y su conteo, aunque quien mira tambien sea comprador")
    void veSusVentas() {
        UUID socio = socioActivoConProducto();
        UUID publicacion = productoSintetico(socio, "PUBLICADA", "APROBADA");
        UUID ventasUsr = vinculado(socio, "VENTAS");
        VentasDelSocioRepositorioTest.compra(socio, publicacion, "PAGADA", null, "45.00");
        UUID propia = VentasDelSocioRepositorioTest.compra(socio, publicacion, "PAGADA", null, "45.00");
        fixtura.execute("UPDATE publicidad.compra_a_aliado SET comprada_por = ? WHERE id = ?", ventasUsr, propia);

        assertThat(ventas.listar(socio, null, 50, null, persona(ventasUsr)).items())
                .hasSize(2);
        assertThat(cu150.ver(socio, null, null, persona(ventasUsr)).ventasConfirmadas())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza a otra persona, a otro negocio y a un vinculo revocado; VENTAS no administra")
    void rechazaAjenos() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID revocado = vinculado(socio, "ADMIN");
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?",
                revocado);
        UUID deOtroNegocio = vinculado(socioActivoConProducto(), "ADMIN");
        UUID vinculoDelAdmin = UUID.fromString(
                uno("SELECT id::text FROM publicidad.representante_socio_comercial WHERE usuario_id = ?", admin));

        for (UUID ajeno : new UUID[] {usuario(), deOtroNegocio, revocado}) {
            var sesion = persona(ajeno);
            assertThatThrownBy(() -> cu145.listar(socio, sesion, false, "10.0.0.8"))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
            assertThatThrownBy(() -> cambios.editar(socio, vinculoDelAdmin, rol("VENTAS"), 0, sesion, false))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
            assertThatThrownBy(() -> ventas.listar(socio, null, 50, null, sesion))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        }
        assertThat(cu145.misSocios(persona(revocado))).isEmpty();
        var soloVentas = persona(vinculado(socio, "VENTAS"));
        assertThatThrownBy(() -> cu145.listar(socio, soloVentas, false, "10.0.0.8"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-03"));
        assertThat(uno("SELECT rol FROM publicidad.representante_socio_comercial WHERE id = ?", vinculoDelAdmin))
                .isEqualTo("ADMIN");
    }

    private ApoyoDeUsuariosDelSocio.Usuario invitar(
            UUID socio, String correo, String rol, ContextoSesion quien, boolean operador) {
        return cu145.invitar(
                socio,
                new Invitado(correo, "Persona Prueba", null, null),
                rol(rol),
                UUID.randomUUID().toString(),
                quien,
                operador);
    }

    private static ContextoSesion persona(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }
}
