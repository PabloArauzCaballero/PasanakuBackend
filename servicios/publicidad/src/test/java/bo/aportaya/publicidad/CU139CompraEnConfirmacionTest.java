package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-139 · la billetera no contesto (corte, 401, 429, 5xx) y no se sabe si aparto el saldo (condicion 181). La compra queda en
 * confirmacion y se cierra sola preguntandole a nucleo. Nunca hay dos saldos apartados ni una compra rechazada con el suyo
 * apartado. PostgreSQL real; nucleo es el doble declarado.
 */
class CU139CompraEnConfirmacionTest extends BaseDeCompras {

    private final String clave = UUID.randomUUID().toString();

    private UUID sinRespuesta() {
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        assertThat(estadoPorClave(clave)).isEqualTo("PENDIENTE_RETENCION");
        assertThat(stockReservado(oferta)).isEqualTo(1);
        return idPorClave(clave);
    }

    private void pasan(Duration tiempo) {
        adelanto = adelanto.plus(tiempo);
        cu139.retomar(500);
    }

    @Test
    @DisplayName("compensa: el saldo se apartó y la respuesta se perdió; sin que nadie reintente, la compra sigue sola")
    void apartadaSinSaberlo() {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();

        pasan(Duration.ofMinutes(1));
        assertThat(estado(compra)).as("primero se le da tiempo a la persona").isEqualTo("PENDIENTE_RETENCION");
        pasan(Duration.ofMinutes(2));

        assertThat(estado(compra)).isEqualTo("RETENIDA");
        assertThat(nucleo.retenciones).hasSize(1);
        assertThat(nucleo.liberaciones).isEmpty();
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento en ráfaga con la billetera saturada o sin credencial: un solo saldo apartado y la compra no se cierra")
    void rafaga() {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();
        nucleo.retenerSinContestar = true; // la primera ya lo aparto; las siguientes chocan con un 429 o un 401
        IntStream.range(0, 20).forEach(i -> assertThat(sinRespuesta()).isEqualTo(compra));

        nucleo.retenerSinContestar = false;
        nucleo.apartaYSePierdeLaRespuesta = false;
        assertThat(comprar(clave, oferta, "120.00").estado()).isEqualTo("RETENIDA");
        assertThat(nucleo.retenciones).hasSize(1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "compensa: núcleo dice que no se apartó nada; la compra se cierra sin cargo y la unidad vuelve una vez")
    void nadaApartado() {
        nucleo.retenerSinContestar = true;
        UUID compra = sinRespuesta();
        nucleo.retenerSinContestar = false;

        pasan(Duration.ofMinutes(3));
        pasan(Duration.ofMinutes(3));

        assertThat(estado(compra)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.retenciones).isEmpty();
    }

    @Test
    @DisplayName(
            "compensa: el saldo ya se había devuelto cuando se pregunta; la compra se cierra y la unidad vuelve una vez")
    void yaDevuelta() {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();
        nucleo.devueltas.addAll(nucleo.retenciones.values());

        pasan(Duration.ofMinutes(3));

        assertThat(estado(compra)).isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza cerrar mientras núcleo no conteste la consulta, tampoco con un 404; queda en la lista de trabadas")
    void sinPoderPreguntar() {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();
        nucleo.consultaCaida = true;

        for (int i = 0; i < 4; i++) {
            pasan(Duration.ofMinutes(3));
        }
        assertThat(estado(compra)).isEqualTo("PENDIENTE_RETENCION");
        assertThat(stockReservado(oferta)).isEqualTo(1);
        assertThat(cu139.trabadas()).isPositive();

        nucleo.consultaCaida = false;
        pasan(Duration.ofMinutes(3));
        assertThat(estado(compra)).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "compensa: el pedido original llega a apartar cuando la compra ya se cerró: el saldo se devuelve en el momento")
    void llegaDespuesDeCerrada() {
        nucleo.enElMedio = () -> {
            nucleo.enElMedio = () -> {};
            pasan(Duration.ofMinutes(3)); // nucleo todavia no lo tiene: se cierra
            assertThat(estadoPorClave(clave)).isEqualTo("RECHAZADA");
        };
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));

        assertThat(nucleo.liberaciones).hasSize(1).containsAll(nucleo.retenciones.values());
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName("rechaza pagar si núcleo no aceptó la marca de la entrega: queda para una persona, con su código")
    void marcaRechazada() {
        var compra = comprar(clave, oferta, "120.00");
        nucleo.alMarcar = Resultado.RECHAZADA;
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThat(nucleo.clavesDePago).isEmpty();
        assertThat(estado(compra.compraId())).isEqualTo("PAGO_FALLIDO");
    }

    @Test
    @DisplayName("reintento justo antes de preguntar: ese pedido puede estar en vuelo, y la espera empieza de nuevo")
    void reintentoReciente() {
        nucleo.retenerSinContestar = true;
        UUID compra = sinRespuesta();
        adelanto = Duration.ofSeconds(110);
        sinRespuesta();
        nucleo.retenerSinContestar = false;

        pasan(Duration.ofSeconds(60));
        assertThat(estado(compra)).as("el ultimo pedido todavia puede apartar").isEqualTo("PENDIENTE_RETENCION");
        pasan(Duration.ofSeconds(70));
        assertThat(estado(compra)).isEqualTo("RECHAZADA");
    }
}
