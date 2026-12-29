package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes;
import bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 125 · de la billetera de una persona frenada no sale dinero por ningun camino, lo que entra entra, y el rechazo es el
 * mismo que el de una cuenta que no opera. Contra la base real y con el
 * rol del servicio.
 */
class SalidasFrenadasRepositorioTest extends BaseDeSalidasFrenadas {

    @Test
    @DisplayName(
            "apagado: sin ningun aviso, una billetera ACTIVA retira, aparta para gastar, transfiere y paga su cuota")
    void apagadoTodoSale() {
        assertThat(pedirRetiro("100.00")).isNotNull();
        assertThat(apartar("APORTE_PROGRAMADO")).isNotNull();
        for (String[] m :
                new String[][] {{"INVERSION_VOLUNTARIA", "ORDEN_INVERSION"}, {"COMPRA_EN_MERCADO", "COMPRA_EN_MERCADO"}
                }) {
            var entrada = new EntradaRetencion(
                    a.billetera(),
                    bob("10.00"),
                    m[0],
                    Optional.empty(),
                    Optional.of(m[1]),
                    Optional.of(UUID.randomUUID()),
                    Optional.empty());
            assertThat(comoServicio(() -> retencionCU.retener(entrada, contextoDe(a.usuario()))))
                    .as(m[0])
                    .isNotNull();
        }
        transferir(a.usuario(), a.billetera(), otraBilletera(), "100.00");
        var cuota = cobrado(a, "100.00", "BOB", "BILLETERA_MOVIL");
        assertThat(comoServicio(() -> procesar(cuota)).resultado()).isEqualTo(ConsumoDeAportes.Resultado.APLICADO);
        assertThat(saldo()).isEqualTo("800.00");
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
        assertThat(comoServicio(() -> procesar(cuota)).resultado()).isEqualTo(ConsumoDeAportes.Resultado.NO_APLICADO);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.aporte_no_aplicado' AND agregado_id = ?
                           AND payload ->> 'motivo' = 'DEBITO_NO_APLICADO'
                        """,
                        a.obligacion()))
                .isEqualTo(1);
        assertThat(saldo()).isEqualTo("1000.00");
    }

    @Test
    @DisplayName("reintento: una cuota ya rechazada no se debita despues, aunque se levante y el aviso llegue otra vez")
    void cuotaRechazadaNoSeDebitaDespues() {
        aplicar(a.usuario(), false, AYER);
        var cuota = cobrado(a, "100.00", "BOB", "BILLETERA_MOVIL");
        assertThat(comoServicio(() -> procesar(cuota)).resultado()).isEqualTo(ConsumoDeAportes.Resultado.NO_APLICADO);

        aplicar(a.usuario(), true, AYER.plusHours(1));
        assertThat(comoServicio(() -> procesar(reenviado(cuota))).resultado())
                .isEqualTo(ConsumoDeAportes.Resultado.NO_APLICADO);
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
        // Con la sesion de la persona o de quien opera, la fila no se ve.
        for (String rol : List.of("PARTICIPANTE", "BACKOFFICE")) {
            var sesion =
                    ContextoSesion.de(a.usuario(), rol, contextoDe(a.usuario()).traza());
            int visibles = comoServicio(() -> new Datos(dsl).conContexto(sesion, d -> d.fetchOne(
                            "SELECT count(*)::int FROM nucleo_financiero.salidas_de_persona")
                    .get(0, Integer.class)));
            assertThat(visibles).as(rol).isZero();
        }
    }

    @Test
    @DisplayName("un retiro ya autorizado que no salio espera con su importe apartado, y sale cuando se levanta")
    void retiroYaAutorizado() {
        UUID orden = pedirRetiro("400.00");
        aplicar(a.usuario(), false, AYER);
        assertThat(rechazo(() -> despachar(orden)).codigo().valor()).isEqualTo("AP-CU11-22");
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
        aplicar(a.usuario(), true, AYER.plusHours(1));
        despachar(orden);
        assertThat(estadoDe(orden)).isNotEqualTo("AUTORIZADA");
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
    @DisplayName("con dos origenes sale recien cuando ninguno lo impide, y el rechazo es el mismo sea cual sea")
    void dosOrigenes() {
        aplicar(a.usuario(), false, AYER);
        var porUno = rechazo(() -> pedirRetiro("100.00"));
        var caso = casoDeUso();
        transaccion.execute(t -> caso.aplicar(new AplicarSalidasDePersona.SalidasActualizadas(
                UUID.randomUUID(),
                UUID.randomUUID(),
                OrigenDeSalidas.IDENTIDAD,
                a.usuario(),
                false,
                AYER.minusHours(3))));
        aplicar(a.usuario(), true, AYER.plusHours(1));
        var porElOtro = rechazo(() -> pedirRetiro("100.00"));
        assertThat(porElOtro.codigo()).isEqualTo(porUno.codigo());
        assertThat(porElOtro.getMessage()).isEqualTo(porUno.getMessage());
        transaccion.execute(t -> caso.aplicar(new AplicarSalidasDePersona.SalidasActualizadas(
                UUID.randomUUID(),
                UUID.randomUUID(),
                OrigenDeSalidas.IDENTIDAD,
                a.usuario(),
                true,
                AYER.minusHours(2))));
        assertThat(pedirRetiro("100.00")).isNotNull();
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
    @DisplayName("antes de cargar se sabe si se puede sacar, igual para un control que para una cuenta limitada")
    void antesDeCargar() {
        var propia = new CuentaPropia(new Datos(dsl), new CuentaBilleteraRepositorio());
        java.util.function.BooleanSupplier puede =
                () -> comoServicio(() -> propia.puedeSacar(a.billetera(), contextoDe(a.usuario())));
        assertThat(puede.getAsBoolean()).isTrue();
        aplicar(a.usuario(), false, AYER);
        assertThat(puede.getAsBoolean()).isFalse();
        aplicar(a.usuario(), true, AYER.plusHours(1));
        assertThat(puede.getAsBoolean()).isTrue();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'LIMITADA' WHERE id = ?", a.billetera());
        assertThat(puede.getAsBoolean()).isFalse();
    }
}
