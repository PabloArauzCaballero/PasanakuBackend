package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import bo.aportaya.grupos.aplicacion.ConsultarMisRetirosDeGrupos;
import bo.aportaya.grupos.dominio.MiRetiroDeGrupo;
import bo.aportaya.grupos.infraestructura.MisRetirosDeGruposRepositorio;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-215 · la mitad PRODUCTORA de {@code contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json}. */
class CU65RepartoDelCierreTest extends BaseDeCicloCompleto {

    private static final String PACTO = "contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName(
            "Dado un grupo que termina con alguien retirado · Cuando corre el aviso del reparto · Entonces sale una sola vez, con la bolsa completa, los turnos cobrados y quien se fue")
    void unAvisoPorGrupo() throws IOException {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        SalidaDe retiro = seVa(turnos.get(2));
        entregarHastaTerminar(grupo, turnos.subList(0, 2), turnos.get(2));

        assertThat(avisos(grupo)).as("en curso no se avisa").isZero();
        assertThat(cerrar()).contains(grupo);
        avisar();
        avisar();

        assertThat(avisos(grupo)).isEqualTo(1);
        JsonNode carga = carga(grupo);
        JsonNode pacto = pacto();
        assertThat(claves(carga)).isEqualTo(claves(pacto.get("campos")));
        for (String lista : List.of("turnos", "retirados")) {
            assertThat(claves(carga.get(lista).get(0)))
                    .isEqualTo(claves(pacto.get("ejemplo").get(lista).get(0)));
        }
        assertThat(carga.get("bolsa").asText())
                .isEqualTo(uno(
                        "SELECT (monto_aporte * num_periodos)::numeric(14,2) FROM grupos.grupo WHERE id = ?", grupo));
        assertThat(carga.get("turnos"))
                .extracting(t -> t.get("entregaId").asText())
                .containsExactly(
                        entregaDe(turnos.get(0)).toString(),
                        entregaDe(turnos.get(1)).toString());
        assertThat(carga.get("retirados")).hasSize(1);
        assertThat(carga.get("retirados").get(0).get("solicitudId").asText())
                .isEqualTo(retiro.solicitudId().toString());
        assertThat(carga.get("retirados").get(0).get("maximo").asText()).isEqualTo("100.00");
        assertThat(carga.get("retirados").get(0).get("deuda").asText()).isEqualTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado alguien que se fue sin nada a favor · Cuando el grupo termina · Entonces el aviso también lo nombra, y el libro dice si se le debe algo")
    void quienSeFueEnCero() throws IOException {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        UUID retiro = pedirRetiro(turnos.get(2), "0.00").solicitudId();
        entregarHastaTerminar(grupo, turnos.subList(0, 2), turnos.get(2));
        assertThat(cerrar()).contains(grupo);

        avisar();

        var retirados = carga(grupo).get("retirados");
        assertThat(retirados).hasSize(1);
        assertThat(retirados.get(0).get("solicitudId").asText()).isEqualTo(retiro.toString());
        assertThat(retirados.get(0).get("maximo").asText()).isEqualTo("0.00");
    }

    @Test
    @DisplayName(
            "rechaza: un grupo con un turno cobrado sin su entrega no se reparte solo, y queda contado para revisar")
    void sinElDatoDeUnaEntrega() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        seVa(turnos.get(2));
        entregarHastaTerminar(grupo, turnos.subList(0, 2), turnos.get(2));
        assertThat(cerrar()).contains(grupo);
        int antes = sinDato();
        dslFixtura.execute(
                "UPDATE grupos.turno SET entrega_id = NULL WHERE id = ?",
                turnos.get(0).id());

        avisar();

        assertThat(avisos(grupo)).isZero();
        assertThat(sinDato()).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName(
            "Dado alguien que se retira con plata a favor · Cuando mira sus retiros · Entonces ve que espera al cierre, cuánto y desde cuándo, y nadie más lo ve")
    void loQueVeQuienSeFue() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        SalidaDe retiro = seVa(turnos.get(2));

        var espera = misRetiros(turnos.get(2), grupo);
        assertThat(espera).singleElement().satisfies(r -> {
            assertThat(r.solicitudId()).isEqualTo(retiro.solicitudId());
            assertThat(r.estado()).isEqualTo(MiRetiroDeGrupo.Estado.ESPERA_AL_CIERRE);
            assertThat(r.estimado().orElseThrow().monto()).isEqualByComparingTo("100.00");
            assertThat(r.desde().orElseThrow().toString())
                    .isEqualTo(uno("SELECT max(fecha_entrega_prevista) FROM grupos.periodo WHERE grupo_id = ?", grupo));
        });
        assertThat(misRetiros(turnos.get(0), grupo)).isEmpty();

        entregarHastaTerminar(grupo, turnos.subList(0, 2), turnos.get(2));
        assertThat(cerrar()).contains(grupo);
        assertThat(misRetiros(turnos.get(2), grupo)).singleElement().satisfies(r -> {
            assertThat(r.estado()).isEqualTo(MiRetiroDeGrupo.Estado.EN_REPARTO);
            assertThat(r.desde()).isEmpty();
        });
    }

    @Test
    @DisplayName(
            "Dado un grupo que termina sin que nadie se vaya · Cuando corre el aviso del reparto · Entonces no lleva retirados")
    void sinRetirados() throws IOException {
        UUID grupo = iniciado();
        for (Turno t : turnos(grupo)) {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID());
        }
        assertThat(cerrar()).contains(grupo);

        avisar();

        assertThat(carga(grupo).get("retirados")).isEmpty();
        assertThat(carga(grupo).get("turnos")).hasSize(3);
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private record SalidaDe(UUID solicitudId) {}

    private SalidaDe seVa(Turno t) {
        return new SalidaDe(pedirRetiro(t, "100.00").solicitudId());
    }

    private void entregarHastaTerminar(UUID grupo, List<Turno> cobran, Turno sinDueno) {
        for (Turno t : cobran) {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID());
        }
        dslFixtura.execute("UPDATE grupos.periodo SET estado = 'CERRADO' WHERE id = ?", sinDueno.periodoId());
    }

    private static AvisarRepartoDelCierre repartos() {
        return new AvisarRepartoDelCierre(new Datos(dsl), new RepartoDelGrupoRepositorio(), new Outbox("grupos"));
    }

    private void avisar() {
        comoServicio(() -> repartos()
                .avisar(
                        500,
                        AvisarRepartoDelCierre.NADA,
                        new Traza(UUID.randomUUID().toString())));
    }

    private int avisos(UUID grupo) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ?",
                grupo);
    }

    private JsonNode carga(UUID grupo) throws IOException {
        return JSON.readTree(uno(
                "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ?",
                grupo));
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(PACTO)));
    }

    private static int sinDato() {
        return comoServicio(
                () -> repartos().sinDatoDeEntrega(new Traza(UUID.randomUUID().toString())));
    }

    /** Solo los de ese grupo: la gente de prueba se repite entre los grupos de la clase. */
    private static List<MiRetiroDeGrupo> misRetiros(Turno t, UUID grupo) {
        var usuario =
                UUID.fromString(uno("SELECT usuario_id FROM grupos.participante WHERE id = ?", t.participanteId()));
        return comoServicio(() -> new ConsultarMisRetirosDeGrupos(new Datos(dsl), new MisRetirosDeGruposRepositorio())
                        .listar(
                                Optional.empty(),
                                20,
                                ContextoSesion.de(
                                        usuario,
                                        "PARTICIPANTE",
                                        new Traza(UUID.randomUUID().toString()))))
                .items()
                .stream()
                .filter(r -> r.grupoId().equals(grupo))
                .toList();
    }
}
