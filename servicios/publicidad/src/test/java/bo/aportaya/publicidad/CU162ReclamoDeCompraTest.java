package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import bo.aportaya.publicidad.consumo.ConsumidorDeResolucionesKafka;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 del lado de la compra, contra PostgreSQL real y los dobles declarados de nucleo (regla 65): se congela antes de
 * avisar, la decision se aplica una sola vez y nada figura pagado antes de que el nucleo lo confirme.
 */
class CU162ReclamoDeCompraTest extends BaseDeCompras {

    private static final String MOTIVO = "Entregado en la puerta y sin codigo.";

    DobleDeReclamosDeNucleo retenciones;
    CU162ReclamoDeEntrega cu162;
    ConsumidorDeResolucionesKafka resoluciones;

    @BeforeEach
    void prepararReclamos() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.dia_no_habil (id, fecha, descripcion, alcance)
                SELECT gen_random_uuid(), make_date(extract(year FROM now())::int, 1, 1), 'SINTETICO', 'NACIONAL'
                 WHERE NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil
                                    WHERE extract(year FROM fecha) = extract(year FROM now()))
                """);
        retenciones = new DobleDeReclamosDeNucleo();
        cu162 = new CU162ReclamoDeEntrega(
                cu139,
                new CompraAAliadoRepositorio(),
                new ReclamoDeEntregaRepositorio(),
                retenciones,
                nucleo,
                new AutorizacionDeEntrega(new RolesDelSocio(new VinculosDelSocioRepositorio())),
                eventosDelReclamo(),
                3,
                true);
        resoluciones = new ConsumidorDeResolucionesKafka(new Datos(dsl), cu162, transaccion.getTransactionManager());
    }

    @Test
    @DisplayName("Abrir congela primero y avisa una sola vez; mientras tanto la persona no puede cancelar")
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
    @DisplayName("Solo quien atiende ventas de ese negocio reclama; quien compro y los ajenos, 404")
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
    @DisplayName("Nucleo caido: no se avisa nada hasta que congela; lo retoma el trabajo")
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
    @DisplayName("Si nucleo no admite el reclamo (vencida o cerrada), no queda nada: AP-CU162-08")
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
    @DisplayName("A favor del negocio: PAGADA con la transaccion del nucleo; el evento repetido no hace nada mas")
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
    @DisplayName("A favor del cliente: LIBERADA, el stock vuelve una vez y la decision contraria se rechaza")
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
    @DisplayName("Nucleo caido al decidir: ni pagada ni avisada; el trabajo la termina despues")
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
    @DisplayName("Si quien compro muestra su codigo, el reclamo se cierra sin decision")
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

    // ------------------------------------------------------------------ apoyo

    private CU162ReclamoDeEntrega.Abierto reclamar(Vista compra) {
        return cu162.reclamar(socio, compra.compraId(), MOTIVO, contextoDe(representante));
    }

    private UUID reclamoDe(Vista compra) {
        return dslFixtura
                .fetchOne("SELECT reclamo_id FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, UUID.class);
    }

    private static String resolucion(Vista compra, UUID reclamo, String aFavorDe) {
        return "{\"reclamoId\":\"" + reclamo + "\",\"compraId\":\"" + compra.compraId() + "\",\"resolucion\":\""
                + aFavorDe + "\"}";
    }

    private List<JsonNode> eventos(String hecho, UUID reclamo) throws IOException {
        List<JsonNode> todos = new ArrayList<>();
        for (var f : dslFixtura.fetch(
                "SELECT payload::text FROM publicidad.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "publicidad.reclamo_de_entrega_" + hecho,
                reclamo)) {
            todos.add(JSON.readTree(f.get(0, String.class)));
        }
        return todos;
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
