package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.AvisarPedidosVencidos;
import bo.aportaya.grupos.aplicacion.PedirSustitucion;
import bo.aportaya.grupos.aplicacion.SustituirAdministrador.Entrada;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · R-GRP-23: un pedido de cambiar al administrador vence, se le avisa a quien lo pidio y se puede volver a pedir. */
class CU68PedidoVencidoTest extends BaseDeSustitucion {

    /** Vence apenas se pide: el reloj de la base y el del servicio son los de verdad. */
    private PedidoDeSustitucion pedidoVencido() {
        var corto = new PedirSustitucion(
                datos,
                new SustitucionRepositorio(),
                new SolicitudDeSustitucionRepositorio(),
                Reloj.delSistema(),
                Duration.ofNanos(1000));
        return transaccion.execute(tx ->
                corto.dejar(new Entrada(grupo, entranteUsuario, UUID.randomUUID(), "No responde al grupo"), quien));
    }

    private List<UUID> avisar() {
        var caso = new AvisarPedidosVencidos(
                datos, new SolicitudDeSustitucionRepositorio(), new Outbox("grupos"), Reloj.delSistema());
        return transaccion.execute(
                tx -> caso.avisar(1000, new Traza(UUID.randomUUID().toString())));
    }

    private int eventos(UUID pedido) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE tipo='grupos.pedido_de_sustitucion_vencido' AND payload->>'pedidoId'=?",
                pedido.toString());
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambiar al administrador que venció · Cuando otra persona lo quiere aprobar o rechazar · Entonces AP-CU68-20, el grupo sigue como estaba y se puede volver a pedir")
    void vencidoNoSeDecide() {
        var viejo = pedidoVencido();

        assertThat(pendientes()).isEmpty();
        rechazaCon("AP-CU68-20", () -> aprobar(viejo.id(), otra));
        rechazaCon(
                "AP-CU68-20",
                () -> transaccion.execute(tx -> pedidos.rechazar(grupo, viejo.id(), "Ya no hace falta", otra)));
        assertThatThrownBy(() -> insertarDirecto(viejo.id(), entrante, otra.usuarioId()))
                .hasStackTraceContaining("R-GRP-23");
        assertThat(administrador()).isEqualTo(saliente);

        var nuevo = pedido();
        assertThat(pendientes()).containsExactly(nuevo.id());
        assertThat(nuevo.venceEn()).isEqualTo(nuevo.solicitadaEn().plusDays(7));
        aprobar(nuevo.id(), otra);
        assertThat(administrador()).isEqualTo(entrante);
    }

    @Test
    @DisplayName("concurrencia: el aviso de que vencio sale una sola vez aunque corran cuatro a la vez")
    void seAvisaUnaVez() throws Exception {
        var vencido = pedidoVencido();
        var vigente = pedido();
        Callable<List<UUID>> vuelta = this::avisar;
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(List.of(vuelta, vuelta, vuelta, vuelta))) {
                f.get();
            }
        }

        assertThat(avisar()).doesNotContain(vencido.id());
        assertThat(eventos(vencido.id())).isEqualTo(1);
        assertThat(eventos(vigente.id())).isZero();
    }

    @Test
    @DisplayName("rechaza avisar por uno que ya no servia: el grupo cambio de administrador despues de pedirlo")
    void elSuperadoNoSeAvisa() {
        var superado = pedidoVencido();
        aprobar(pedido().id(), otra);

        avisar();

        assertThat(eventos(superado.id())).isZero();
    }

    @Test
    @DisplayName("rechaza por R-GRP-23: ni correr la fecha, ni marcar como avisado uno que no vencio")
    void laFechaNoSeToca() {
        pedido();
        for (String cambio : List.of(
                "UPDATE grupos.solicitud_sustitucion SET vence_en = now() + interval '1 year'",
                "UPDATE grupos.solicitud_sustitucion SET vencimiento_avisado_en = now()")) {
            assertThat(rechazaLaBase(cambio)).as(cambio).contains("R-GRP-23");
        }
    }
}
