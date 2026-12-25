package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H2.S5.M1 (CU-148): la retencion de una compra en la tienda guarda su socio; con otro motivo, AP-CU13-05. */
class CU148RetencionConSocioTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "cuadre de la fila: COMPRA_A_ALIADO con socio guarda socio_comercial_id en la fila y en la lectura del repositorio")
    void guardaElSocio() {
        UUID persona = usuario();
        UUID cuenta = billetera(persona, "300.00");
        UUID socio = UUID.randomUUID();

        UUID retencion = retenerCompra(persona, cuenta, "120.00", UUID.randomUUID(), Optional.of(socio));

        UUID guardado = dslFixtura
                .fetchOne("SELECT socio_comercial_id FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion)
                .get(0, UUID.class);
        assertThat(guardado).isEqualTo(socio);
        var leida = transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        ComoElServicio.operador(contextoDe(persona)),
                        d -> new RetencionRepositorio().ver(d, retencion).orElseThrow()));
        assertThat(leida.socioComercialId()).contains(socio);
        assertThat(saldoDelLibro(cuenta)).isEqualByComparingTo("180.00");
    }

    @Test
    @DisplayName(
            "reintento: sin socio (forma 1.9.0) la fila queda con socio NULL y la misma clave repite sin otra retencion")
    void sinSocioComoAntes() {
        UUID persona = usuario();
        UUID cuenta = billetera(persona, "300.00");
        UUID compra = UUID.randomUUID();

        UUID primera = retenerCompra(persona, cuenta, "50.00", compra, Optional.empty());
        UUID segunda = retenerCompra(persona, cuenta, "50.00", compra, Optional.empty());

        assertThat(segunda).isEqualTo(primera);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE id = ? AND socio_comercial_id IS NULL",
                        primera))
                .isEqualTo(1);
        assertThat(saldoDelLibro(cuenta)).isEqualByComparingTo("250.00");
        System.out.println("IDEMPOTENCIA | retencion sin socio repetida con la misma clave -> mismo id " + primera
                + " | retenciones de la cuenta = "
                + contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuenta));
    }

    @Test
    @DisplayName("rechaza la misma clave con OTRO socio: es otra peticion (la huella incluye al socio)")
    void mismaClaveOtroSocio() {
        UUID persona = usuario();
        UUID cuenta = billetera(persona, "300.00");
        UUID compra = UUID.randomUUID();
        retenerCompra(persona, cuenta, "40.00", compra, Optional.of(UUID.randomUUID()));

        assertThatThrownBy(() -> retenerCompra(persona, cuenta, "40.00", compra, Optional.of(UUID.randomUUID())))
                .isInstanceOf(RuntimeException.class);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?", cuenta))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un socio con otro motivo (INVERSION_VOLUNTARIA) → AP-CU13-05 y nada retenido")
    void otroMotivoConSocio() {
        UUID persona = usuario();
        UUID cuenta = billetera(persona, "300.00");

        assertThatThrownBy(() -> transaccion.execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                cuenta,
                                Dinero.de("10.00", Moneda.BOB),
                                "INVERSION_VOLUNTARIA",
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of(UUID.randomUUID())),
                        "otro-" + UUID.randomUUID(),
                        contextoDe(persona))))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?", cuenta))
                .isZero();
        assertThat(saldoDelLibro(cuenta)).isEqualByComparingTo("300.00");
    }
}
