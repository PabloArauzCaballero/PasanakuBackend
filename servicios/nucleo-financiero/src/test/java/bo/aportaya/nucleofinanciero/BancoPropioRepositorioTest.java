package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarBancoPropio;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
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

    @Test
    @DisplayName("cuadre · la suma del mes no depende del tope de movimientos")
    void sumaPorMes() {
        String codigo = "1.1.04." + UUID.randomUUID().toString().substring(0, 6);
        logicas.put("BANCO_PROPIO", codigo);
        fixtura.cuentaDeMovimiento(codigo, "ACTIVO", "DEUDORA");
        mes(1, "ABIERTO");
        for (String monto : new String[] {"40.00", "2.50"}) {
            UUID pago = UUID.randomUUID();
            recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(3), monto, null));
            asentar(Tipo.PAGO_REGISTRADO, pago);
        }
        var repo = new BancoPropioRepositorio();

        var meses = enSuTransaccion.execute(
                tx -> datos.conContexto(como("SERVICIO_ERP"), dsl -> repo.porMes(dsl, "BOB", enero(1), enero(31))));
        var unaLinea = enSuTransaccion.execute(tx ->
                datos.conContexto(como("SERVICIO_ERP"), dsl -> repo.movimientos(dsl, "BOB", enero(1), enero(31), 1)));

        assertThat(unaLinea).hasSize(1);
        assertThat(meses).singleElement().satisfies(m -> {
            assertThat(m.mes()).isEqualTo(enero(1));
            assertThat(m.haber()).isEqualByComparingTo("42.50");
        });
    }
}
