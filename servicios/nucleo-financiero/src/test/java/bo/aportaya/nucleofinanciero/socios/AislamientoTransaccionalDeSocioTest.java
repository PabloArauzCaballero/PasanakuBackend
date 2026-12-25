package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/**
 * Hallazgo H1 de la revision R0 de #636 · invariante 6 (ADR-022): ninguna llamada remota (publicidad, el step-up de
 * identidad) se hace con una transaccion de base abierta, porque retiene una conexion del pool mientras espera hasta
 * 2 s por salto y une el consumo del {@code jti} a la suerte del retiro.
 *
 * <p>Los casos de uso se envuelven en el MISMO {@link TransactionInterceptor} que Spring pone en produccion (con
 * {@link AnnotationTransactionAttributeSource}): si un metodo publico lleva {@code @Transactional}, la transaccion se
 * abre antes de la primera llamada remota y los dobles lo registran. Las pruebas del lote no lo veian porque arman los
 * casos de uso a mano, sin el proxy.
 */
class AislamientoTransaccionalDeSocioTest extends BaseDeRetiroDeSocio {

    @SuppressWarnings("unchecked")
    private <T> T comoEnProduccion(T casoDeUso) {
        var fabrica = new ProxyFactory(casoDeUso);
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice(new TransactionInterceptor(
                (TransactionManager) transaccion.getTransactionManager(), new AnnotationTransactionAttributeSource()));
        return (T) fabrica.getProxy();
    }

    @Test
    @DisplayName("invariante 6: consultar la billetera y sus movimientos pregunta a publicidad sin transaccion abierta")
    void billeteraSinTransaccion() {
        CU148ConsultarBilleteraDeSocio cu = comoEnProduccion(billeteraCU);

        var billetera = cu.consultar(socio, admin);
        cu.movimientos(socio, Optional.empty(), Optional.empty(), 10, Optional.empty(), admin);

        assertThat(billetera.saldo().disponible().monto()).isPositive();
        assertThat(representacion.consultas.get()).isEqualTo(2);
        assertThat(representacion.llamadaConTransaccion.get())
                .as("consultarRepresentacion con una transaccion abierta")
                .isFalse();
    }

    @Test
    @DisplayName(
            "invariante 6: registrar y consultar la cuenta del negocio pregunta a publicidad sin transaccion abierta")
    void cuentaSinTransaccion() {
        CU149CuentaDelNegocioDeSocio cu = comoEnProduccion(cuentaCU);

        var registrada = cu.registrar(
                socio,
                new EntradaCuenta(
                        "Banco Sintetico",
                        numeroSintetico(),
                        "Comercial Sintetica S.R.L.",
                        "1020304050",
                        STEP_UP_VALIDO),
                UUID.randomUUID().toString(),
                QuienOpera.PORTAL,
                "token-sintetico",
                admin);
        cu.consultar(socio, QuienOpera.PORTAL, admin);

        assertThat(registrada.estadoVerificacion()).isEqualTo("PENDIENTE");
        assertThat(representacion.llamadaConTransaccion.get())
                .as("consultarRepresentacion con una transaccion abierta")
                .isFalse();
        assertThat(datosDelSocio.llamadaConTransaccion.get())
                .as("razon social y NIT con una transaccion abierta")
                .isFalse();
        assertThat(stepUpConTransaccion.get())
                .as("step-up con una transaccion abierta")
                .isFalse();
    }

    @Test
    @DisplayName("invariante 6: retirar y listar retiros verifican rol y step-up sin transaccion abierta")
    void retiroSinTransaccion() {
        cuentaLista();
        CU149RetirarSaldoDelSocio cu = comoEnProduccion(retirosCU);
        representacion.llamadaConTransaccion.set(false);
        stepUpConTransaccion.set(false);

        var solicitado = cu.solicitar(
                socio,
                Dinero.de("100.00", Moneda.BOB),
                STEP_UP_VALIDO,
                UUID.randomUUID().toString(),
                false,
                admin);
        var pagina = cu.listar(socio, 10, Optional.empty(), admin);

        assertThat(pagina.items())
                .extracting(r -> r.ordenRetiroId())
                .contains(solicitado.salida().ordenRetiroId());
        assertThat(representacion.llamadaConTransaccion.get())
                .as("consultarRepresentacion con una transaccion abierta")
                .isFalse();
        assertThat(stepUpConTransaccion.get())
                .as("step-up con una transaccion abierta")
                .isFalse();
    }
}
