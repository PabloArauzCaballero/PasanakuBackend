package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarBancoPropio;
import bo.aportaya.nucleofinanciero.infraestructura.BancoPropioRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El banco de la empresa que se le entrega a erp, leido con el rol del servicio. */
class BancoPropioRepositorioTest extends BaseDeHechosDelErp {

    private final ConsultarBancoPropio consulta = new ConsultarBancoPropio(datos, new BancoPropioRepositorio(), 2000);

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(UUID.randomUUID(), rol, new Traza("prueba"));
    }

    @Test
    @DisplayName("un rango sin movimientos da el saldo arrastrado y ninguna linea")
    void rangoSinMovimientos() {
        var dia = LocalDate.of(1900, 1, 1);
        var banco = enSuTransaccion.execute(tx -> consulta.de("BOB", dia, dia, como("SERVICIO_ERP")));

        assertThat(banco.movimientos()).isEmpty();
        assertThat(banco.saldoInicial()).isEqualByComparingTo(banco.saldoFinal());
        assertThat(banco.truncado()).isFalse();
    }

    @Test
    @DisplayName("una persona no lo lee: es para el servicio del ERP")
    void soloElErp() {
        var dia = LocalDate.of(2026, 12, 1);
        assertThatThrownBy(() -> consulta.de("BOB", dia, dia, como("CONTABILIDAD")))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
