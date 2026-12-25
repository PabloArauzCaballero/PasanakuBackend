package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.RepublicarDiligencias;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La mitad productora de {@code contratos/pactos/cumplimiento-nucleo-financiero-diligencia-elevada.json}: la aprobacion y la
 * puesta al dia, con el rol real del servicio.
 */
class DiligenciaElevadaPactoContratoTest extends BaseDeCumplimiento {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final RepublicarDiligencias republicar =
            new RepublicarDiligencias(new Datos(dsl), new DiligenciaRepositorio(), new Outbox("cumplimiento"));

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/cumplimiento-nucleo-financiero-diligencia-elevada.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static TreeSet<String> claves(JsonNode nodo) {
        var s = new TreeSet<String>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private UUID personaConDiligencia(String nivel, List<String> papeles) {
        ContextoSesion ctx = contexto();
        elevar(ctx, nivel, papeles);
        return ctx.usuarioId();
    }

    private void elevar(ContextoSesion ctx, String nivel, List<String> papeles) {
        transaccion.execute(e -> diligenciaCU.ejecutar(
                new EntradaDiligencia(
                        ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()), ctx.usuarioId(), nivel, papeles),
                ComoElServicio.operador(ctx)));
    }

    /** Los avisos publicados de esa persona, del primero al ultimo. */
    private static List<JsonNode> avisos(UUID usuario) throws IOException {
        var filas = dslFixtura.fetch(
                """
                SELECT payload::text AS cuerpo FROM cumplimiento.evento_dominio
                 WHERE tipo = 'cumplimiento.diligencia_elevada' AND payload ->> 'usuarioId' = ?
                 ORDER BY ocurrido_en
                """,
                usuario.toString());
        var salida = new ArrayList<JsonNode>();
        for (var f : filas) {
            salida.add(JSON.readTree(f.get("cuerpo", String.class)));
        }
        return salida;
    }

    private int republicarTodo(int porTramo) {
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        int total = 0;
        Optional<UUID> desde = Optional.empty();
        do {
            Optional<UUID> despuesDe = desde;
            var tramo = transaccion.execute(e -> republicar.tramo(despuesDe, porTramo, ctx));
            total += tramo.publicadas();
            desde = tramo.ultima();
        } while (desde.isPresent());
        return total;
    }

    private int personasConCompletas() {
        return contar(
                """
                SELECT count(DISTINCT usuario_id)::int FROM cumplimiento.debida_diligencia
                 WHERE estado = 'COMPLETA' AND completada_en IS NOT NULL AND tipo <> 'CONTINUA'
                """);
    }

    @Test
    @DisplayName("correcto: la aprobacion publica exactamente los campos del pacto, con la fecha de la decision en UTC")
    void aprobacion() throws IOException {
        var pacto = pacto();
        UUID usuario = personaConDiligencia("ESTANDAR", List.of("CEDULA", "DOMICILIO"));

        var cuerpo = avisos(usuario).getLast();

        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos"))).isEqualTo(claves(pacto.get("ejemplo")));
        assertThat(cuerpo.get("nivel").asText()).isEqualTo("ESTANDAR");
        var decidida = OffsetDateTime.parse(cuerpo.get("elevadaEn").asText());
        assertThat(decidida.getOffset()).isEqualTo(ZoneOffset.UTC);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND completada_en = ?::timestamptz",
                        usuario,
                        decidida))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: la puesta al dia publica la ultima de cada persona, una por persona, con su fecha original")
    void puestaAlDia() throws IOException {
        ContextoSesion dos = contexto();
        elevar(dos, "ESTANDAR", List.of("CEDULA", "DOMICILIO"));
        elevar(dos, "AMPLIADA", List.of("CEDULA", "DOMICILIO", "INGRESOS"));
        UUID una = personaConDiligencia("ESTANDAR", List.of("CEDULA", "DOMICILIO"));
        var original = avisos(dos.usuarioId()).getLast();

        assertThat(republicarTodo(1)).isEqualTo(personasConCompletas());

        assertThat(avisos(una)).hasSize(2);
        assertThat(avisos(dos.usuarioId())).hasSize(3);
        var repetida = avisos(dos.usuarioId()).getLast();
        assertThat(repetida.get("nivel").asText()).isEqualTo("AMPLIADA");
        assertThat(repetida.get("nivelRiesgo")).isEqualTo(original.get("nivelRiesgo"));
        assertThat(OffsetDateTime.parse(repetida.get("elevadaEn").asText()))
                .isCloseTo(
                        OffsetDateTime.parse(original.get("elevadaEn").asText()),
                        org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MICROS));
    }

    @Test
    @DisplayName("invalido: lo que no se aprobo no se publica")
    void sinAprobar() throws IOException {
        UUID observada = personaConDiligencia("AMPLIADA", List.of("CEDULA"));

        republicarTodo(200);

        assertThat(avisos(observada)).isEmpty();
    }
}
