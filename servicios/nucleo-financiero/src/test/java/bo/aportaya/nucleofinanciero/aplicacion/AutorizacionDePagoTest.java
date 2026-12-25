package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La convivencia de versiones en los ambientes de prueba: que perdona cada interruptor y que no. */
class AutorizacionDePagoTest {

    private final SimpleMeterRegistry medidor = new SimpleMeterRegistry();
    private final ContextoSesion quien = ContextoSesion.de(
            UUID.randomUUID(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

    /** Un segundo factor que rechaza toda evidencia: lo que pase, paso por ausencia. */
    private AutorizacionDePago con(boolean transferencia, boolean compra) {
        return new AutorizacionDePago(
                (usuario, factor) -> false,
                new EvidenciaMfaConsumidaRepositorio(),
                Reloj.delSistema(),
                transferencia,
                compra,
                medidor);
    }

    private static LigaduraDeRetiro acto(Proposito p) {
        return new LigaduraDeRetiro(p, UUID.randomUUID(), UUID.randomUUID(), Dinero.de("10.00", Moneda.BOB), "c");
    }

    private String codigo(AutorizacionDePago a, Proposito p, String evidencia) {
        try {
            a.exigir(acto(p), Optional.ofNullable(evidencia), quien);
            return "pasa";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @ParameterizedTest(name = "{0} transferencia={1} compra={2}: sin evidencia {3}")
    @CsvSource({
        "PAGO_QR, false, false, AP-CU12-15",
        "TRANSFERENCIA, true, false, AP-CU12-15",
        "TRANSFERENCIA, false, true, pasa",
        "COMPRA, false, true, AP-CU13-12",
        "COMPRA, true, false, pasa"
    })
    @DisplayName("sin evidencia solo pasa el acto cuyo interruptor esta apagado; el pago por QR no tiene interruptor")
    void ausente(Proposito p, boolean transferencia, boolean compra, String esperado) {
        assertThat(codigo(con(transferencia, compra), p, null)).isEqualTo(esperado);
        assertThat(codigo(con(transferencia, compra), p, " ")).isEqualTo(esperado);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"PAGO_QR, AP-CU12-16", "TRANSFERENCIA, AP-CU12-16", "COMPRA, AP-CU13-13"})
    @DisplayName("una evidencia presente que no vale se rechaza aunque el interruptor este apagado")
    void presenteEInvalida(Proposito p, String esperado) {
        assertThat(codigo(con(false, false), p, "algo")).isEqualTo(esperado);
    }

    @Test
    @DisplayName("la metrica dice que acto tiene el interruptor apagado")
    void metrica() {
        con(false, true);

        assertThat(medidor.get("segundo_factor_exigido")
                        .tag("acto", "TRANSFERENCIA")
                        .gauge()
                        .value())
                .isZero();
        assertThat(medidor.get("segundo_factor_exigido")
                        .tag("acto", "COMPRA")
                        .gauge()
                        .value())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName("el permiso de un acto no se gasta en otro")
    void permisoAjeno() {
        var a = con(false, false);
        var permiso = a.exigir(acto(Proposito.TRANSFERENCIA), Optional.empty(), quien);

        assertThatThrownBy(() -> a.gastar(null, permiso, acto(Proposito.TRANSFERENCIA), quien))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
