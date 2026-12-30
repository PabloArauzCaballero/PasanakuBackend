package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU162ResponderReclamo;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CompraPropia;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-162 · lo que quien compro ve de su reclamo y su unica respuesta, contra PostgreSQL real. */
class CU162RespuestaDelCompradorTest extends BaseDeReclamoDeCompra {

    private static final String VERSION = "Fui el jueves y estaba cerrado.";

    private CU162ResponderReclamo responder;
    private ConsultarMisCompras misCompras;

    @BeforeEach
    void preparar() {
        responder = new CU162ResponderReclamo(
                cu139, new CompraAAliadoRepositorio(), new ReclamoDeEntregaRepositorio(), eventosDelReclamo());
        misCompras = new ConsultarMisCompras(
                new Datos(dsl),
                new MisComprasRepositorio(),
                new SucursalesRepositorio(),
                transaccion.getTransactionManager());
    }

    private CompraPropia vista(Vista compra) {
        return misCompras.listar(20, null, contextoDe(comprador)).items().stream()
                .filter(c -> c.compraId().equals(compra.compraId()))
                .findFirst()
                .orElseThrow();
    }

    private Vista comprada() {
        return comprar(UUID.randomUUID().toString(), oferta, "120.00");
    }

    private String codigoDe(Runnable accion) {
        try {
            accion.run();
        } catch (RuntimeException e) {
            return codigo(e);
        }
        throw new AssertionError("se esperaba un rechazo");
    }

    @Test
    @DisplayName(
            "Dado una compra sin reclamo · Cuando quien compro la mira o quiere responder · Entonces no ve ninguno y la respuesta es 404")
    void sinReclamo() {
        Vista compra = comprada();
        assertThat(vista(compra).reclamo()).isEmpty();
        assertThatThrownBy(() -> responder.responder(compra.compraId(), VERSION, contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
    }

    @Test
    @DisplayName(
            "Dado una compra con un reclamo abierto · Cuando quien compro cuenta que paso desde su compra, y lo repite · Entonces queda en revision, sale un solo aviso a soporte y el dinero sigue retenido")
    void respondeUnaVez() throws IOException {
        Vista compra = comprada();
        UUID reclamo = reclamar(compra).reclamoId();
        var antes = vista(compra);
        assertThat(antes.reclamo().orElseThrow().estado()).isEqualTo(ReclamoDeCompra.ABIERTO);
        assertThat(antes.puedeRetirar()).isTrue();

        var uno = responder.responder(compra.compraId(), "  " + VERSION + " ", contextoDe(comprador));
        var otro = responder.responder(compra.compraId(), VERSION, contextoDe(comprador));

        assertThat(uno.estado()).isEqualTo(ReclamoDeCompra.EN_REVISION);
        assertThat(otro).isEqualTo(uno);
        assertThat(vista(compra).reclamo()).contains(uno);
        var respondidos = eventos("respondido", reclamo);
        assertThat(respondidos).hasSize(1);
        assertThat(respondidos.get(0).path("motivo").asText()).isEqualTo(VERSION);
        List<String> campos = new java.util.ArrayList<>();
        respondidos.get(0).fieldNames().forEachRemaining(campos::add);
        assertThat(campos).containsExactlyInAnyOrder("reclamoId", "compraId", "ocurridoEn", "motivo");
        assertThat(codigoDe(() -> responder.responder(compra.compraId(), "Otra version", contextoDe(comprador))))
                .isEqualTo("AP-CU162-11");
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "Dado una compra ajena · Cuando alguien quiere responder su reclamo · Entonces recibe 404 y nada cambia")
    void ajenos() throws IOException {
        Vista compra = comprada();
        UUID reclamo = reclamar(compra).reclamoId();
        for (UUID ajeno : List.of(representante, fixtura.usuario())) {
            assertThatThrownBy(() -> responder.responder(compra.compraId(), VERSION, contextoDe(ajeno)))
                    .isInstanceOf(NoEncontrado.class);
        }
        assertThat(eventos("respondido", reclamo)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un reclamo abierto y el plazo vencido sin decision · Cuando quien compro responde · Entonces un texto en blanco se rechaza y uno escrito se admite")
    void limites() {
        Vista compra = comprada();
        reclamar(compra);
        assertThat(codigoDe(() -> responder.responder(compra.compraId(), "   ", contextoDe(comprador))))
                .isEqualTo("AP-CU162-13");
        adelanto = java.time.Duration.ofDays(20);
        assertThat(responder
                        .responder(compra.compraId(), "a".repeat(1000), contextoDe(comprador))
                        .estado())
                .isEqualTo(ReclamoDeCompra.EN_REVISION);
    }

    @Test
    @DisplayName(
            "Dado un reclamo ya decidido · Cuando quien compro quiere responder · Entonces recibe AP-CU162-12, ve el resultado y no se le ofrece el codigo")
    void decidido() {
        Vista compra = comprada();
        UUID reclamo = reclamar(compra).reclamoId();
        cu162.anotarDecision(dslFixtura, compra.compraId(), reclamo, "CLIENTE");

        var antesDeMoverse = vista(compra);
        assertThat(antesDeMoverse.estado()).isEqualTo("RETENIDA");
        assertThat(antesDeMoverse.puedeRetirar()).isFalse();
        assertThat(antesDeMoverse.reclamo().orElseThrow().resultado()).contains("A_FAVOR_DEL_CLIENTE");
        assertThat(codigoDe(() -> responder.responder(compra.compraId(), VERSION, contextoDe(comprador))))
                .isEqualTo("AP-CU162-12");

        cu162.ejecutar(compra.compraId(), contextoDe(representante));
        assertThat(vista(compra).estado()).isEqualTo("LIBERADA");
    }

    @Test
    @DisplayName(
            "Dado un reclamo abierto · Cuando llegan dos respuestas distintas a la vez · Entonces queda una sola y sale un solo aviso")
    void aLaVez() throws Exception {
        Vista compra = comprada();
        UUID reclamo = reclamar(compra).reclamoId();
        var intentos = List.of("primera version", "segunda version").stream()
                .map(t -> CompletableFuture.supplyAsync(() -> {
                    try {
                        responder.responder(compra.compraId(), t, contextoDe(comprador));
                        return "ok";
                    } catch (RuntimeException e) {
                        return codigo(e);
                    }
                }))
                .toList();
        List<String> salidas = intentos.stream().map(CompletableFuture::join).toList();
        assertThat(salidas).containsExactlyInAnyOrder("ok", "AP-CU162-11");
        assertThat(eventos("respondido", reclamo)).hasSize(1);
    }
}
