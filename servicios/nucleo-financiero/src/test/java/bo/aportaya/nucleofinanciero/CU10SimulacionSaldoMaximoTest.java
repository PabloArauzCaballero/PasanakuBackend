package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SaldoMaximoDeBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S3.M3 · noveno escenario del banco, EXCEDE_SALDO_MAXIMO (decision C de Pablo, 2026-12-10): la recarga que dejaria el
 * saldo por encima del maximo se RECHAZA antes de cobrar (AP-CU10-02), sin acreditacion parcial. Hermana de
 * {@link CU10SimulacionEscenariosTest} (que llega al limite de 300 lineas): mismo banco programable y PostgreSQL real.
 *
 * <p>El maximo de esta prueba es SINTETICO (600.00 BOB): el valor real lo da Pablo y todavia no lo dio (regla 97.5.4).
 * Correcto: cabe y se acredita. Limite: justo en el maximo; con una orden pendiente vigente que ya lo ocupa.
 * Invalido: excede.
 */
class CU10SimulacionSaldoMaximoTest extends ConsultasDeRecargaParaPruebas {

    private ContextoSesion titular;
    private ContextoSesion sistema;
    private final BancoProgramable banco = new BancoProgramable();
    private RecargasConProveedor flujo;

    @BeforeEach
    void preparar() {
        dsl.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE estado = 'PENDIENTE'");
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("1000.00"), null);
        UUID usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        titular = contextoDe(usuario);
        sistema = ContextoSesion.deSistema(
                UUID.fromString("00000000-0000-4000-8000-000000000013"),
                new Traza(UUID.randomUUID().toString()));
        flujo = FlujosDePrueba.recargas(
                banco,
                new CotizarOperacion(new FlujosDePrueba.TarifaGratuita(), Reloj.delSistema(), false),
                SaldoMaximoDePrueba.recargaCon(new SaldoMaximoDeBilletera("600.00", "150000.00")));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private UUID pedir(String clave, String monto) {
        UUID orden = flujo.solicitar(
                        new SolicitudDeRecarga(
                                clave,
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        titular)
                .ordenRecargaId();
        banco.pendiente(orden, monto);
        return orden;
    }

    private CU10ConsultarRecargasPendientes replica() {
        return new CU10ConsultarRecargasPendientes(
                transaccion.getTransactionManager(),
                new Datos(dsl),
                new RecargasPorPreguntarRepositorio(),
                flujo,
                Reloj.delSistema(),
                10_000L);
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE cuenta_billetera_id = ?", cuenta);
    }

    private static void esAP_CU10_02(Throwable e) {
        assertThat(e).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU10-02");
    }

    @Test
    @DisplayName(
            "Dada una recarga que dejaría el saldo por encima del máximo · Cuando se solicita · Entonces se rechaza AP-CU10-02 ANTES de cobrar: sin orden, sin pedirle nada al banco y sin acreditación parcial")
    void excedeElSaldoMaximo() {
        // Correcto: 250 cabe bajo 600; el banco cobra y se acredita.
        UUID primera = pedir("esc-max-1", "250.00");
        banco.pagado(primera, "250.00");
        replica().consultar(sistema, 10);
        assertThat(saldo()).isEqualTo(250);
        int cobrosAntes = banco.cobrosSolicitados();
        int ordenesAntes = ordenes();

        // Invalido: 250 + 400 = 650 > 600. El rechazo sale ANTES de crear la orden y de hablar con el banco.
        assertThatThrownBy(() -> pedir("esc-max-2", "400.00")).satisfies(CU10SimulacionSaldoMaximoTest::esAP_CU10_02);
        assertThat(banco.cobrosSolicitados()).isEqualTo(cobrosAntes);
        assertThat(ordenes()).isEqualTo(ordenesAntes);
        // Sin acreditacion parcial: ni «hasta el tope» (350) ni nada; el saldo sigue en 250 y hay un solo credito.
        assertThat(saldo()).isEqualTo(250);
        assertThat(creditos()).isEqualTo(1);

        // Limite: justo en el maximo (250 + 350 = 600) NO lo excede.
        assertThatCode(() -> pedir("esc-max-3", "350.00")).doesNotThrowAnyException();
        // Limite: con esa orden pendiente y vigente, un centavo mas ya excede (lo prometido cuenta; sin esto, dos
        // recargas pedidas a la vez pasarian las dos y la segunda excederia al acreditarse).
        assertThatThrownBy(() -> pedir("esc-max-4", "0.01")).satisfies(CU10SimulacionSaldoMaximoTest::esAP_CU10_02);
        // Limite: reintentar la MISMA solicitud ya aceptada devuelve la misma orden y no vuelve a evaluar el tope.
        assertThatCode(() -> pedir("esc-max-3", "350.00")).doesNotThrowAnyException();
    }
}
