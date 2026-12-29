package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.aplicacion.CribarExpediente;
import bo.aportaya.publicidad.socios.infraestructura.CribadoPorHttp;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * La mitad CONSUMIDORA de {@code contratos/pactos/publicidad-cumplimiento-cribar-contraparte.json}: lo que de verdad sale
 * por la red al cribar un expediente es el cuerpo del pacto. La mitad productora corre ese cuerpo contra la base de
 * cumplimiento ({@code CU143PactoDeCribadoTest} de cumplimiento).
 */
class CU143PactoDeCribadoTest extends BaseDeSocios {

    private static final String PACTO = "contratos/pactos/publicidad-cumplimiento-cribar-contraparte.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    @ParameterizedTest(
            name = "Dado un beneficiario final sin cuenta · Cuando se criba · Entonces sale como pide «{0}» del pacto")
    @CsvSource({
        "beneficiario-con-carnet, Persona Duena, 1000001",
        "beneficiario-con-pasaporte, Persona Extranjera, AB-1234"
    })
    void elBeneficiarioVaConSuNombreYSuDocumento(String id, String nombre, String documento) throws Exception {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        cargar.declararBeneficiarios(
                socio, List.of(beneficiario(nombre, documento, "90")), version(socio), sesionDe(operador));
        JsonNode salio = ultimoCuerpo(socio, operador);
        assertThat(salio.get("beneficiario"))
                .isEqualTo(delPacto(id, socio, null).get("beneficiario"));
        assertThat(campos(salio)).isEqualTo(campos(delPacto(id, socio, null)));
    }

    @Test
    @DisplayName("reintento del cribado con los beneficiarios ya limpios: sale solo el negocio, con su representante")
    void elNegocioVaConSuRepresentante() throws Exception {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        JsonNode salio = ultimoCuerpo(socio, operador);
        ObjectNode esperado = delPacto(
                "negocio-con-representante",
                socio,
                expedientes.ver(socio, sesionDe(operador)).ficha().representanteLegalId());
        assertThat(campos(salio)).isEqualTo(campos(esperado));
        assertThat(salio.get("representanteUsuarioId")).isEqualTo(esperado.get("representanteUsuarioId"));
        assertThat(salio.get("nit").asText()).matches("\\d{5,15}");
    }

    private static Set<String> campos(JsonNode cuerpo) {
        Set<String> nombres = new TreeSet<>();
        cuerpo.fieldNames().forEachRemaining(nombres::add);
        return nombres;
    }

    /** Criba con el cliente HTTP REAL y devuelve el ultimo cuerpo que salio. */
    private JsonNode ultimoCuerpo(UUID socio, UUID operador) throws Exception {
        String respuesta = "{\"cribadoId\":\"" + UUID.randomUUID() + "\",\"referenciaId\":\"" + socio
                + "\",\"resultado\":\"SIN_COINCIDENCIA\"}";
        try (var s = new ServidorHttpDePrueba(201, respuesta, 0)) {
            var cliente = new CribadoPorHttp(
                    ServidorHttpDePrueba.cliente(),
                    s.url(),
                    ConfiguracionDeCircuito.porOmision(),
                    CredencialDeServicio.fija("token-de-servicio-publicidad"));
            new CribarExpediente(
                            tx,
                            expedientesRepo,
                            cargaRepo,
                            controlesRepo,
                            frenoRepo,
                            expedientes,
                            accesos,
                            cliente,
                            Reloj.delSistema())
                    .solicitar(socio, UUID.randomUUID().toString(), sesionDe(operador));
            return JSON.readTree(s.cuerpoRecibido.get());
        }
    }

    private static ObjectNode delPacto(String id, UUID socio, UUID representante) throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        for (JsonNode i : JSON.readTree(p.resolve(PACTO).toFile()).path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                ObjectNode cuerpo = (ObjectNode) i.path("peticion").path("cuerpo");
                cuerpo.put("referenciaId", socio.toString());
                if (representante != null) {
                    cuerpo.put("representanteUsuarioId", representante.toString());
                }
                return cuerpo;
            }
        }
        throw new AssertionError("el pacto no tiene " + id);
    }
}
