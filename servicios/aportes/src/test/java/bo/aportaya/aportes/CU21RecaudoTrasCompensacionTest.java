package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.LecturaDelRecaudoDelPeriodo;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-20b · R20-06: la compensacion de {@code nucleo_financiero.aporte_no_aplicado} (CU-21) devuelve la cuota a
 * pendiente y el recaudo que {@code aportes} informa a {@code entregas} vuelve a tener faltante. Esa compensacion corre
 * en paralelo con el aviso {@code periodo_recaudado}, asi que el fondeo antes de compensar es una carrera normal: lo
 * que la cierra es que CU-28 relea este mismo recaudo antes de emitir (R20-01).
 */
class CU21RecaudoTrasCompensacionTest extends BaseDeCompensacion {

    @Test
    @DisplayName(
            "Dado un período recaudado completo con un aporte de Bs 500 pagado con saldo · Cuando nucleo-financiero avisa que no lo pudo aplicar y se compensa · Entonces el recaudo que consulta entregas vuelve a informar faltante de Bs 500")
    void compensacionBajaElRecaudo() {
        Caso c = pagado("500.00", 10);
        UUID periodo = dsl.fetchOne("SELECT periodo_id FROM aportes.obligacion_aporte WHERE id = ?", c.obligacion())
                .get(0, UUID.class);
        var consulta = new ConsultarRecaudoDelPeriodo(
                new LecturaDelRecaudoDelPeriodo(new Datos(dsl), new RecaudoRepositorio()),
                MayorSinTope.DOBLE,
                Reloj.delSistema());

        var antes = transaccion.execute(t -> consulta.ejecutar(periodo, c.ctx()));
        assertThat(antes.recaudo().faltante())
                .as("antes de compensar el periodo esta recaudado")
                .isEqualTo(bob("0.00"));

        compensar(aviso(c));

        var despues = transaccion.execute(t -> consulta.ejecutar(periodo, c.ctx()));
        assertThat(despues.recaudo().confirmado()).isEqualTo(bob("0.00"));
        assertThat(despues.recaudo().faltante()).isEqualTo(bob("500.00"));
    }
}
