package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ImagenesDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-140, CU-139 y CU-147 · que negocio vende y que fotos salen. PostgreSQL real con el rol del servicio. */
class CU140SoloVerificadosTest extends BaseDeCompras {

    private final ImagenesDeLaTiendaRepositorio imagenes = new ImagenesDeLaTiendaRepositorio();

    private UUID pieza() {
        return dslFixtura
                .fetchOne("SELECT pieza_creativa_id FROM publicidad.publicacion_comercial WHERE id = ?", oferta)
                .get(0, UUID.class);
    }

    private boolean seVe(UUID pieza) {
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(contextoDe(comprador), d -> imagenes.publicada(d, pieza)
                        .isPresent()));
    }

    @Test
    @DisplayName("rechaza vender a un negocio ACTIVO sin su expediente aprobado: ni se muestra ni se le compra")
    void sinExpediente() {
        dslFixtura.execute("DELETE FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio);
        assertThatThrownBy(() -> comprar(UUID.randomUUID().toString(), oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-02"));
        assertThat(stockReservado(oferta)).isZero();
        boolean hayOferta = transaccion.execute(
                t -> new Datos(dsl).conContexto(contextoDe(comprador), d -> new CompraAAliadoRepositorio()
                        .ofertaALaVenta(d, oferta, OffsetDateTime.now())
                        .isPresent()));
        boolean hayPerfil = transaccion.execute(
                t -> new Datos(dsl).conContexto(contextoDe(comprador), d -> new PerfilDeSocioRepositorio()
                        .activo(d, socio)
                        .isPresent()));
        assertThat(hayOferta).isFalse();
        assertThat(hayPerfil).isFalse();
    }

    @Test
    @DisplayName("rechaza servir la foto de un producto RETIRADO o de un negocio SUSPENDIDO; la de uno en pausa sigue")
    void fotosDeLoQueYaNoEsta() {
        UUID pieza = pieza();
        assertThat(seVe(pieza)).isTrue();
        dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'PAUSADA' WHERE id = ?", oferta);
        assertThat(seVe(pieza)).isTrue();
        dslFixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        assertThat(seVe(pieza)).isFalse();
        dslFixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'ACTIVO' WHERE id = ?", socio);
        dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE id = ?", oferta);
        assertThat(seVe(pieza)).isFalse();
    }

    @Test
    @DisplayName("rls: el código de entrega y las claves de una compra no se leen con la sesión de quien compró")
    void codigosSoloDelSistema() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        codigoDe(compra);
        confirmar(compra, UUID.randomUUID().toString(), representante);
        for (String sql : new String[] {
            "SELECT count(*) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ?",
            "SELECT count(*) FROM publicidad.compra_a_aliado_operacion WHERE compra_a_aliado_id = ?"
        }) {
            assertThat(contar(sql, compra.compraId())).isPositive();
            for (UUID quien : new UUID[] {comprador, representante}) {
                int visibles = transaccion.execute(
                        t -> new Datos(dsl).conContexto(contextoDe(quien), d -> d.fetchOne(sql, compra.compraId())
                                .get(0, Integer.class)));
                assertThat(visibles).as(sql).isZero();
            }
        }
    }
}
