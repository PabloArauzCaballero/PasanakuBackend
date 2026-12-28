package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 del lado de la compra, contra PostgreSQL real y los dobles declarados de nucleo (regla 65): se congela antes de
 * avisar, la decision se aplica una sola vez y nada figura pagado antes de que el nucleo lo confirme.
 */
class CU162ReclamoDeCompraTest extends BaseDeReclamoDeCompra {

    @Test
    @DisplayName(
            "Dado una compra sin entregar · Cuando el negocio reclama · Entonces primero se congela, se avisa una sola vez y la persona no puede cancelar")
    void abrir() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        var uno = reclamar(compra);
        var otro = reclamar(compra);

        assertThat(otro).isEqualTo(uno);
        assertThat(retenciones.congeladas).hasSize(1);
        assertThat(uno.responderHasta().toInstant()).isAfter(Instant.now().plus(Duration.ofDays(2)));
        var abiertos = eventos("abierto", uno.reclamoId());
        assertThat(abiertos).hasSize(1);
        assertThat(abiertos.get(0).path("monto").asText()).isEqualTo("120.00");
        assertThat(abiertos.get(0).path("clienteId").asText()).isEqualTo(comprador.toString());
        assertThat(abiertos.get(0).path("abiertoPor").asText()).isEqualTo(representante.toString());
        cumpleElEsquema("abierto", abiertos.get(0));
        assertThatThrownBy(() ->
                        cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-06"));
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "Dado una compra de un negocio · Cuando quiere reclamar quien compro o un ajeno · Entonces recibe 404 y solo reclama quien atiende sus ventas")
    void ajenos() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        for (UUID ajeno : List.of(comprador, fixtura.usuario())) {
            assertThatThrownBy(() -> cu162.reclamar(socio, compra.compraId(), MOTIVO, contextoDe(ajeno)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        }
        assertThat(retenciones.claves).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado el nucleo caido · Cuando se abre el reclamo · Entonces no se avisa nada hasta que congela y lo retoma el trabajo")
    void caidoAlCongelar() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        retenciones.alCongelar = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> reclamar(compra)).isInstanceOf(BilleteraNoDisponible.class);
        UUID reclamo = reclamoDe(compra);
        assertThat(eventos("abierto", reclamo)).isEmpty();

        retenciones.alCongelar = Resultado.HECHO;
        adelanto = Duration.ofMinutes(2);
        cu162.retomar(100);
        assertThat(eventos("abierto", reclamo)).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado una compra vencida o cerrada en el nucleo · Cuando se reclama · Entonces recibe AP-CU162-08 y no queda nada")
    void nucleoNoAdmite() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        retenciones.alCongelar = Resultado.YA_CERRADA;
        assertThatThrownBy(() -> reclamar(compra))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU162-08"));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE id = ? AND reclamo_id IS NOT NULL",
                        compra.compraId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un reclamo decidido a favor del negocio · Cuando llega la decision dos veces · Entonces la compra queda PAGADA una sola vez con la transaccion del nucleo")
    void aFavorDelNegocio() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID reclamo = reclamar(compra).reclamoId();
        UUID evento = UUID.randomUUID();
        String cuerpo = resolucion(compra, reclamo, "NEGOCIO");

        assertThat(resoluciones.procesar(evento, UUID.randomUUID(), cuerpo)).isTrue();
        assertThat(resoluciones.procesar(evento, UUID.randomUUID(), cuerpo)).isFalse();
        assertThat(resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), cuerpo))
                .as("la misma decision con otro id de evento")
                .isTrue();

        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(nucleo.pagos).hasSize(1);
        var terminados = eventos("terminado", reclamo);
        assertThat(terminados).hasSize(1);
        assertThat(terminados.get(0).path("resultado").asText()).isEqualTo("A_FAVOR_DEL_NEGOCIO");
        cumpleElEsquema("terminado", terminados.get(0));
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reclamo decidido a favor del cliente · Cuando se ejecuta · Entonces queda LIBERADA, el stock vuelve una vez y la decision contraria se rechaza")
    void aFavorDelCliente() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID reclamo = reclamar(compra).reclamoId();
        resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "CLIENTE"));
        resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "CLIENTE"));

        assertThat(estado(compra.compraId())).isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.pagos).isEmpty();
        assertThat(eventos("terminado", reclamo)).hasSize(1);
        assertThatThrownBy(() -> resoluciones.procesar(
                        UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "NEGOCIO")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> resoluciones.procesar(
                        UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, UUID.randomUUID(), "CLIENTE")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName(
            "Dado el nucleo caido al decidir · Cuando se ejecuta la decision · Entonces no hay pago ni aviso y el trabajo la termina despues")
    void caidoAlResolver() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID reclamo = reclamar(compra).reclamoId();
        retenciones.alResolver = Resultado.NO_DISPONIBLE;
        resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "NEGOCIO"));
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(eventos("terminado", reclamo)).isEmpty();

        retenciones.alResolver = Resultado.HECHO;
        cu162.retomar(100);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(eventos("terminado", reclamo)).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un reclamo abierto · Cuando quien compro muestra su codigo · Entonces el reclamo se cierra sin decision")
    void elCodigoCierra() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID reclamo = reclamar(compra).reclamoId();
        assertThat(confirmar(compra, UUID.randomUUID().toString(), representante)
                        .estado())
                .isEqualTo("PAGADA");

        var cerrados = eventos("cerrado", reclamo);
        assertThat(cerrados).hasSize(1);
        assertThat(cerrados.get(0).path("causa").asText()).isEqualTo("ENTREGADA_CON_CODIGO");
        cumpleElEsquema("cerrado", cerrados.get(0));
        assertThat(eventos("terminado", reclamo)).hasSize(1);
    }

    /** Mismos campos que el pacto de {@code contratos/esquemas-eventos}: ni uno mas ni uno menos. */
    private static void cumpleElEsquema(String hecho, JsonNode cuerpo) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos"))) {
            raiz = raiz.getParent();
        }
        JsonNode esquema = JSON.readTree(Files.readString(
                raiz.resolve("contratos/esquemas-eventos/publicidad.reclamo_de_entrega_" + hecho + ".json")));
        List<String> campos = new ArrayList<>();
        cuerpo.fieldNames().forEachRemaining(campos::add);
        List<String> pactados = new ArrayList<>();
        esquema.path("properties").fieldNames().forEachRemaining(pactados::add);
        assertThat(campos).containsExactlyInAnyOrderElementsOf(pactados);
    }
}
