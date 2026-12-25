package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.List;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** ADR-093 · resenas y sugerencias con {@code svc_publicidad} y la sesion de la persona. */
class CU141CU142RolRealTest extends FixturaDeResenas {

    @BeforeEach
    void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_publicidad");
        var gestor = new DataSourceTransactionManager(fuente);
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        var resenas = new ResenaDeCompraRepositorio();
        var sugerencias = new SugerenciaAlSocioRepositorio();
        var compras = new CompraAAliadoRepositorio();
        var roles = new RolesDelSocio(new VinculosDelSocioRepositorio());
        cu141 = new CU141CalificarCompra(datos, resenas, sugerencias, compras, gestor, roles, Reloj.delSistema());
        cu142 = new CU142SugerirAlSocio(datos, sugerencias, resenas, compras, gestor, roles, Reloj.delSistema());
    }

    @Test
    @DisplayName("rls: quien compro califica, el negocio responde, otra persona la lee y la denuncia")
    void resenas() {
        UUID compra = compra(comprador, "PAGADA");
        UUID lectora = fixtura.usuario();

        var resena = calificar(compra, comprador, 5, 4, "Llego en fecha");
        var respondida = cu141.responder(resena.resenaId(), clave(), "Gracias por comprar", contextoDe(representante));
        var denuncia = cu141.denunciar(resena.resenaId(), clave(), "SPAM", null, contextoDe(lectora));

        assertThat(respondida.resenaId()).isEqualTo(resena.resenaId());
        assertThat(denuncia.resenaId()).isEqualTo(resena.resenaId());
        assertThat(cu141.deLaPublicacion(oferta, null, null, contextoDe(lectora))
                        .pagina()
                        .items())
                .hasSize(1);
        assertThat(cu141.delSocio(socio, null, null, contextoDe(lectora))
                        .pagina()
                        .items())
                .hasSize(1);
    }

    @Test
    @DisplayName("rechaza calificar una compra ajena, y responder desde otro negocio o con el vinculo revocado")
    void resenasAjenas() {
        UUID compra = compra(comprador, "PAGADA");
        UUID extrana = fixtura.usuario();
        UUID revocado = fixtura.usuario();
        representar(socio, revocado, "REVOCADO");
        UUID deOtroNegocio = otroSocio()[2];

        assertThatThrownBy(() -> calificar(compra, extrana, 1, 1, "No es mia")).isInstanceOf(NoEncontrado.class);
        var resena = calificar(compra, comprador, 5, 5, null);
        for (UUID ajeno : new UUID[] {extrana, revocado, deOtroNegocio, comprador}) {
            assertThatThrownBy(() -> cu141.responder(resena.resenaId(), clave(), "Hola", contextoDe(ajeno)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        }
    }

    @Test
    @DisplayName("rls: quien compro sugiere y ve lo suyo; el negocio lo lista y lo marca leido; un ajeno no")
    void sugerencias() {
        compra(comprador, "PAGADA");
        UUID extrana = fixtura.usuario();

        var mia = cu142.sugerir(socio, clave(), sugerencia("Mas variedad"), contextoDe(comprador));

        assertThat(cu142.mias(null, null, contextoDe(comprador)).items()).hasSize(1);
        assertThat(cu142.mias(null, null, contextoDe(extrana)).items()).isEmpty();
        assertThat(cu142.delSocio(socio, null, null, contextoDe(representante)).items())
                .hasSize(1);
        assertThatThrownBy(() -> cu142.delSocio(socio, null, null, contextoDe(extrana)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu142.marcarLeidas(socio, List.of(mia.sugerenciaId()), contextoDe(extrana)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThat(cu142.marcarLeidas(socio, List.of(mia.sugerenciaId()), contextoDe(representante)))
                .isEqualTo(1);
        assertThatThrownBy(() -> cu142.sugerir(socio, clave(), sugerencia("Sin comprar"), contextoDe(extrana)))
                .isInstanceOf(Conflicto.class);
    }
}
