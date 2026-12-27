package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado.TurnoDevuelto;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-215 · que dice {@code grupos} de una entrega que el banco devolvio: si el turno tiene dueño se paga de nuevo; si no, su plata
 * entra al reparto ({@code sinNuevaEntrega}). La otra mitad del pacto es {@code CU215SinNuevaEntregaTest} de nucleo-financiero.
 */
class CU65RepartoConDevueltaTest extends BaseDeCicloCompleto {

    private static final String PACTO = "contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final OffsetDateTime pago = OffsetDateTime.now().minusHours(3);

    @Test
    @DisplayName(
            "Dado quien se fue sin cobrar y a quien igual se le pagó · Cuando el banco devuelve ese pago y el grupo termina · Entonces el aviso dice que no se hace de nuevo y nombra a quien se fue, como en el pacto")
    void yaNoSeEntrega() throws IOException {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        UUID retiro = pedirRetiro(ultimo, "100.00").solicitudId();
        cobranTodos(grupo, turnos);
        devolver(grupo, ultimo);
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);

        avisar();
        avisar();

        assertThat(avisos(grupo)).hasSize(1);
        var aviso = avisos(grupo).get(0);
        var ejemplo = pacto().get("ejemplo");
        assertThat(claves(aviso)).isEqualTo(claves(ejemplo));
        for (String lista : List.of("turnos", "retirados")) {
            assertThat(aviso.get(lista)).as(lista).hasSameSizeAs(ejemplo.get(lista));
            assertThat(claves(aviso.get(lista).get(0)))
                    .isEqualTo(claves(ejemplo.get(lista).get(0)));
        }
        assertThat(textos(aviso.get("sinNuevaEntrega")))
                .containsExactly(entregaDe(ultimo).toString());
        assertThat(aviso.get("retirados").get(0).get("solicitudId").asText()).isEqualTo(retiro.toString());
    }

    @Test
    @DisplayName(
            "Dado un grupo que ya avisó su cierre · Cuando el banco devuelve el pago de quien se había ido · Entonces sale otro aviso con esa entrega, una sola vez")
    void devueltaDespuesDelCierre() throws IOException {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        UUID retiro = pedirRetiro(ultimo, "100.00").solicitudId();
        cobranTodos(grupo, turnos);
        assertThat(cerrar()).contains(grupo);
        avisar();
        assertThat(avisos(grupo).get(0).get("retirados")).isEmpty();

        devolver(grupo, ultimo);
        avisar();
        avisar();

        assertThat(avisos(grupo)).hasSize(2);
        var otro = avisos(grupo).get(1);
        assertThat(otro.get("turnos")).hasSize(2);
        assertThat(textos(otro.get("sinNuevaEntrega")))
                .containsExactly(entregaDe(ultimo).toString());
        assertThat(otro.get("retirados").get(0).get("solicitudId").asText()).isEqualTo(retiro.toString());
    }

    @Test
    @DisplayName(
            "Dado un pago devuelto de quien todavía lo tiene que cobrar, siga en el grupo o se haya ido después de cobrar · Cuando el grupo avisa su cierre · Entonces sigue en la lista de turnos y no se le devuelve además lo que aportó")
    void sePagaDeNuevo() throws IOException {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        cobranTodos(grupo, turnos);
        assertThat(pedirRetiro(turnos.get(0), "300.00").posicion().tipo().name())
                .isNotEqualTo("ACREEDORA");
        assertThat(cerrar()).contains(grupo);
        devolver(grupo, turnos.get(0));
        devolver(grupo, turnos.get(1));

        avisar();

        var aviso = avisos(grupo).get(0);
        assertThat(aviso.get("turnos")).hasSize(3);
        assertThat(aviso.get("turnos").get(0).get("participanteId").asText())
                .isEqualTo(turnos.get(0).participanteId().toString());
        assertThat(aviso.get("sinNuevaEntrega")).isEmpty();
        assertThat(aviso.get("retirados")).isEmpty();
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private void cobranTodos(UUID grupo, List<Turno> turnos) {
        turnos.forEach(t -> {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), pago);
        });
    }

    private void devolver(UUID grupo, Turno t) {
        var caso = new DevolverTurnoCobrado(new Datos(dsl), new TurnoRepositorio());
        comoServicio(() -> caso.procesar(new TurnoDevuelto(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                t.periodoId(),
                t.id(),
                UUID.randomUUID(),
                entregaDe(t),
                pago.plusHours(1))));
    }

    private static void pasoLaFechaDe(Turno t) {
        dslFixtura.execute(
                """
                UPDATE grupos.periodo SET fecha_inicio = ?, fecha_limite_pago = ?, fecha_fin_gracia = ?, fecha_entrega_prevista = ?
                 WHERE id = ?
                """,
                LocalDate.now().minusDays(9),
                LocalDate.now().minusDays(7),
                LocalDate.now().minusDays(5),
                LocalDate.now().minusDays(3),
                t.periodoId());
    }

    private void avisar() {
        var aviso = new AvisarRepartoDelCierre(new Datos(dsl), new RepartoDelGrupoRepositorio(), new Outbox("grupos"));
        comoServicio(() -> aviso.avisar(
                500, AvisarRepartoDelCierre.NADA, new Traza(UUID.randomUUID().toString())));
    }

    private static List<JsonNode> avisos(UUID grupo) {
        return dslFixtura
                .fetch(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ? ORDER BY ocurrido_en",
                        grupo)
                .map(f -> {
                    try {
                        return JSON.readTree(f.get(0, String.class));
                    } catch (IOException ilegible) {
                        throw new IllegalStateException(ilegible);
                    }
                });
    }

    private static List<String> textos(JsonNode lista) {
        var salida = new java.util.ArrayList<String>();
        lista.forEach(n -> salida.add(n.asText()));
        return salida;
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        return JSON.readTree(Files.readString(p.resolve(PACTO)));
    }
}
