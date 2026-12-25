package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.ActoDeOperador;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import bo.aportaya.entregas.aplicacion.RetomarEntregaFallida;
import bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.EnConflicto;
import bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.MismaPersona;
import bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.NoFallida;
import bo.aportaya.entregas.infraestructura.RetomaDeEntregaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 181 · una entrega FALLIDA se retoma entre dos personas, sin pagar dos veces. Base REAL. */
class CU133RetomarEntregaFallidaTest extends BaseDeSagaAutomatica {

    private static final Duration YA = Duration.ofMinutes(-1);
    private static final String MOTIVO = "Aportes corrigio el grupo del periodo";

    private RetomarEntregaFallida retomar;
    private ContextoSesion tesoreria;
    private ContextoSesion riesgos;

    @BeforeEach
    void armarLaRetoma() {
        dslFixtura.execute("DELETE FROM entregas.estado_saga");
        retomar = new RetomarEntregaFallida(new Datos(dsl), new RetomaDeEntregaRepositorio(), Reloj.delSistema());
        tesoreria = deOperador();
        riesgos = deOperador();
    }

    @Test
    @DisplayName(
            "correcto: una persona lo pide, otra lo confirma, el sistema paga una vez y queda quien hizo cada acto")
    void dosPersonasYPagaUnaVez() {
        var c = fallida();
        UUID periodo = c.e().periodoId();
        assertThat(detenidas()).singleElement().satisfies(d -> {
            assertThat(d.periodoId()).isEqualTo(periodo);
            assertThat(d.estado()).isEqualTo("FALLIDA");
            assertThat(d.motivo()).isEqualTo("AP-CU22-07");
            assertThat(d.pedidaPor()).isNull();
        });

        pedir(periodo, tesoreria);
        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
        aportesConfirma(c, "6000.00");
        assertThat(automatica.barrer(YA, 10)).as("pedirlo solo no alcanza").isZero();

        confirmar(periodo, riesgos);
        assertThat(automatica.barrer(YA, 10)).isEqualTo(1);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
        assertThat(detenidas()).isEmpty();
        assertThat(rastro(c, "pedidaPor")).isEqualTo(tesoreria.usuarioId().toString());
        assertThat(rastro(c, "confirmadaPor")).isEqualTo(riesgos.usuarioId().toString());
        assertThat(rastro(c, "motivo")).isEqualTo(MOTIVO);
        assertThat(rastro(c, "falla")).isEqualTo("AP-CU22-07");
        assertThat(actos(periodo, "ACTUALIZACION", tesoreria)).isEqualTo(1);
        assertThat(actos(periodo, "APROBACION", riesgos)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: retomar una que ya tenia su orden emitida encuentra la misma y no paga otra")
    void conLaOrdenYaEmitida() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        UUID orden = ordenDe(c);
        dslFixtura.execute("UPDATE entregas.estado_saga SET estado = 'FALLIDA'");

        pedir(c.e().periodoId(), tesoreria);
        confirmar(c.e().periodoId(), riesgos);
        automatica.barrer(YA, 10);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(ordenDe(c)).isEqualTo(orden);
        assertThat(eventos("entregas.desembolso_ordenado", orden)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: dos personas confirman a la vez: vale una sola confirmacion")
    void dosConfirmacionesALaVez() throws Exception {
        var c = fallida();
        UUID periodo = c.e().periodoId();
        pedir(periodo, tesoreria);
        var otra = deOperador();
        Callable<Boolean> una = () -> confirmada(periodo, riesgos);
        Callable<Boolean> dos = () -> confirmada(periodo, otra);

        try (var hilos = Executors.newFixedThreadPool(2)) {
            var a = hilos.submit(una);
            var b = hilos.submit(dos);
            assertThat(new boolean[] {a.get(), b.get()}).containsExactlyInAnyOrder(true, false);
        }
        assertThat(contar("SELECT jsonb_array_length(datos -> 'retomas') FROM entregas.estado_saga"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: si vuelve a fallar hay que pedirlo de nuevo, y quedan las dos retomas")
    void vuelveAFallar() {
        var c = fallida();
        pedir(c.e().periodoId(), tesoreria);
        confirmar(c.e().periodoId(), riesgos);
        automatica.barrer(YA, 10);
        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
        assertThatThrownBy(() -> confirmar(c.e().periodoId(), riesgos)).isInstanceOf(EnConflicto.class);

        pedir(c.e().periodoId(), riesgos);
        confirmar(c.e().periodoId(), tesoreria);
        assertThat(contar("SELECT jsonb_array_length(datos -> 'retomas') FROM entregas.estado_saga"))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "limite: retomada, queda con faltante y llega otro aviso: no se pierde quien la pidio ni quien la confirmo")
    void elAvisoSiguienteConservaElHistorial() {
        var c = fallida();
        pedir(c.e().periodoId(), tesoreria);
        confirmar(c.e().periodoId(), riesgos);
        aportesConfirma(c, "5000.00");
        automatica.barrer(YA, 10);
        assertThat(estadoDeLaSaga(c)).isEqualTo("EN_CURSO");

        aportesConfirma(c, "6000.00");
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ORDENADA);

        assertThat(rastro(c, "pedidaPor")).isEqualTo(tesoreria.usuarioId().toString());
        assertThat(rastro(c, "confirmadaPor")).isEqualTo(riesgos.usuarioId().toString());
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: una atascada se ve con su proximo intento, y no se retoma a mano: sigue probando sola")
    void laAtascadaSeVePeroNoSeRetoma() {
        var c = conTurno();
        aportesDoble.seCae();
        automatica.recibir(aviso(c, "COMPLETO"));
        for (int i = 0; i < 5; i++) {
            pasaLaEspera(c);
            automatica.barrer(YA, 10);
        }

        assertThat(detenidas()).singleElement().satisfies(d -> {
            assertThat(d.estado()).isEqualTo("INICIADA");
            assertThat(d.intentos()).isEqualTo(6);
            assertThat(d.motivo()).isEqualTo("AP-CU22-06");
            assertThat(d.proximoIntentoEn()).isNotNull();
        });
        assertThatThrownBy(() -> pedir(c.e().periodoId(), tesoreria)).isInstanceOf(NoFallida.class);
    }

    @Test
    @DisplayName("limite: la lista se pagina por periodo, sin repetir ni saltear")
    void pagina() {
        for (int i = 0; i < 3; i++) {
            fallida();
        }
        var primera = transaccion.execute(t -> retomar.detenidas(null, 2, tesoreria));
        var segunda = transaccion.execute(t -> retomar.detenidas(primera.get(1).periodoId(), 2, tesoreria));

        assertThat(primera).hasSize(2);
        assertThat(segunda).hasSize(1).doesNotContainAnyElementsOf(primera);
    }

    @Test
    @DisplayName(
            "invalido: quien la pidio no la confirma, tampoco escribiendo directo; repetir el pedido no cambia nada")
    void laMismaPersona() {
        var c = fallida();
        UUID periodo = c.e().periodoId();
        pedir(periodo, tesoreria);
        pedir(periodo, tesoreria);

        assertThatThrownBy(() -> confirmar(periodo, tesoreria)).isInstanceOf(MismaPersona.class);
        assertThat(transaccion.<Boolean>execute(t -> new RetomaDeEntregaRepositorio()
                        .confirmar(dslFixtura, periodo, tesoreria.usuarioId(), java.time.OffsetDateTime.now())))
                .isFalse();
        assertThatThrownBy(() -> pedir(periodo, riesgos)).isInstanceOf(EnConflicto.class);
        assertThat(actos(periodo, "ACTUALIZACION", tesoreria))
                .as("repetir el pedido no lo anota otra vez")
                .isEqualTo(1);
        assertThat(actos(periodo, "APROBACION", tesoreria)).isZero();
        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
    }

    @Test
    @DisplayName("invalido: sin pedido no se confirma; un periodo que no fallo, o que no existe, no se retoma")
    void loQueNoSePuedeRetomar() {
        var c = fallida();
        assertThatThrownBy(() -> confirmar(c.e().periodoId(), riesgos)).isInstanceOf(EnConflicto.class);
        assertThatThrownBy(() -> pedir(UUID.randomUUID(), tesoreria)).isInstanceOf(NoFallida.class);
        assertThatThrownBy(() -> confirmar(UUID.randomUUID(), riesgos)).isInstanceOf(NoFallida.class);
        for (String motivo : new String[] {null, "corto", " ".repeat(40), "x".repeat(301)}) {
            assertThatThrownBy(() ->
                            transaccion.executeWithoutResult(t -> retomar.pedir(c.e().periodoId(), motivo, tesoreria)))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("10 a 300");
        }
    }

    @Test
    @DisplayName("invalido: una sesion que no es de operador no lista, no pide y no confirma")
    void soloOperador() {
        var c = fallida();
        var participante = contextoDe(c.usuario());
        assertThatThrownBy(() -> pedir(c.e().periodoId(), participante))
                .isInstanceOf(ActoDeOperador.SoloOperador.class);
        assertThatThrownBy(() -> confirmar(c.e().periodoId(), participante))
                .isInstanceOf(ActoDeOperador.SoloOperador.class);
        assertThatThrownBy(() -> transaccion.execute(t -> retomar.detenidas(null, 10, participante)))
                .isInstanceOf(ActoDeOperador.SoloOperador.class);
    }

    @Test
    @DisplayName("invalido: si una persona anulo la entrega, el sistema no insiste cada hora: FALLIDA con su motivo")
    void anuladaPorUnaPersona() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = 'ANULADA' WHERE id = ?", entregaDe(c));
        cuentaDelBeneficiario(c, true);

        automatica.barrer(YA, 10);

        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
        assertThat(datoDeLaSaga(c, "espera")).isEqualTo("ENTREGA_CERRADA_POR_UNA_PERSONA");
        assertThat(ordenes(c)).isZero();
    }

    /** Aportes contesta que el periodo es de otro grupo: rechazo definitivo. */
    private Caso fallida() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(caso(), "6000.00");
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.RECHAZADO);
        return c;
    }

    private java.util.List<bo.aportaya.entregas.dominio.EntregaDetenida> detenidas() {
        return transaccion.execute(t -> retomar.detenidas(null, 10, tesoreria));
    }

    private void pedir(UUID periodo, ContextoSesion quien) {
        transaccion.executeWithoutResult(t -> retomar.pedir(periodo, MOTIVO, quien));
    }

    private void confirmar(UUID periodo, ContextoSesion quien) {
        transaccion.executeWithoutResult(t -> retomar.confirmar(periodo, quien));
    }

    private boolean confirmada(UUID periodo, ContextoSesion quien) {
        try {
            confirmar(periodo, quien);
            return true;
        } catch (NoFallida perdioLaCarrera) {
            return false;
        }
    }

    private int actos(UUID periodo, String accion, ContextoSesion quien) {
        return contar(
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'entrega_automatica' AND entidad_id = ? AND accion = ? AND actor_usuario_id = ?",
                periodo,
                accion,
                quien.usuarioId());
    }

    private String rastro(Caso c, String clave) {
        return texto(
                "SELECT datos #>> ARRAY['retomas', '0', ?] FROM entregas.estado_saga WHERE clave_negocio = ?",
                clave,
                c.e().periodoId().toString());
    }
}
