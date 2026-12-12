package bo.aportaya.aportes.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 · la mitad PRODUCTORA del pacto {@code contratos/pactos/aportes-tarifas-comision-cobrada.json}: el aviso que
 * {@link AcreditacionDeOrdenDeCobro} deja en el outbox es EXACTAMENTE el ejemplo del pacto (mismos campos, sin sobrar ni
 * faltar). La mitad consumidora es {@code ConsumidorDeComisionDeOrdenCobradaKafkaTest} de tarifas, que lee ese mismo
 * ejemplo. El flujo completo contra PostgreSQL real esta en {@code CU21ComisionEnLaOrdenTest}.
 */
class AvisoDeComisionCobradaContratoTest {

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("contratos/pactos/aportes-tarifas-comision-cobrada.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper()
                .readTree(Files.readString(
                        p.resolve("contratos/pactos/aportes-tarifas-comision-cobrada.json"), StandardCharsets.UTF_8));
    }

    private static UUID id(JsonNode ejemplo, String campo) {
        return UUID.fromString(ejemplo.path(campo).asText());
    }

    private static ContextoSesion ctx() {
        return ContextoSesion.de(
                UUID.randomUUID(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "pacto · correcto: el aviso trae EXACTAMENTE el ejemplo del pacto, con el tipo y el agregado del pacto")
    void correcto() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ej = pacto.path("ejemplo");
        var orden = new Orden(
                id(ej, "ordenId"),
                id(ej, "obligacionId"),
                UUID.randomUUID(),
                id(ej, "usuarioId"),
                new BigDecimal("512.50"),
                ej.path("moneda").asText(),
                "ref",
                "GENERADA",
                OffsetDateTime.parse("2026-12-10T12:30:00Z"),
                new BigDecimal(ej.path("monto").asText()),
                id(ej, "cotizacionId"));

        EventoDominio e = AcreditacionDeOrdenDeCobro.avisoDeComision(
                orden,
                id(ej, "grupoId"),
                id(ej, "pagoId"),
                OffsetDateTime.parse(ej.path("cobradoEn").asText()),
                ctx());

        assertThat(e.tipo()).isEqualTo(pacto.path("tipo").asText());
        assertThat(e.tema()).isEqualTo(pacto.path("topico").asText());
        assertThat(e.agregado()).isEqualTo(pacto.path("agregado").asText());
        assertThat(e.agregadoId()).isEqualTo(id(ej, "ordenId"));
        JsonNode carga = new ObjectMapper().valueToTree(e.carga());
        assertThat(carga).isEqualTo(ej);
        // Lo declarado en `campos` es exactamente lo que viaja.
        var declarados = new java.util.TreeSet<String>();
        pacto.path("campos").fieldNames().forEachRemaining(declarados::add);
        var emitidos = new java.util.TreeSet<String>();
        carga.fieldNames().forEachRemaining(emitidos::add);
        assertThat(emitidos).isEqualTo(declarados);
    }

    @Test
    @DisplayName(
            "pacto · limite: la comision viaja con su moneda y en decimal exacto de dos cifras (nunca number, nunca sin moneda)")
    void importeConMonedaYDecimalExacto() {
        var orden = new Orden(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("342.74"),
                "BOB",
                "ref",
                "GENERADA",
                OffsetDateTime.parse("2026-12-10T12:30:00Z"),
                new BigDecimal("9.4"),
                UUID.randomUUID());

        EventoDominio e = AcreditacionDeOrdenDeCobro.avisoDeComision(
                orden, UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.parse("2026-12-10T08:01:00-04:00"), ctx());

        assertThat(e.carga().get("monto")).isEqualTo("9.40");
        assertThat(e.carga().get("moneda")).isEqualTo("BOB");
        // El instante se publica en UTC aunque llegue con otro offset.
        assertThat(e.carga().get("cobradoEn")).isEqualTo("2026-12-10T12:01:00Z");
    }

    @Test
    @DisplayName("pacto · limite: la cuota que va al pozo es el total menos la comision, y la comision nunca la iguala")
    void laCuotaNuncaEsCeroNiNegativa() {
        var orden = new Orden(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("512.50"),
                "BOB",
                "ref",
                "GENERADA",
                OffsetDateTime.parse("2026-12-10T12:30:00Z"),
                new BigDecimal("12.50"),
                UUID.randomUUID());

        assertThat(orden.cuota()).isEqualByComparingTo("500.00");
        assertThat(orden.cuota().add(orden.montoComision())).isEqualByComparingTo(orden.monto());
    }
}
