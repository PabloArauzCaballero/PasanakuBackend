package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.socios.infraestructura.ProductosDelSocioRepositorio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 con CU-147 · que pasa con las compras mientras el negocio corrige el producto. */
class CU139CompraDeProductoCorregidoTest extends BaseDeCompras {

    private void corregir() {
        int corregidos = transaccion.execute(t -> new ProductosDelSocioRepositorio()
                .editarContenido(dsl, socio, oferta, "Titulo sin revisar", null, null));
        assertThat(corregidos).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: la compra que ya estaba retenida no cambia, y repetirla devuelve la misma")
    void retenidaAntes() {
        String clave = UUID.randomUUID().toString();
        var compra = comprar(clave, oferta, "120.00");

        corregir();

        assertThat(comprar(clave, oferta, "120.00").compraId()).isEqualTo(compra.compraId());
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.retenciones).hasSize(1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
        // Y se entrega y se paga sin esperar a moderacion.
        var pagada = cu139.confirmarEntrega(
                compra.compraId(),
                cu139.emitirCodigo(compra.compraId(), contextoDe(comprador)).codigo(),
                UUID.randomUUID().toString(),
                contextoDe(representante));
        assertThat(pagada.estado()).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "reintento: con núcleo caído y el producto corregido en el medio, la compra confirmada se completa una vez")
    void pendienteAntes() {
        nucleo.alRetener = BilleteraDeCompras.Resultado.NO_DISPONIBLE;
        String clave = UUID.randomUUID().toString();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(RuntimeException.class);

        corregir();
        nucleo.alRetener = BilleteraDeCompras.Resultado.HECHO;

        comprar(clave, oferta, "120.00");
        assertThat(estadoPorClave(clave)).isEqualTo("RETENIDA");
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una compra nueva mientras el producto está en revisión, sin reservar ni retener")
    void nuevaDurante() {
        corregir();

        assertThatThrownBy(() -> comprar(UUID.randomUUID().toString(), oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).startsWith("AP-CU139-"));

        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.retenciones).isEmpty();
    }
}
