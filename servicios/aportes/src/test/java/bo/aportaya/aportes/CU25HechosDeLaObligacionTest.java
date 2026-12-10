package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarHechosDeLaObligacion;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M2 (supuesto a confirmar con Pablo) · el saldo pendiente y los dias de mora los calcula el DUENO (aportes), contra
 * PostgreSQL real y con la identidad {@code SERVICIO_GARANTIA}. Tres niveles (regla 65): correcto (cuota vencida con dias
 * de mora y su saldo exacto); limite (el ultimo dia de gracia son 0 dias, saldada son 0 dias aunque haya vencido, el
 * saldo parcial descuenta lo pagado); invalido (otra identidad, una obligacion que no existe). Datos sinteticos.
 */
class CU25HechosDeLaObligacionTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private LocalDate finDeGracia(UUID obligacion) {
        return dslFixtura
                .fetchOne("SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, LocalDate.class);
    }

    /** La consulta con el reloj parado {@code dias} despues del fin de la gracia. */
    private java.util.Optional<ConsultarHechosDeLaObligacion.Hechos> hechos(UUID obligacion, int dias, String rol) {
        LocalDate hoy = finDeGracia(obligacion).plusDays(dias);
        var reloj = Reloj.fijo(ZonedDateTime.of(hoy, LocalTime.NOON, Reloj.ZONA).toInstant());
        var consulta = new ConsultarHechosDeLaObligacion(new Datos(dsl), new ObligacionRepositorio(), reloj);
        return transaccion.execute(t -> consulta.de(obligacion, como(rol)));
    }

    @Test
    @DisplayName("correcto: cuota impaga vencida hace 7 dias de gracia: saldo exacto y 7 dias de mora")
    void cuotaVencida() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);

        var h = hechos(o.id(), 7, "SERVICIO_GARANTIA").orElseThrow();

        assertThat(h.obligacionId()).isEqualTo(o.id());
        assertThat(h.grupoId()).isEqualTo(o.grupoId());
        assertThat(h.participanteId()).isEqualTo(o.participanteId());
        assertThat(h.saldoPendiente().monto()).isEqualByComparingTo("1000.00");
        assertThat(h.saldoPendiente().moneda().name()).isEqualTo("BOB");
        assertThat(h.diasMora()).isEqualTo(7);
    }

    @Test
    @DisplayName("limite: el ultimo dia de gracia son 0 dias, un dia despues 1; antes de la gracia tambien 0")
    void bordeDeLaGracia() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);

        assertThat(hechos(o.id(), -3, "SERVICIO_GARANTIA").orElseThrow().diasMora())
                .isZero();
        assertThat(hechos(o.id(), 0, "SERVICIO_GARANTIA").orElseThrow().diasMora())
                .isZero();
        assertThat(hechos(o.id(), 1, "SERVICIO_GARANTIA").orElseThrow().diasMora())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: pagada la cuota (saldo cero) los dias de mora son 0 aunque la gracia haya vencido")
    void saldada() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 1000.00, estado = 'PAGADO' WHERE id = ?", o.id());

        var h = hechos(o.id(), 30, "SERVICIO_GARANTIA").orElseThrow();

        assertThat(h.saldoPendiente().monto()).isEqualByComparingTo("0.00");
        assertThat(h.diasMora()).isZero();
    }

    @Test
    @DisplayName("limite: un pago parcial y un condonado descuentan del saldo; nunca queda negativo")
    void saldoParcial() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 600.00, monto_condonado = 150.25 WHERE id = ?",
                o.id());

        assertThat(hechos(o.id(), 2, "SERVICIO_GARANTIA")
                        .orElseThrow()
                        .saldoPendiente()
                        .monto())
                .isEqualByComparingTo("249.75");

        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET monto_pagado = 1200.00 WHERE id = ?", o.id());
        assertThat(hechos(o.id(), 2, "SERVICIO_GARANTIA")
                        .orElseThrow()
                        .saldoPendiente()
                        .monto())
                .isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("invalido: una obligacion que no existe es vacio (404 en la ruta)")
    void noExiste() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);
        var reloj = Reloj.delSistema();
        var consulta = new ConsultarHechosDeLaObligacion(new Datos(dsl), new ObligacionRepositorio(), reloj);

        java.util.Optional<ConsultarHechosDeLaObligacion.Hechos> hechos =
                transaccion.execute(t -> consulta.de(UUID.randomUUID(), como("SERVICIO_GARANTIA")));

        assertThat(hechos).isEmpty();
        assertThat(o.id()).isNotNull();
    }

    @Test
    @DisplayName("invalido: otra identidad (persona o servicio ajeno) no lee los hechos de una obligacion")
    void otraIdentidad() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);

        for (String rol : new String[] {"PARTICIPANTE", "SERVICIO_ENTREGAS", "CONTABILIDAD"}) {
            assertThatThrownBy(() -> hechos(o.id(), 3, rol))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_GARANTIA");
        }
    }
}
