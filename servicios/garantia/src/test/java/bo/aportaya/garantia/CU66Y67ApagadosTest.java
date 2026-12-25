package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.EntradaReemplazo;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo.AcuerdoResuelto;
import bo.aportaya.garantia.aplicacion.InterruptorDeReemplazoYDisolucion;
import bo.aportaya.garantia.dominio.GestionYaIniciada;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.DisolucionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** Condicion 185 · con el interruptor como viene (apagado) nada se pide, aprueba, ejecuta ni cierra. */
class CU66Y67ApagadosTest extends BaseDeGarantia {

    private final AtomicInteger consultasALosDuenos = new AtomicInteger();
    private FixturaDeGarantia.Escenario escenario;
    private CU66ReemplazarParticipante reemplazoApagado;
    private CU67DisolverGrupo disolucionApagada;
    private CU67DisolverConCifrasDeSusDuenos conCifras;

    @BeforeEach
    void apagar() {
        escenario = fixtura.escenario(fixtura.usuario());
        var apagado = new InterruptorDeReemplazoYDisolucion("false");
        var datos = new Datos(dsl);
        var outbox = new Outbox("garantia");
        reemplazoApagado = new CU66ReemplazarParticipante(
                datos,
                new GestionRepositorio(),
                new FondoRepositorio(),
                new DeudaRepositorio(),
                new ExpedienteRepositorio(),
                outbox,
                Reloj.delSistema(),
                apagado);
        disolucionApagada =
                new CU67DisolverGrupo(datos, new DisolucionRepositorio(), outbox, Reloj.delSistema(), apagado);
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("duenos", (CifrasDeLosDuenos) grupo -> {
            consultasALosDuenos.incrementAndGet();
            throw new IllegalStateException("apagado no se consulta a nadie");
        });
        conCifras = new CU67DisolverConCifrasDeSusDuenos(
                disolucionApagada, fabrica.getBeanProvider(CifrasDeLosDuenos.class));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private void seRechaza(ThrowingCallable pedido, String codigo) {
        int eventos = contar("SELECT count(*)::int FROM garantia.evento_dominio");
        assertThatThrownBy(pedido)
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).isEqualTo(codigo))
                .hasMessageContaining("Todavía no está disponible");
        assertThat(contar("SELECT count(*)::int FROM garantia.evento_dominio")).isEqualTo(eventos);
    }

    @Test
    @DisplayName("rechaza proponer, aprobar y ejecutar un reemplazo, sin escribir ni emitir nada")
    void reemplazo() {
        var gestor = contextoDe(fixtura.usuario());
        UUID id = fixtura.reemplazo(escenario, "APROBADO");
        var entrada = new EntradaReemplazo(UUID.randomUUID(), escenario.cupoId(), null, Dinero.cero(Moneda.BOB), true);

        seRechaza(() -> transaccion.execute(t -> reemplazoApagado.proponer(entrada, gestor)), "AP-CU66-09");
        seRechaza(() -> transaccion.execute(t -> reemplazoApagado.aprobar(id, gestor)), "AP-CU66-09");
        seRechaza(() -> transaccion.execute(t -> reemplazoApagado.ejecutar(id, gestor)), "AP-CU66-09");

        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.reemplazo_participante WHERE grupo_id = ? AND estado = 'APROBADO'",
                        escenario.grupoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza iniciar y cerrar una disolucion, sin pedirles las cifras a sus duenos")
    void disolucion() {
        var gestor = contextoDe(fixtura.usuario());
        UUID id = fixtura.disolucion(escenario.grupoId(), "CALCULADA");

        seRechaza(
                () -> transaccion.execute(
                        t -> conCifras.iniciar(escenario.grupoId(), "MORA_GENERALIZADA", "prueba", gestor)),
                "AP-CU67-07");
        seRechaza(() -> transaccion.execute(t -> disolucionApagada.cerrar(id, gestor)), "AP-CU67-07");

        assertThat(consultasALosDuenos).hasValue(0);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE id = ? AND estado = 'CALCULADA'",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza el acuerdo aprobado que llega por Kafka: no disuelve y no lo da por atendido")
    void acuerdoPorKafka() {
        var porAcuerdo = new DisolucionPorAcuerdo(conCifras);
        var aprobado = new AcuerdoResuelto(
                UUID.randomUUID(), UUID.randomUUID(), escenario.grupoId(), "DISOLUCION", "APROBADO");

        seRechaza(() -> transaccion.execute(t -> porAcuerdo.ejecutar(aprobado)), "AP-CU67-07");

        assertThat(consultasALosDuenos).hasValue(0);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE grupo_id = ?",
                        escenario.grupoId()))
                .isZero();
    }

    @Test
    @DisplayName("reintento de cancelar lo ya iniciado, apagado: se lee, se cancela una vez y no emite otra")
    void loIniciadoSeCancela() {
        var gestor = contextoDe(fixtura.usuario());
        UUID reemplazo = fixtura.reemplazo(escenario, "PROPUESTO");
        UUID disolucion = fixtura.disolucion(escenario.grupoId(), "CALCULADA");

        List<GestionYaIniciada> reemplazos =
                transaccion.execute(t -> reemplazoApagado.delGrupo(escenario.grupoId(), gestor));
        assertThat(reemplazos).singleElement().satisfies(r -> assertThat(r.estado())
                .isEqualTo("PROPUESTO"));
        Optional<GestionYaIniciada> iniciada =
                transaccion.execute(t -> disolucionApagada.delGrupo(escenario.grupoId(), gestor));
        assertThat(iniciada).get().satisfies(d -> assertThat(d.estado()).isEqualTo("CALCULADA"));

        for (int vez = 0; vez < 2; vez++) {
            String estadoDelReemplazo = transaccion.execute(t -> reemplazoApagado.cancelar(reemplazo, gestor));
            assertThat(estadoDelReemplazo).isEqualTo("FALLIDO");
            String estadoDeLaDisolucion = transaccion.execute(t -> disolucionApagada.cancelar(disolucion, gestor));
            assertThat(estadoDeLaDisolucion).isEqualTo("CANCELADA");
        }
        assertThat(eventos(reemplazo)).isEqualTo(1);
        assertThat(eventos(disolucion)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza cancelar lo que ya se ejecuto o se cerro")
    void loEjecutadoNoSeCancela() {
        var gestor = contextoDe(fixtura.usuario());
        UUID reemplazo = fixtura.reemplazo(escenario, "EJECUTADO");
        UUID disolucion = fixtura.disolucion(escenario.grupoId(), "EJECUTADA");

        assertThatThrownBy(() -> transaccion.execute(t -> reemplazoApagado.cancelar(reemplazo, gestor)))
                .hasMessageContaining("ya se ejecutó");
        assertThatThrownBy(() -> transaccion.execute(t -> disolucionApagada.cancelar(disolucion, gestor)))
                .hasMessageContaining("ya se ejecutó");
        assertThat(eventos(reemplazo) + eventos(disolucion)).isZero();
    }

    @Test
    @DisplayName("reintento de disolver despues de cancelar, encendido: se vuelve a pedir en la misma fila")
    void seVuelveAPedir() {
        var gestor = contextoDe(fixtura.usuario());
        UUID id = fixtura.disolucion(escenario.grupoId(), "CANCELADA");
        var cero = Dinero.cero(Moneda.BOB);

        var salida = transaccion.execute(t -> disolucionCU.iniciar(
                new CU67DisolverGrupo.EntradaDisolucion(
                        escenario.grupoId(),
                        "CAUSA_GRAVE",
                        "se vuelve a pedir",
                        Dinero.de("100.00", Moneda.BOB),
                        cero,
                        Dinero.de("100.00", Moneda.BOB),
                        List.of(new bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion(
                                escenario.participanteId(), Dinero.de("100.00", Moneda.BOB), cero))),
                gestor));

        assertThat(salida.esNueva()).isTrue();
        assertThat(salida.disolucionId()).isEqualTo(id);
    }

    private int eventos(UUID agregado) {
        return contar("SELECT count(*)::int FROM garantia.evento_dominio WHERE agregado_id = ?", agregado);
    }
}
