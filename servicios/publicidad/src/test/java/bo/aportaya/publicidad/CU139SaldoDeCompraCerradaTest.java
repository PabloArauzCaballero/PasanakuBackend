package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-139 · una compra cerrada sin cargo no puede dejar saldo apartado sin que nadie lo vea (P2 de R1): se vuelve a preguntar a
 * la hora y al dia, y lo que aparezca se devuelve con reintento. PostgreSQL real; nucleo es el doble declarado.
 */
class CU139SaldoDeCompraCerradaTest extends BaseDeCompras {

    private final String clave = UUID.randomUUID().toString();

    private void pasan(Duration tiempo) {
        adelanto = adelanto.plus(tiempo);
        cu139.retomar(500);
    }

    private UUID cerradaSinRespuesta() {
        nucleo.retenerSinContestar = true;
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        nucleo.retenerSinContestar = false;
        pasan(Duration.ofMinutes(3));
        UUID compra = idPorClave(clave);
        assertThat(estado(compra)).isEqualTo("RECHAZADA");
        return compra;
    }

    @Test
    @DisplayName(
            "compensa: el pedido viejo aparta el saldo después del cierre y nadie recibe la respuesta; a la hora se devuelve")
    void apartaTarde() {
        UUID compra = cerradaSinRespuesta();
        UUID retencion = nucleo.apartaTarde(compra);

        pasan(Duration.ofMinutes(50));
        assertThat(nucleo.liberaciones).as("todavía no se volvió a preguntar").isEmpty();
        pasan(Duration.ofMinutes(15));

        assertThat(nucleo.liberaciones).containsExactly(retencion);
        assertThat(estado(compra)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).as("la unidad ya había vuelto").isZero();
        pasan(Duration.ofDays(2));
        assertThat(nucleo.liberaciones).as("devuelto una vez").hasSize(1);
    }

    @Test
    @DisplayName("compensa: si aparece recién después de la primera hora, se devuelve al día")
    void apartaMuyTarde() {
        UUID compra = cerradaSinRespuesta();
        pasan(Duration.ofMinutes(65));
        UUID retencion = nucleo.apartaTarde(compra);
        pasan(Duration.ofHours(20));
        assertThat(nucleo.liberaciones).isEmpty();
        pasan(Duration.ofHours(4));
        assertThat(nucleo.liberaciones).containsExactly(retencion);
    }

    @Test
    @DisplayName(
            "reintento de la devolución: si falla, sigue probando y a los 10 minutos cuenta como trabada, hasta que sale")
    void devolucionQueFalla() {
        int antes = cu139.trabadas();
        UUID compra = cerradaSinRespuesta();
        UUID retencion = nucleo.apartaTarde(compra);
        nucleo.alLiberar = Resultado.NO_DISPONIBLE;
        pasan(Duration.ofMinutes(65));
        assertThat(cu139.trabadas()).as("recién aparece").isEqualTo(antes);
        pasan(Duration.ofMinutes(11));
        assertThat(cu139.trabadas()).isEqualTo(antes + 1);
        nucleo.alLiberar = Resultado.RECHAZADA;
        pasan(Duration.ofMinutes(2));
        assertThat(cu139.trabadas()).as("un rechazo tampoco la da por devuelta").isEqualTo(antes + 1);

        nucleo.alLiberar = Resultado.HECHO;
        pasan(Duration.ofMinutes(2));
        assertThat(cu139.trabadas()).isEqualTo(antes);
        int pedidas = nucleo.liberaciones.size();
        assertThat(nucleo.liberaciones).containsOnly(retencion);
        pasan(Duration.ofDays(2));
        assertThat(nucleo.liberaciones).hasSize(pedidas);
    }

    @Test
    @DisplayName("reintento: el pedido tardío sí contesta pero la devolución falla una vez; se vuelve a intentar sola")
    void contestaTardeYFallaLaDevolucion() {
        nucleo.enElMedio = () -> {
            nucleo.enElMedio = () -> {};
            pasan(Duration.ofMinutes(3));
            nucleo.alLiberar = Resultado.NO_DISPONIBLE;
        };
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThat(nucleo.liberaciones).hasSize(1);

        nucleo.alLiberar = Resultado.HECHO;
        pasan(Duration.ofMinutes(2));
        assertThat(nucleo.liberaciones)
                .hasSize(2)
                .containsOnly(nucleo.retenciones.values().iterator().next());
        pasan(Duration.ofDays(2));
        assertThat(nucleo.liberaciones).hasSize(2);
    }

    @Test
    @DisplayName(
            "compensa hasta un límite: sin saldo, se pregunta dos veces y se termina; sin respuesta de núcleo, no se da por hecha")
    void terminaDePreguntar() {
        UUID compra = cerradaSinRespuesta();
        nucleo.consultaCaida = true;
        pasan(Duration.ofMinutes(65));
        UUID retencion = nucleo.apartaTarde(compra);
        nucleo.consultaCaida = false;
        pasan(Duration.ofMinutes(2));
        assertThat(nucleo.liberaciones).containsExactly(retencion);

        UUID otra = segundaSinSaldo();
        pasan(Duration.ofHours(2));
        pasan(Duration.ofHours(25));
        nucleo.apartaTarde(otra);
        pasan(Duration.ofDays(1));
        assertThat(nucleo.liberaciones).as("pasado el día ya no se pregunta").hasSize(1);
    }

    @Test
    @DisplayName(
            "compensa: núcleo no contesta durante todo el plazo; la compra se cierra y se sigue preguntando hasta devolver el saldo")
    void nucleoMudoTodoElPlazo() {
        nucleo.retenerSinContestar = true;
        nucleo.consultaCaida = true;
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        nucleo.retenerSinContestar = false;
        pasan(Duration.ofDays(10));
        UUID compra = idPorClave(clave);
        assertThat(estado(compra)).isEqualTo("RECHAZADA");
        UUID retencion = nucleo.apartaTarde(compra);
        pasan(Duration.ofDays(5));
        assertThat(nucleo.liberaciones).as("sigue sin contestar").isEmpty();
        nucleo.consultaCaida = false;
        pasan(Duration.ofHours(12));
        assertThat(nucleo.liberaciones).containsExactly(retencion);
    }

    private UUID segundaSinSaldo() {
        String suClave = UUID.randomUUID().toString();
        nucleo.retenerSinContestar = true;
        assertThatThrownBy(() -> comprar(suClave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        nucleo.retenerSinContestar = false;
        pasan(Duration.ofMinutes(3));
        return idPorClave(suClave);
    }
}
