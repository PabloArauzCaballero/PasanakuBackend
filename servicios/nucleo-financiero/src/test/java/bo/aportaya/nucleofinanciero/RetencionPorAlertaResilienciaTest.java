package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRetirosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S5.M2 · Un retiro normal sale sin persona; uno con alerta queda retenido en revision con su motivo, y ese motivo
 * se persiste y se ve en la bandeja. Contra PostgreSQL real.
 */
class RetencionPorAlertaResilienciaTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private record Solicitante(UUID cuenta, UUID instrumento, ContextoSesion ctx) {}

    private Solicitante solicitante() {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", ESTANDAR, "MES", new BigDecimal("100000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("50000.00"));
        UUID instrumento = custodia.instrumentoDestino(usuario, true, true, null);
        return new Solicitante(cuenta, instrumento, contextoDe(usuario));
    }

    private EntradaRetiro entrada(Solicitante s, String clave, String monto, Optional<String> motivo) {
        return new EntradaRetiro(
                clave,
                s.cuenta(),
                bob(monto),
                bob("5.00"),
                s.instrumento(),
                true,
                true,
                motivo.isPresent(),
                Optional.empty(),
                motivo);
    }

    private String motivoGuardado(UUID orden) {
        return dsl.fetchOne("SELECT motivo_retencion FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }

    @Test
    @DisplayName("correcto · sin alerta: AUTORIZADA sin persona y sin motivo")
    void sinAlerta() {
        Solicitante s = solicitante();

        var salida = transaccion.execute(
                t -> retiroCU.solicitar(entrada(s, "ret-normal", "100.00", Optional.empty()), s.ctx()));

        assertThat(salida.estado()).isEqualTo("AUTORIZADA");
        assertThat(motivoGuardado(salida.ordenRetiroId())).isNull();
    }

    @Test
    @DisplayName(
            "limite · con alerta: EN_REVISION con el motivo guardado y visible en la bandeja; el reintento no duplica")
    void conAlerta() {
        Solicitante s = solicitante();

        var primera = transaccion.execute(t ->
                retiroCU.solicitar(entrada(s, "ret-alerta", "100.00", Optional.of("ALERTA_DE_MONITOREO")), s.ctx()));
        var repetida = transaccion.execute(t ->
                retiroCU.solicitar(entrada(s, "ret-alerta", "100.00", Optional.of("ALERTA_DE_MONITOREO")), s.ctx()));

        assertThat(primera.estado()).isEqualTo("EN_REVISION");
        assertThat(motivoGuardado(primera.ordenRetiroId())).isEqualTo("ALERTA_DE_MONITOREO");
        assertThat(repetida.ordenRetiroId()).isEqualTo(primera.ordenRetiroId());

        var bandeja = new BandejaDeRetiros(new Datos(dsl), new BandejaDeRetirosRepositorio());
        var aprobador = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        var pagina = transaccion.execute(t -> bandeja.enRevision(Optional.empty(), Optional.empty(), 25, aprobador));
        assertThat(pagina.items())
                .filteredOn(f -> f.ordenRetiroId().equals(primera.ordenRetiroId()))
                .singleElement()
                .satisfies(f -> assertThat(f.motivoRetencion()).contains("ALERTA_DE_MONITOREO"));
    }

    @Test
    @DisplayName("invalido · un motivo fuera del catalogo cerrado lo rechaza la base (CHECK), sin dejar orden")
    void motivoInvalido() {
        Solicitante s = solicitante();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(
                        t -> retiroCU.solicitar(entrada(s, "ret-mal", "100.00", Optional.of("PORQUE_SI")), s.ctx())))
                .isInstanceOf(RuntimeException.class);
        assertThat(dsl.fetchOne(
                                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE clave_idempotencia = 'ret-mal'")
                        .get(0, Integer.class))
                .isZero();
    }
}
