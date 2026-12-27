package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion;
import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * dec9 lote5 (H3.S1.M1) · el saldo y los dias de mora de una obligacion, como los afirma aportes, contra PostgreSQL real y
 * con la identidad {@code SERVICIO_GARANTIA}: lo que lee garantia para declarar un incumplimiento sin que el cliente
 * afirme esos numeros. Datos sinteticos. Correcto (saldo generado y dias
 * contados desde el fin de la gracia), limite (obligacion inexistente es
 * vacio; obligacion pagada tiene saldo cero) e invalido (otra identidad de servicio).
 */
class CU67ObligacionParaDeclaracionTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ConsultarObligacionParaDeclaracion consulta() {
        return new ConsultarObligacionParaDeclaracion(
                new Datos(dsl), new RecaudoDiarioRepositorio(), Reloj.delSistema());
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "cuadre (correcto) · el saldo es esperado + recargo - pagado - condonado - cubierto y los dias corren desde el fin de la gracia")
    void saldoYDias() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", -5);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 250.00, monto_recargo = 40.00, estado = 'EN_MORA' WHERE id = ?",
                o.id());

        var salida = transaccion.execute(t -> consulta().de(o.id(), como("SERVICIO_GARANTIA")));

        assertThat(salida).isPresent();
        assertThat(salida.get().saldoPendiente()).isEqualByComparingTo("790.00");
        assertThat(salida.get().moneda()).isEqualTo("BOB");
        assertThat(salida.get().diasMora()).isEqualTo(5);
        assertThat(salida.get().finDeGracia())
                .isEqualTo(dslFixtura
                        .fetchOne("SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", o.id())
                        .get(0, java.time.LocalDate.class));
        assertThat(salida.get().grupoId()).isEqualTo(o.grupoId());
        assertThat(salida.get().participanteId()).isEqualTo(o.participanteId());
    }

    @Test
    @DisplayName("rechaza (limite) · una obligacion inexistente es vacio y una pagada tiene saldo cero")
    void inexistenteYPagada() {
        var o = fixtura.obligacion(fixtura.usuario(), "300.00", -1);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 300.00, estado = 'PAGADO' WHERE id = ?", o.id());

        java.util.Optional<ConsultarObligacionParaDeclaracion.Obligacion> ninguna =
                transaccion.execute(t -> consulta().de(UUID.randomUUID(), como("SERVICIO_GARANTIA")));
        assertThat(ninguna.isEmpty()).isTrue();
        var pagada = transaccion.execute(t -> consulta().de(o.id(), como("SERVICIO_GARANTIA")));
        assertThat(pagada.get().saldoPendiente()).isEqualByComparingTo("0.00");
        assertThat(pagada.get().diasMora()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza (limite) · una cuota anulada no debe nada, aunque su columna de saldo siga diciendo la cuota entera")
    void laQueSeAnulo() {
        var o = fixtura.obligacion(fixtura.usuario(), "300.00", -5);
        Boolean anulada = transaccion.execute(
                t -> new bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio().anular(dslFixtura, o.id()));
        assertThat(anulada).isTrue();
        assertThat(dslFixtura
                        .fetchOne("SELECT saldo_pendiente FROM aportes.obligacion_aporte WHERE id = ?", o.id())
                        .get(0, java.math.BigDecimal.class))
                .isEqualByComparingTo("300.00");

        assertThat(saldoQueSeInforma(o.id())).isEqualByComparingTo("0.00");
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} → {1}")
    @org.junit.jupiter.params.provider.CsvSource({
        "PENDIENTE, 300.00",
        "PAGADO_PARCIAL, 300.00",
        "VENCIDO, 300.00",
        "EN_MORA, 300.00",
        "ANULADO, 0.00",
        "EXONERADO, 0.00",
        "CONDONADO, 0.00",
        "CUBIERTO_POR_GARANTIA, 0.00",
        "PAGADO, 0.00",
        "PROGRAMADO, 0.00",
        "REPROGRAMADO, 0.00"
    })
    @DisplayName("cuadre (limite) · solo se informa saldo en los cuatro estados en que la cuota se debe")
    void soloLoQueSeDebe(String estado, String saldo) {
        var o = fixtura.obligacion(fixtura.usuario(), "300.00", -5);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = ? WHERE id = ?", estado, o.id());

        assertThat(saldoQueSeInforma(o.id())).isEqualByComparingTo(saldo);
    }

    private static java.math.BigDecimal saldoQueSeInforma(java.util.UUID obligacionId) {
        return transaccion
                .execute(t -> consulta().de(obligacionId, como("SERVICIO_GARANTIA")))
                .orElseThrow()
                .saldoPendiente();
    }

    @Test
    @DisplayName("rechaza (invalido) · otra identidad de servicio o una persona no lee la obligacion: AP-CU25-21")
    void otraIdentidad() {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        for (String rol : new String[] {"SERVICIO_ENTREGAS", "PARTICIPANTE", "ORGANIZADOR"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(o.id(), como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_GARANTIA");
        }
    }
}
