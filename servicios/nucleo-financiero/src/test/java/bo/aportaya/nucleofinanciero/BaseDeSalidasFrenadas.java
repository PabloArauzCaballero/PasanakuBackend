package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.nucleofinanciero.aplicacion.CU11InstruirRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.PlazosDePersonas;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SalidasDePersonaRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;

/** Una persona con 1000 en su billetera y los caminos por los que ese dinero puede salir, con el rol del servicio. */
abstract class BaseDeSalidasFrenadas extends BaseDeAportes {

    static final OffsetDateTime AYER = OffsetDateTime.now().minusDays(1);

    Aporte a;
    UUID instrumento;

    @BeforeEach
    void personaConSaldo() {
        fixtura.limpiarBilleteras();
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        a = aporte("0.00");
        fixtura.acreditar(a.billetera(), new BigDecimal("1000.00"));
        instrumento = custodia.instrumentoDestino(a.usuario(), true, true, null);
    }

    /** Con {@code svc_nucleo_financiero} y sus politicas de fila, no con el dueño de la base. */
    static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    static AplicarSalidasDePersona casoDeUso() {
        var salidas = new SalidasDePersonaRepositorio();
        var plazos = new PlazosDePersonas(new Datos(dsl), salidas, new Outbox("nucleo_financiero"), Reloj.delSistema());
        return new AplicarSalidasDePersona(new Datos(dsl), salidas, plazos, Reloj.delSistema());
    }

    static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    static Resultado aplicar(UUID evento, UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        var caso = casoDeUso();
        return transaccion.execute(t -> caso.aplicar(new SalidasActualizadas(
                evento, UUID.randomUUID(), OrigenDeSalidas.CUMPLIMIENTO, persona, habilitadas, cuando)));
    }

    static Resultado aplicar(UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        return aplicar(UUID.randomUUID(), persona, habilitadas, cuando);
    }

    UUID pedirRetiro(String monto) {
        return comoServicio(() -> retiroCU.solicitar(
                        new EntradaRetiro(
                                UUID.randomUUID().toString(),
                                a.billetera(),
                                bob(monto),
                                bob("5.00"),
                                instrumento,
                                true,
                                true),
                        contextoDe(a.usuario())))
                .ordenRetiroId();
    }

    Object transferir(UUID quien, UUID desde, UUID hacia, String monto) {
        return comoServicio(() -> transferenciaCU.ejecutar(
                new EntradaTransferencia(
                        UUID.randomUUID().toString(),
                        desde,
                        hacia,
                        bob(monto),
                        "prueba",
                        Optional.empty(),
                        Optional.empty()),
                contextoDe(quien)));
    }

    Object apartar(String motivo) {
        return comoServicio(() -> retencionCU.retener(
                EntradaRetencion.simple(a.billetera(), bob("10.00"), motivo), contextoDe(a.usuario())));
    }

    static ErrorDeNegocio rechazo(ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        assertThat(e).as("se rechaza").isNotNull();
        return e;
    }

    String saldo() {
        return saldoDelLibro(a.billetera()).setScale(2).toPlainString();
    }

    UUID otraBilletera() {
        return fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
    }

    Object despachar(UUID orden) {
        return comoServicio(() -> instruirRetiro().preparar(orden, contextoDe(a.usuario())));
    }

    /** De una persona: a publicidad no se le pregunta nada y no hay liberacion que firmar. */
    private static CU11InstruirRetiro instruirRetiro() {
        var manager = transaccion.getTransactionManager();
        var frenos = new FrenoDelNegocio(
                new Datos(dsl),
                manager,
                new FrenoDeSocioRepositorio(),
                socio -> {
                    throw new IllegalStateException("el retiro de una persona no consulta el freno de un negocio");
                },
                Reloj.delSistema());
        var liberaciones = new LiberarRetiros(
                new Datos(dsl),
                manager,
                new RetirosPendientesRepositorio(),
                new BanderaDeRetirosDeSocio(false),
                (negocio, persona) -> {
                    throw new IllegalStateException("el retiro de una persona no se libera");
                },
                null);
        return new CU11InstruirRetiro(
                new Datos(dsl), new OrdenRetiroRepositorio(), frenos, liberaciones, Reloj.delSistema());
    }

    static String estadoDe(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }
}
