package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.socios.aplicacion.EntregasDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-160 por la ruta del portal: quien del negocio puede confirmar. PostgreSQL real, rol del servicio, doble de nucleo. */
class CU160QuienConfirmaTest extends BaseDeCompras {

    private EntregasDelSocio entregas;

    @BeforeEach
    void prepararCaso() {
        var tx = new TransaccionDeSocios(new Datos(dsl), transaccion.getTransactionManager());
        var roles = new RolesDelSocio(new VinculosDelSocioRepositorio());
        entregas = new EntregasDelSocio(cu139, new VentasDelSocio(tx, roles), roles);
    }

    private UUID miembro(UUID socioId, String rol) {
        UUID u = fixtura.usuario();
        dslFixtura.execute(
                "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (?, ?, 'ACTIVO', ?, ?)",
                socioId,
                u,
                rol,
                u);
        return u;
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    @Test
    @DisplayName(
            "Dado un usuario de otro negocio o con rol ATENCION · Cuando intenta confirmar la entrega con el código correcto · Entonces recibe 404 o 403 y el código sigue sin usar")
    void ajenos() {
        Vista compra = comprar(clave(), oferta, "120.00");
        String codigo = codigoDe(compra);
        UUID otroSocio = fixtura.socio("ACTIVO");
        UUID ajeno = miembro(otroSocio, "ADMIN");
        for (var caso : Map.of(ajeno, 404, miembro(socio, "ATENCION"), 403, comprador, 404)
                .entrySet()) {
            assertThatThrownBy(() ->
                            entregas.confirmar(socio, compra.compraId(), codigo, clave(), contextoDe(caso.getKey())))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(caso.getValue()));
        }
        // Por la ruta de SU negocio tampoco: la compra no es de ahi.
        assertThatThrownBy(() -> entregas.confirmar(otroSocio, compra.compraId(), codigo, clave(), contextoDe(ajeno)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ? AND usado_en IS NULL AND intentos = 0",
                        compra.compraId()))
                .isEqualTo(1);
        assertThat(nucleo.pagos).isEmpty();
        assertThat(entregas.confirmar(socio, compra.compraId(), codigo, clave(), contextoDe(miembro(socio, "VENTAS")))
                        .estado())
                .isEqualTo("PAGADA");
    }
}
