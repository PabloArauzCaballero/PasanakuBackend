package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites.EntradaLimites;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-40 · lo que queda guardado de un rechazo. Solo se ve si la transaccion no se deshace: por eso {@code cabeDentroDe}. */
class CU40EventoDeRechazoTest extends BaseDeBilletera {

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    @Test
    @DisplayName("rechaza · cuando quien llama sigue adelante, el evento queda guardado y no lleva ningun importe")
    void elEventoNoLlevaImporte() {
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, "ESTANDAR", new BigDecimal("5000.00"));
        fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("437.29"), null);

        Boolean cabe = transaccion.execute(e -> limitesCU.cabeDentroDe(
                dsl,
                new EntradaLimites(cuenta, "RETIRO", Dinero.de("438.31", Moneda.BOB)),
                contextoDe(usuario),
                Instant.now()));

        assertThat(cabe).isFalse();
        var eventos = dslFixtura.fetch(
                "SELECT payload::text AS payload FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.limite_rechazo' AND agregado_id = ?",
                cuenta);
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).get("payload", String.class))
                .contains("\"concepto\"", "\"motivo\"")
                .doesNotContain("437", "438");
    }
}
