package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CierreDelCicloDelGrupo;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · {@code grupos.ciclo_cerrado}: al cerrarse el ULTIMO periodo del grupo, el grupo pasa a FINALIZADO y el
 * evento sale una sola vez por el outbox, en la misma transaccion. Sobre PostgreSQL real con el rol de produccion
 * ({@code SET LOCAL ROLE svc_grupos}); datos sinteticos. Es tambien la mitad PRODUCTORA del pacto
 * {@code contratos/pactos/grupos-transparencia-ciclo-cerrado.json}. No cubre el broker ni el relevo del outbox.
 */
class CUCierreDelCicloDelGrupoTest extends BaseDeInicio {

    private static final String PACTO = "contratos/pactos/grupos-transparencia-ciclo-cerrado.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    private CierreDelCicloDelGrupo cierre;

    @BeforeEach
    void prepararCierre() {
        cierre = new CierreDelCicloDelGrupo(
                new Datos(dsl),
                new CalendarioDelGrupoRepositorio(),
                new TurnoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"));
    }

    @Test
    @DisplayName("correcto · con el ultimo periodo LIQUIDADO y ninguno vivo el grupo pasa a FINALIZADO y emite UN "
            + "grupos.ciclo_cerrado con los campos del pacto; una segunda vuelta no emite nada (duplicado)")
    void cierraElCicloUnaSolaVez() throws IOException {
        UUID grupo = enCursoConPeriodos("LIQUIDADO", "LIQUIDADO", "LIQUIDADO");

        List<UUID> primera = cerrarConRolReal();
        List<UUID> segunda = cerrarConRolReal();

        assertThat(primera).contains(grupo);
        assertThat(segunda).doesNotContain(grupo);
        assertThat(estado(grupo)).isEqualTo("FINALIZADO");
        assertThat(eventos(grupo)).isEqualTo(1);
        JsonNode carga = carga(grupo);
        assertThat(claves(carga)).isEqualTo(claves(pacto().get("campos")));
        assertThat(carga.get("grupoId").asText()).isEqualTo(grupo.toString());
        assertThat(carga.get("ciclo").asText()).isEqualTo("1");
        assertThat(OffsetDateTime.parse(carga.get("cerradoEn").asText())).isNotNull();
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            assertThat(carga.get(exigido.asText())).as(exigido.asText()).isNotNull();
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        grupo,
                        "grupos.ciclo_cerrado"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite · CERRADO y LIQUIDADO mezclados cuentan; un periodo CANCELADO en el medio no lo impide")
    void cerradoLiquidadoYCanceladoCuentan() {
        UUID grupo = enCursoConPeriodos("LIQUIDADO", "CANCELADO", "CERRADO");

        assertThat(cerrarConRolReal()).contains(grupo);
        assertThat(estado(grupo)).isEqualTo("FINALIZADO");
    }

    @Test
    @DisplayName("limite · el ultimo periodo cerrado pero uno anterior todavia ABIERTO: el ciclo NO termino")
    void conUnPeriodoVivoNoCierra() {
        UUID grupo = enCursoConPeriodos("LIQUIDADO", "ABIERTO", "LIQUIDADO");

        assertThat(cerrarConRolReal()).doesNotContain(grupo);
        assertThat(estado(grupo)).isEqualTo("EN_CURSO");
        assertThat(eventos(grupo)).isZero();
    }

    @Test
    @DisplayName(
            "invalido · el ultimo periodo sin cerrar, un grupo SUSPENDIDO o uno que no esta en curso no cierran ciclo")
    void loQueNoEstaEnCursoONoTerminoNoCierra() {
        UUID sinCerrarElUltimo = enCursoConPeriodos("LIQUIDADO", "LIQUIDADO", "ABIERTO");
        UUID suspendido = enCursoConPeriodos("LIQUIDADO", "LIQUIDADO", "LIQUIDADO");
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
        // CONFORMADO si esta en curso (es donde lo deja el inicio): lo cubre CUCicloCompletoDelGrupoTest.
        UUID abierto = enCursoConPeriodos("LIQUIDADO", "LIQUIDADO", "LIQUIDADO");
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'ABIERTO_A_INSCRIPCION' WHERE id = ?", abierto);

        List<UUID> cerrados = cerrarConRolReal();

        assertThat(cerrados).doesNotContain(sinCerrarElUltimo, suspendido, abierto);
        assertThat(estado(suspendido)).isEqualTo("SUSPENDIDO");
        assertThat(estado(abierto)).isEqualTo("ABIERTO_A_INSCRIPCION");
        assertThat(eventos(sinCerrarElUltimo) + eventos(suspendido) + eventos(abierto))
                .isZero();
    }

    // --- armado -------------------------------------------------------------------------------------------------

    /** Un grupo iniciado con 3 periodos (CU-69), puesto EN_CURSO y con los estados de periodo dados. */
    private UUID enCursoConPeriodos(String uno, String dos, String tres) {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dslFixtura.execute(
                "UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?",
                LocalDate.now().plusDays(7),
                grupo);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, UUID.randomUUID(), de(organizador));
        });
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'EN_CURSO' WHERE id = ?", grupo);
        String[] estados = {uno, dos, tres};
        for (int n = 1; n <= 3; n++) {
            dslFixtura.execute(
                    "UPDATE grupos.periodo SET estado = ? WHERE grupo_id = ? AND numero = ?",
                    estados[n - 1],
                    grupo,
                    (short) n);
        }
        return grupo;
    }

    private List<UUID> cerrarConRolReal() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return cierre.cerrarLosTerminados(new Traza(UUID.randomUUID().toString()));
        });
    }

    private String estado(UUID grupo) {
        return dslFixtura
                .fetchOne("SELECT estado FROM grupos.grupo WHERE id = ?", grupo)
                .get(0, String.class);
    }

    private int eventos(UUID grupo) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                grupo,
                "grupos.ciclo_cerrado");
    }

    private JsonNode carga(UUID grupo) throws IOException {
        String json = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        grupo,
                        "grupos.ciclo_cerrado")
                .get(0, String.class);
        return JSON.readTree(json);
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
        return JSON.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }
}
