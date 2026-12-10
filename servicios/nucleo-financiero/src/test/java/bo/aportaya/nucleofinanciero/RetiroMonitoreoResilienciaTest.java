package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LecturaDeRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S5.M2 · El monitoreo decide si un retiro sale solo o queda retenido con su motivo.
 *
 * <p>Contra un DOBLE del puerto {@link MonitoreoDeRetiros} (la regla de Cumplimiento todavia no esta firmada,
 * regla 97.5.4): correcto (normal, sale sin persona), limite (justo en la regla, queda en revision con motivo) e
 * invalido (el monitoreo cae: el retiro no sale sin supervision). Lo verificado es el cableado contra PostgreSQL real;
 * la regla de verdad queda pendiente de la firma de Cumplimiento.
 */
class RetiroMonitoreoResilienciaTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";
    private static final BigDecimal LIMITE_DEL_DOBLE = new BigDecimal("500.00");

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private CU11RetirarSaldo conMonitoreo(MonitoreoDeRetiros monitoreo) {
        return new CU11RetirarSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                limitesCU,
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente,
                proveedorDeRetiro,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),
                new StepUpYaConfirmado(),
                monitoreo);
    }

    /** La regla del doble: desde 500.00 inclusive, alerta de VELOCIDAD_ALTA. */
    private static final MonitoreoDeRetiros REGLA =
            retiro -> retiro.monto().monto().compareTo(LIMITE_DEL_DOBLE) >= 0
                    ? Optional.of(new MonitoreoDeRetiros.Alerta("VELOCIDAD_ALTA"))
                    : Optional.empty();

    private record Escenario(UUID usuario, UUID cuenta, UUID instrumento, ContextoSesion ctx) {}

    private Escenario escenario() {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", ESTANDAR, "MES", new BigDecimal("100000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("2000.00"));
        UUID instrumento = custodia.instrumentoDestino(usuario, true, true, null);
        return new Escenario(usuario, cuenta, instrumento, contextoDe(usuario));
    }

    private SalidaRetiro pedir(CU11RetirarSaldo cu, Escenario e, String monto, String clave) {
        return transaccion.execute(t -> cu.solicitar(
                new EntradaRetiro(clave, e.cuenta(), bob(monto), bob("5.00"), e.instrumento(), true, true, false),
                e.ctx()));
    }

    private String motivo(UUID orden) {
        return dsl.fetchOne("SELECT motivo_retencion FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }

    @Test
    @DisplayName("correcto: un retiro normal sale AUTORIZADA, sin persona y sin motivo de retencion")
    void normalSaleSolo() {
        Escenario e = escenario();

        SalidaRetiro salida = pedir(conMonitoreo(REGLA), e, "100.00", "mon-1");

        assertThat(salida.estado()).isEqualTo("AUTORIZADA");
        assertThat(motivo(salida.ordenRetiroId())).isNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE id = ? AND NOT requiere_doble_aprobacion",
                        salida.ordenRetiroId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: justo en la regla queda EN_REVISION con su motivo, retenido el saldo y visible al aprobador")
    void enLaReglaQuedaRetenido() {
        Escenario e = escenario();

        SalidaRetiro salida = pedir(conMonitoreo(REGLA), e, "500.00", "mon-2");

        assertThat(salida.estado()).isEqualTo("EN_REVISION");
        assertThat(motivo(salida.ordenRetiroId())).isEqualTo("VELOCIDAD_ALTA");
        assertThat(contar(
                        "SELECT saldo_retenido::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", e.cuenta()))
                .isEqualTo(500);
        var lectura = new LecturaDeRetiroRepositorio().leer(dsl, salida.ordenRetiroId());
        assertThat(lectura).isPresent();
        assertThat(lectura.get().motivoRetencion()).isEqualTo("VELOCIDAD_ALTA");
        assertThat(lectura.get().requiereDobleAprobacion()).isTrue();
        // Un centavo menos que la regla, sale solo.
        SalidaRetiro debajo = pedir(conMonitoreo(REGLA), e, "499.99", "mon-3");
        assertThat(debajo.estado()).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("invalido: si el monitoreo cae, el retiro no sale sin supervision: nada escrito y el saldo intacto")
    void monitoreoCaidoFallaCerrado() {
        Escenario e = escenario();
        MonitoreoDeRetiros caido = retiro -> {
            throw new IllegalStateException("monitoreo no disponible");
        };

        assertThatThrownBy(() -> pedir(conMonitoreo(caido), e, "100.00", "mon-4"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        e.cuenta()))
                .isZero();
        assertThat(contar(
                        "SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                        e.cuenta()))
                .isEqualTo(2000);
    }
}
