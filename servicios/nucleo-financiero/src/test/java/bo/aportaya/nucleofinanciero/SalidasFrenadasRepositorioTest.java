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
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes;
import bo.aportaya.nucleofinanciero.aplicacion.PlazosDePersonas;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SalidasDePersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 125 · de la billetera de una persona frenada no sale dinero por ningun camino, lo que entra entra, y el rechazo es el
 * mismo que el de una cuenta que no opera. Contra la base real y con el
 * rol del servicio.
 */
class SalidasFrenadasRepositorioTest extends BaseDeAportes {

    private static final OffsetDateTime AYER = OffsetDateTime.now().minusDays(1);

    private Aporte a;
    private UUID instrumento;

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
    private static <T> T comoServicio(java.util.function.Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    private static AplicarSalidasDePersona casoDeUso() {
        var salidas = new SalidasDePersonaRepositorio();
        var plazos = new PlazosDePersonas(new Datos(dsl), salidas, new Outbox("nucleo_financiero"), Reloj.delSistema());
        return new AplicarSalidasDePersona(new Datos(dsl), salidas, plazos, Reloj.delSistema());
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static Resultado aplicar(UUID evento, UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        var caso = casoDeUso();
        return transaccion.execute(
                t -> caso.aplicar(new SalidasActualizadas(evento, UUID.randomUUID(), persona, habilitadas, cuando)));
    }

    private static Resultado aplicar(UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        return aplicar(UUID.randomUUID(), persona, habilitadas, cuando);
    }

    private UUID pedirRetiro(String monto) {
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

    private Object transferir(UUID quien, UUID desde, UUID hacia, String monto) {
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

    private Object apartar(String motivo) {
        return comoServicio(() -> retencionCU.retener(
                EntradaRetencion.simple(a.billetera(), bob("10.00"), motivo), contextoDe(a.usuario())));
    }

    private static ErrorDeNegocio rechazo(ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        assertThat(e).as("se rechaza").isNotNull();
        return e;
    }

    private String saldo() {
        return saldoDelLibro(a.billetera()).setScale(2).toPlainString();
    }

    private UUID otraBilletera() {
        return fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
    }

    @Test
    @DisplayName("frenada: ni retiro, ni transferencia, ni compra, ni inversion, ni cuota; el saldo queda igual")
    void nadaSale() {
        aplicar(a.usuario(), false, AYER);

        assertThat(rechazo(() -> pedirRetiro("100.00")).codigo().valor()).isEqualTo("AP-CU11-22");
        UUID otra = otraBilletera();
        assertThat(rechazo(() -> transferir(a.usuario(), a.billetera(), otra, "100.00"))
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU12-03");
        for (String motivo : List.of("INVERSION_VOLUNTARIA", "COMPRA_EN_MERCADO", "APORTE_PROGRAMADO")) {
            assertThat(rechazo(() -> apartar(motivo)).codigo().valor())
                    .as(motivo)
                    .isEqualTo("AP-CU13-20");
        }
        var cuota = cobrado(a, "100.00", "BOB", "BILLETERA_MOVIL");
        assertThat(comoServicio(() -> procesar(cuota)).resultado())
                .isEqualTo(ConsumoDeAportes.Resultado.RECHAZADO_POR_CUENTA);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.aporte_no_aplicado' AND agregado_id = ?
                           AND payload ->> 'motivo' = 'CUENTA_NO_DISPONIBLE'
                        """,
                        a.obligacion()))
                .isEqualTo(1);
        assertThat(saldo()).isEqualTo("1000.00");
    }

    @Test
    @DisplayName("lo que entra, entra; y al levantarlo todo vuelve a salir")
    void entraYSeLevanta() {
        aplicar(a.usuario(), false, AYER);
        UUID quienPaga = fixtura.usuario();
        UUID otra = fixtura.billetera(quienPaga, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(otra, new BigDecimal("300.00"));
        transferir(quienPaga, otra, a.billetera(), "250.00");
        assertThat(saldo()).isEqualTo("1250.00");

        aplicar(a.usuario(), true, AYER.plusHours(1));
        transferir(a.usuario(), a.billetera(), otra, "200.00");
        assertThat(saldo()).isEqualTo("1050.00");
        assertThat(pedirRetiro("100.00")).isNotNull();
    }

    @Test
    @DisplayName("reserva: el rechazo es el mismo, letra por letra, que el de una cuenta que no opera")
    void noSeDistingue() {
        UUID otra = otraBilletera();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'LIMITADA' WHERE id = ?", a.billetera());
        var limitada = List.of(
                rechazo(() -> pedirRetiro("100.00")),
                rechazo(() -> transferir(a.usuario(), a.billetera(), otra, "100.00")),
                rechazo(() -> apartar("INVERSION_VOLUNTARIA")));
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'ACTIVA' WHERE id = ?", a.billetera());
        aplicar(a.usuario(), false, AYER);
        var frenada = List.of(
                rechazo(() -> pedirRetiro("100.00")),
                rechazo(() -> transferir(a.usuario(), a.billetera(), otra, "100.00")),
                rechazo(() -> apartar("INVERSION_VOLUNTARIA")));
        for (int i = 0; i < limitada.size(); i++) {
            assertThat(frenada.get(i).codigo().valor())
                    .isEqualTo(limitada.get(i).codigo().valor());
            assertThat(frenada.get(i).getMessage()).isEqualTo(limitada.get(i).getMessage());
            assertThat(frenada.get(i).detalle()).isEqualTo(limitada.get(i).detalle());
            assertThat(frenada.get(i).getMessage().toLowerCase(java.util.Locale.ROOT))
                    .doesNotContain("lista", "cumplimiento", "control", "uif", "coincid", "fren", "bloque");
        }
        // Con la sesion de la persona la fila no se ve.
        int visibles = comoServicio(() -> new Datos(dsl).conContexto(contextoDe(a.usuario()), d -> d.fetchOne(
                        "SELECT count(*)::int FROM nucleo_financiero.salidas_de_persona")
                .get(0, Integer.class)));
        assertThat(visibles).isZero();
    }

    @Test
    @DisplayName("un retiro ya autorizado que no salio espera con su importe apartado, y sale cuando se levanta")
    void retiroYaAutorizado() {
        UUID orden = pedirRetiro("400.00");
        aplicar(a.usuario(), false, AYER);
        assertThat(rechazo(() -> instruir(orden)).codigo().valor()).isEqualTo("AP-CU11-22");
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
        aplicar(a.usuario(), true, AYER.plusHours(1));
        instruir(orden);
        assertThat(estadoDe(orden)).isNotEqualTo("AUTORIZADA");
    }

    private void instruir(UUID orden) {
        comoServicio(() -> new CU11InstruirRetiro(new Datos(dsl), new OrdenRetiroRepositorio(), Reloj.delSistema())
                .preparar(orden, contextoDe(a.usuario())));
    }

    private static String estadoDe(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, String.class);
    }

    @Test
    @DisplayName("evento duplicado: se aplica una vez; uno anterior que llega tarde no pisa al nuevo")
    void duplicadoYCruzado() {
        UUID evento = UUID.randomUUID();
        assertThat(aplicar(evento, a.usuario(), false, AYER)).isEqualTo(Resultado.APLICADO);
        assertThat(aplicar(evento, a.usuario(), false, AYER)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aplicar(a.usuario(), true, AYER.minusHours(1))).isEqualTo(Resultado.ANTERIOR);
        rechazo(() -> pedirRetiro("100.00"));
    }

    @Test
    @DisplayName("si el aviso llega antes que la billetera, la que se abre despues ya nace sin salidas")
    void antesDeLaBilletera() {
        UUID nueva = fixtura.usuario();
        assertThat(aplicar(nueva, false, AYER)).isEqualTo(Resultado.APLICADO);
        UUID suya = fixtura.billetera(nueva, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(suya, new BigDecimal("50.00"));
        assertThat(rechazo(() -> transferir(nueva, suya, a.billetera(), "10.00"))
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU12-03");
    }

    @Test
    @DisplayName("concurrencia: una salida que espero el candado mientras se aplicaba el freno ya lo ve")
    void esperaYLoVe() throws Exception {
        UUID otra = otraBilletera();
        var aplicado = new java.util.concurrent.CountDownLatch(1);
        var seguir = new java.util.concurrent.CountDownLatch(1);
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var freno = hilos.submit(() -> comoServicio(() -> {
                var r = casoDeUso()
                        .aplicar(new SalidasActualizadas(
                                UUID.randomUUID(), UUID.randomUUID(), a.usuario(), false, AYER));
                aplicado.countDown();
                try {
                    seguir.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return r;
            }));
            aplicado.await();
            var salida = hilos.submit(() -> rechazo(() -> transferir(a.usuario(), a.billetera(), otra, "100.00"))
                    .codigo()
                    .valor());
            bo.aportaya.plataforma.pruebas.Espera.hasta(
                    java.time.Duration.ofSeconds(20),
                    java.time.Duration.ofMillis(50),
                    "la salida espera el candado",
                    () -> contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") > 0);
            seguir.countDown();
            assertThat(freno.get()).isEqualTo(Resultado.APLICADO);
            assertThat(salida.get()).isEqualTo("AP-CU12-03");
        }
        assertThat(saldo()).isEqualTo("1000.00");
    }
}
