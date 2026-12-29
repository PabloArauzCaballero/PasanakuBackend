package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionResuelta;
import bo.aportaya.kyc.infraestructura.ResolucionRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S3.M4 · la mitad PRODUCTORA del pacto {@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}: la decision
 * escrita en {@code kyc.verificacion_kyc} y la fila que deja en {@code kyc.evento_dominio} se comparan contra el MISMO
 * archivo que lee la mitad consumidora (la prueba homonima de identidad). PostgreSQL real con el esquema de
 * {@code sql/aplicar.sql}; datos sinteticos (UUID al azar, sin personas).
 */
class VerificacionResueltaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static DSLContext dsl;
    private static final ResolucionRepositorio RESOLUCIONES = new ResolucionRepositorio();
    private static final AvisoDeVerificacionResuelta AVISO = new AvisoDeVerificacionResuelta(new Outbox("kyc"));

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        // Sin pool ni Spring: una conexion por prueba de contrato alcanza, y no suma dependencias al modulo.
        dsl = DSL.using(contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
    }

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/kyc-identidad-verificacion-resuelta.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private static Set<String> enumerado(JsonNode pacto, String campo) {
        String texto = pacto.get("campos").get(campo).asText();
        String valores = texto.contains("(") ? texto.substring(0, texto.indexOf('(')) : texto;
        return new TreeSet<>(Arrays.asList(valores.replace(" ", "").split("\\|")));
    }

    private static UUID expediente(String nivelSolicitado, String estado) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO kyc.verificacion_kyc (id, usuario_id, nivel_solicitado, estado, iniciada_en)
                VALUES (?, ?, ?, ?, now())
                """,
                id,
                UUID.randomUUID(),
                nivelSolicitado,
                estado);
        return id;
    }

    /** La decision y su aviso en UNA transaccion, como lo hace el caso de uso. */
    private static void decidir(UUID verificacionId, String estado, UUID revisor, OffsetDateTime ahora) {
        dsl.transaction(cfg -> {
            DSLContext tx = DSL.using(cfg);
            var resolucion = RESOLUCIONES.resolver(
                    tx, verificacionId, estado, "APROBADA".equals(estado) ? null : "foto ilegible", revisor, ahora);
            AVISO.emitir(tx, resolucion, revisor, ahora, UUID.randomUUID());
        });
    }

    private static Record aviso(UUID verificacionId) {
        return dsl.fetchOne(
                """
                SELECT id, tipo, agregado, agregado_id, payload::text AS cuerpo, correlation_id
                  FROM kyc.evento_dominio WHERE tipo = ? AND agregado_id = ?
                """,
                AvisoDeVerificacionResuelta.TIPO,
                verificacionId);
    }

    @Test
    @DisplayName(
            "correcto: la aprobacion deja en el outbox EXACTAMENTE los campos del pacto, con su tipo, topico y agregado")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        UUID verificacion = expediente("AVANZADO", "EN_REVISION");
        UUID revisor = UUID.randomUUID();
        OffsetDateTime ahora = OffsetDateTime.of(2026, 12, 4, 8, 0, 0, 0, ZoneOffset.ofHours(-4));

        decidir(verificacion, "APROBADA", revisor, ahora);

        Record fila = aviso(verificacion);
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));
        assertThat(fila.get("tipo", String.class)).isEqualTo(pacto.get("tipo").asText());
        assertThat("aportaya." + fila.get("tipo", String.class))
                .isEqualTo(pacto.get("topico").asText());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        assertThat(fila.get("agregado_id", UUID.class)).isEqualTo(verificacion);
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos")));
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("ejemplo")));
        pacto.get("consumidorExige")
                .forEach(c -> assertThat(cuerpo.hasNonNull(c.asText())).isTrue());
        assertThat(cuerpo.get("decision").asText()).isEqualTo("APROBADA");
        // AVANZADO se publica como COMPLETO: la misma regla que aplicaba identidad (RevisionRepositorio.java:209).
        assertThat(cuerpo.get("nivelKyc").asText()).isEqualTo("COMPLETO");
        assertThat(UUID.fromString(cuerpo.get("revisadaPor").asText())).isEqualTo(revisor);
        assertThat(OffsetDateTime.parse(cuerpo.get("resueltaEn").asText()))
                .isEqualTo(ahora.withOffsetSameInstant(ZoneOffset.UTC));
        assertThat(OffsetDateTime.parse(cuerpo.get("resueltaEn").asText()).getOffset())
                .isEqualTo(ZoneOffset.UTC);
        assertThat(fila.get("id", UUID.class)).isNotNull();
        assertThat(fila.get("correlation_id", UUID.class)).isNotNull();
        assertThat(dsl.fetchValue("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", verificacion))
                .isEqualTo("APROBADA");
    }

    @Test
    @DisplayName(
            "limite: el rechazo no otorga nivel (NINGUNO) y decision y nivel caen dentro de los enumerados del pacto")
    void rechazoDentroDelPacto() throws IOException {
        JsonNode pacto = pacto();
        UUID verificacion = expediente("INTERMEDIO", "PENDIENTE");

        decidir(verificacion, "RECHAZADA", UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));

        JsonNode cuerpo = JSON.readTree(aviso(verificacion).get("cuerpo", String.class));
        assertThat(cuerpo.get("decision").asText()).isEqualTo("RECHAZADA").isIn(enumerado(pacto, "decision"));
        assertThat(cuerpo.get("nivelKyc").asText()).isEqualTo("NINGUNO").isIn(enumerado(pacto, "nivelKyc"));
    }

    @Test
    @DisplayName(
            "condicion 125: la renovacion dice cuando fue la PRIMERA aprobacion; un rechazo sin ninguna no la lleva")
    void primeraAprobacion() throws IOException {
        UUID primera = expediente("BASICO", "EN_REVISION");
        OffsetDateTime hace = OffsetDateTime.of(2025, 11, 20, 8, 0, 0, 0, ZoneOffset.UTC);
        decidir(primera, "APROBADA", UUID.randomUUID(), hace);
        assertThat(primeraEn(primera)).isEqualTo("2025-11-20T08:00:00Z");

        UUID renovacion = expediente("BASICO", "EN_REVISION");
        dsl.execute(
                "UPDATE kyc.verificacion_kyc SET usuario_id = (SELECT usuario_id FROM kyc.verificacion_kyc WHERE id = ?) WHERE id = ?",
                primera,
                renovacion);
        decidir(renovacion, "APROBADA", UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));
        assertThat(primeraEn(renovacion)).isEqualTo("2025-11-20T08:00:00Z");

        UUID rechazada = expediente("BASICO", "EN_REVISION");
        decidir(rechazada, "RECHAZADA", UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));
        assertThat(primeraEn(rechazada)).isEmpty();
    }

    private static String primeraEn(UUID verificacion) throws IOException {
        return JSON.readTree(aviso(verificacion).get("cuerpo", String.class))
                .path("primeraAprobacionEn")
                .asText();
    }

    @Test
    @DisplayName("invalido: un expediente ya resuelto no se vuelve a decidir y no deja un segundo aviso")
    void yaResueltoNoEmiteOtraVez() {
        UUID verificacion = expediente("BASICO", "EN_REVISION");
        decidir(verificacion, "APROBADA", UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC));

        assertThatThrownBy(
                        () -> decidir(verificacion, "RECHAZADA", UUID.randomUUID(), OffsetDateTime.now(ZoneOffset.UTC)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Ese expediente ya fue resuelto.");

        assertThat(dsl.fetchCount(
                        DSL.table(DSL.name("kyc", "evento_dominio")),
                        DSL.field("agregado_id").eq(verificacion)))
                .as("la segunda decision se revierte entera: ni la fila ni el aviso")
                .isEqualTo(1);
        assertThat(dsl.fetchValue("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", verificacion))
                .isEqualTo("APROBADA");
    }
}
