package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AperturaDelExpediente;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H4.S3.M4 · la mitad PRODUCTORA del pacto {@code contratos/pactos/kyc-identidad-verificacion-iniciada.json}: la
 * verificacion que abre {@code CU02IniciarVerificacion} y la fila que deja en {@code kyc.evento_dominio} se comparan
 * contra el MISMO archivo que leera la mitad consumidora en identidad. PostgreSQL real con el esquema de
 * {@code sql/aplicar.sql}; datos sinteticos (UUID al azar, numeros de documento inventados, sin personas).
 */
class VerificacionIniciadaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant AHORA = Instant.parse("2026-12-04T16:00:00Z");
    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static CU02IniciarVerificacion iniciar;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        var registros = new RegistroRepositorio();
        iniciar = new CU02IniciarVerificacion(
                new Datos(dsl),
                registros,
                new AperturaDelExpediente(registros, new AvisoDeVerificacionIniciada(new Outbox("kyc"))),
                Reloj.fijo(AHORA));
    }

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/kyc-identidad-verificacion-iniciada.json";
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

    private static DocumentoDeIdentidad carnet(LocalDate vence) {
        String numero = String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
        return DocumentoDeIdentidad.de(DocumentoDeIdentidad.Tipo.CI, numero, "pimienta-de-prueba", "BO", "SC", vence);
    }

    private static UUID abrir(UUID usuario, DocumentoDeIdentidad documento) {
        return transaccion.execute(t -> iniciar.ejecutar(
                usuario,
                documento,
                "cifrado:" + documento.hashNumero(),
                UUID.randomUUID().toString()));
    }

    private static Record aviso(UUID verificacionId) {
        return dsl.fetchOne(
                """
                SELECT id, tipo, agregado, agregado_id, payload::text AS cuerpo, correlation_id
                  FROM kyc.evento_dominio WHERE tipo = ? AND agregado_id = ?
                """,
                AvisoDeVerificacionIniciada.TIPO,
                verificacionId);
    }

    @Test
    @DisplayName(
            "correcto: abrir la verificacion deja en el outbox EXACTAMENTE los campos del pacto, con su tipo y topico")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        UUID usuario = UUID.randomUUID();

        UUID verificacion = abrir(usuario, carnet(LocalDate.of(2030, 1, 1)));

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
        assertThat(UUID.fromString(cuerpo.get("verificacionId").asText())).isEqualTo(verificacion);
        assertThat(UUID.fromString(cuerpo.get("usuarioId").asText())).isEqualTo(usuario);
        assertThat(cuerpo.get("nivelSolicitado").asText()).isEqualTo("BASICO");
        assertThat(OffsetDateTime.parse(cuerpo.get("iniciadaEn").asText())).isEqualTo(AHORA.atOffset(ZoneOffset.UTC));
        assertThat(OffsetDateTime.parse(cuerpo.get("iniciadaEn").asText()).getOffset())
                .isEqualTo(ZoneOffset.UTC);
        assertThat(fila.get("id", UUID.class)).isNotNull();
        assertThat(fila.get("correlation_id", UUID.class)).isNotNull();
    }

    @Test
    @DisplayName("limite: un documento que vence HOY todavia abre, y el aviso no lleva ningun dato de la persona")
    void venceHoySinDatosDePersonas() throws IOException {
        var documento = carnet(LocalDate.of(2026, 12, 4));

        UUID verificacion = abrir(UUID.randomUUID(), documento);

        String cuerpo = aviso(verificacion).get("cuerpo", String.class);
        assertThat(cuerpo)
                .doesNotContain(documento.hashNumero())
                .doesNotContain("cifrado:")
                .doesNotContain("SC");
        assertThat(claves(JSON.readTree(cuerpo))).isEqualTo(claves(pacto().get("campos")));
    }

    @Test
    @DisplayName("invalido: un segundo envio de la misma persona se revierte entero y no deja un segundo aviso")
    void segundoEnvioNoEmiteOtraVez() {
        UUID usuario = UUID.randomUUID();
        UUID verificacion = abrir(usuario, carnet(LocalDate.of(2030, 1, 1)));

        assertThatThrownBy(() -> abrir(usuario, carnet(LocalDate.of(2030, 1, 1))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya esta en curso");

        assertThat(dsl.fetchCount(
                        DSL.table(DSL.name("kyc", "evento_dominio")),
                        DSL.field("tipo")
                                .eq(AvisoDeVerificacionIniciada.TIPO)
                                .and(DSL.field("payload->>'usuarioId'").eq(usuario.toString()))))
                .as("la segunda apertura se revierte entera: ni la fila ni el aviso")
                .isEqualTo(1);
        assertThat(aviso(verificacion)).isNotNull();
    }
}
