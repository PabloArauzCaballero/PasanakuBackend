package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.OrdenDeRecarga.Accion;
import bo.aportaya.nucleofinanciero.dominio.OrdenDeRecarga.Desenlace;
import bo.aportaya.nucleofinanciero.dominio.OrdenDeRecarga.Solicitud;
import bo.aportaya.nucleofinanciero.dominio.OrdenDeRecarga.TipoDeDiscrepancia;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrdenDeRecargaTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID CUENTA = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 8, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime EXPIRA = AHORA.plusMinutes(10);
    private static final Dinero MAXIMO = bob("10000.00");

    private static Dinero bob(String m) {
        return Dinero.de(m, Moneda.BOB);
    }

    private static Solicitud solicitud(String monto) {
        return new Solicitud(CUENTA, bob(monto), bob(monto), Optional.empty(), "QR", Optional.empty());
    }

    private static OrdenDeRecarga pendiente() {
        return OrdenDeRecarga.abrir(ID, solicitud("250.00"), EXPIRA);
    }

    private static ConfirmacionDeRecarga pago(String monto, OffsetDateTime cuando) {
        return ConfirmacionDeRecarga.pagado(ID, bob(monto), UUID.randomUUID(), cuando);
    }

    private static Desenlace evaluar(OrdenDeRecarga o, ConfirmacionDeRecarga c, String saldo) {
        return o.evaluar(c, AHORA, bob(saldo), MAXIMO);
    }

    /** Evalua en un instante dado: el banco informa despues del pago, nunca antes. */
    private static Desenlace evaluarEn(OffsetDateTime ahora, OrdenDeRecarga o, ConfirmacionDeRecarga c, String saldo) {
        return o.evaluar(c, ahora, bob(saldo), MAXIMO);
    }

    @Test
    void abrirDejaLaOrdenPendiente() {
        assertThat(pendiente().estado()).isEqualTo(EstadoDeRecarga.PENDIENTE);
    }

    @Test
    @DisplayName("La misma clave con otro monto da AP-CU10-05; con la misma solicitud, no")
    void exigirMismaSolicitud() {
        pendiente().exigirMismaSolicitud(solicitud("250.00"));
        assertThatThrownBy(() -> pendiente().exigirMismaSolicitud(solicitud("251.00")))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otra solicitud");
    }

    @Test
    void unImporteCeroONegativoNoSeAbre() {
        assertThatThrownBy(() -> OrdenDeRecarga.abrir(ID, solicitud("0.00"), EXPIRA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pagadoCorrectoAcredita() {
        assertThat(evaluar(pendiente(), pago("250.00", AHORA.minusSeconds(5)), "0.00")
                        .accion())
                .isEqualTo(Accion.ACREDITAR);
    }

    @Test
    void pagadoUnSegundoAntesDeExpirarAcredita() {
        assertThat(evaluarEn(EXPIRA, pendiente(), pago("250.00", EXPIRA.minusSeconds(1)), "0.00")
                        .accion())
                .isEqualTo(Accion.ACREDITAR);
    }

    @Test
    void pendienteYRechazadoDelBancoSeTraducen() {
        assertThat(evaluar(pendiente(), ConfirmacionDeRecarga.pendiente(ID), "0.00")
                        .accion())
                .isEqualTo(Accion.SIGUE_PENDIENTE);
        assertThat(evaluar(pendiente(), ConfirmacionDeRecarga.rechazado(ID, "x"), "0.00")
                        .accion())
                .isEqualTo(Accion.RECHAZAR);
    }

    @Test
    void montoDistintoEsDiscrepanciaYNoAcredita() {
        var d = evaluar(pendiente(), pago("249.99", AHORA.minusSeconds(5)), "0.00");
        assertThat(d.accion()).isEqualTo(Accion.DISCREPANCIA);
        assertThat(d.tipo()).contains(TipoDeDiscrepancia.MONTO_DISTINTO);
    }

    @Test
    void otraMonedaEsMontoDistinto() {
        var usd = ConfirmacionDeRecarga.pagado(
                ID, Dinero.de("250.00", Moneda.USD), UUID.randomUUID(), AHORA.minusSeconds(5));
        assertThat(evaluar(pendiente(), usd, "0.00").tipo()).contains(TipoDeDiscrepancia.MONTO_DISTINTO);
    }

    @Test
    void pagadoEnElInstanteDeExpirarOMasTardeEsVencido() {
        assertThat(evaluarEn(EXPIRA, pendiente(), pago("250.00", EXPIRA), "0.00")
                        .tipo())
                .contains(TipoDeDiscrepancia.PAGADO_VENCIDO);
        var tarde = new OrdenDeRecarga(
                ID,
                CUENTA,
                bob("250.00"),
                bob("250.00"),
                EstadoDeRecarga.EXPIRADA,
                EXPIRA,
                Optional.empty(),
                "QR",
                Optional.empty());
        assertThat(evaluarEn(EXPIRA.plusMinutes(2), tarde, pago("250.00", EXPIRA.plusMinutes(1)), "0.00")
                        .tipo())
                .contains(TipoDeDiscrepancia.PAGADO_VENCIDO);
    }

    @Test
    void excederElSaldoMaximoEsDiscrepanciaPeroJustoEnElTopeAcredita() {
        assertThat(evaluar(pendiente(), pago("250.00", AHORA), "9750.00").accion())
                .isEqualTo(Accion.ACREDITAR);
        var d = evaluar(pendiente(), pago("250.00", AHORA), "9750.01");
        assertThat(d.tipo()).contains(TipoDeDiscrepancia.EXCEDE_SALDO_MAXIMO);
    }

    @Test
    void unaRespuestaConOtraReferenciaOFechaDelFuturoEsInvalida() {
        var otra = ConfirmacionDeRecarga.pagado(UUID.randomUUID(), bob("250.00"), UUID.randomUUID(), AHORA);
        assertThat(evaluar(pendiente(), otra, "0.00").tipo()).contains(TipoDeDiscrepancia.RESPUESTA_INVALIDA);
        assertThat(evaluar(pendiente(), pago("250.00", AHORA.plusMinutes(5)), "0.00")
                        .tipo())
                .contains(TipoDeDiscrepancia.RESPUESTA_INVALIDA);
    }

    @Test
    void unaOrdenYaAcreditadaNoSeAcreditaDeNuevo() {
        var acreditada = new OrdenDeRecarga(
                ID,
                CUENTA,
                bob("250.00"),
                bob("250.00"),
                EstadoDeRecarga.ACREDITADA,
                EXPIRA,
                Optional.empty(),
                "QR",
                Optional.empty());
        assertThat(evaluar(acreditada, pago("250.00", AHORA), "0.00").accion()).isEqualTo(Accion.YA_ACREDITADA);
    }

    /** Propiedad: de todas las combinaciones, ACREDITAR solo sale de PENDIENTE + PAGADO sano. */
    @Test
    void acreditarSoloSaleDeUnaOrdenPendienteConPagoSano() {
        var pagos = new ConfirmacionDeRecarga[] {
            pago("250.00", AHORA.minusSeconds(1)),
            pago("1.00", AHORA.minusSeconds(1)),
            pago("250.00", EXPIRA.plusSeconds(1)),
            ConfirmacionDeRecarga.pendiente(ID),
            ConfirmacionDeRecarga.rechazado(ID, null)
        };
        for (var estado : EstadoDeRecarga.values()) {
            var orden = new OrdenDeRecarga(
                    ID, CUENTA, bob("250.00"), bob("250.00"), estado, EXPIRA, Optional.empty(), "QR", Optional.empty());
            for (var p : pagos) {
                var d = orden.evaluar(p, AHORA, bob("0.00"), MAXIMO);
                boolean sano = estado == EstadoDeRecarga.PENDIENTE && p == pagos[0];
                assertThat(d.accion() == Accion.ACREDITAR)
                        .as("%s / %s", estado, p.estado())
                        .isEqualTo(sano);
                assertThat(orden.evaluar(p, AHORA, bob("0.00"), MAXIMO)).isEqualTo(d);
            }
        }
    }
}
