package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.ConsultarFlujoDeCaja;
import bo.aportaya.erp.infraestructura.PendientesDeCajaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El flujo de caja no se arma sin el saldo del mayor, y la consulta de pendientes corre con el rol de erp. */
class FlujoDeCajaRepositorioTest extends BaseDeErp {

    @Test
    @DisplayName("sin el mayor no se proyecta un saldo")
    void sinMayor() {
        var consulta =
                new ConsultarFlujoDeCaja(new Datos(dsl), new PendientesDeCajaRepositorio(), libro, DESPUES_DE_TODO);
        var quien = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> consulta.de("BOB", quien)))
                .isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    @DisplayName("los saldos pendientes salen mayores que cero")
    void pendientes() {
        var falta = transaccion.execute(t -> new PendientesDeCajaRepositorio().pendientes(dsl, "BOB"));

        assertThat(falta).allSatisfy(p -> assertThat(p.saldo().signum()).isPositive());
    }
}
