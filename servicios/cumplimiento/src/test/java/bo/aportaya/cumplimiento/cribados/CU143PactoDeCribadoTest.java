package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaCribado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * La mitad PRODUCTORA de {@code contratos/pactos/publicidad-cumplimiento-cribar-contraparte.json}: el cuerpo que manda
 * publicidad pasa la validacion del contrato y se guarda en PostgreSQL REAL, con sus claves foraneas. Lo que un doble de
 * cumplimiento no ve: que el representante tiene que ser una cuenta (P1 de T2: con un beneficiario final como
 * representante, la clave foranea lo rechazaba y ningun negocio llegaba a aprobarse).
 */
class CU143PactoDeCribadoTest extends BaseDeCribados {

    private static final String PACTO = "contratos/pactos/publicidad-cumplimiento-cribar-contraparte.json";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Validator VALIDADOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    @ParameterizedTest(name = "Dado el pacto con publicidad · Cuando pide «{0}» · Entonces se coteja y queda guardado")
    @ValueSource(strings = {"negocio-con-representante", "beneficiario-con-carnet", "beneficiario-con-pasaporte"})
    void cadaPedidoDelPactoSeGuarda(String id) throws Exception {
        ObjectNode cuerpo = pedido(id);
        if (cuerpo.has("representanteUsuarioId")) {
            cuerpo.put("representanteUsuarioId", usuario().toString()); // en el pacto es una cuenta que existe
        }
        FichaDeCribado ficha = cribarSegunElContrato(cuerpo);
        assertThat(ficha.referenciaId().toString())
                .isEqualTo(cuerpo.get("referenciaId").asText());
        assertThat(ficha.resultado()).isEqualTo("SIN_COINCIDENCIA");
        assertThat(leer(ficha.cribadoId())).isPresent();
    }

    @Test
    @DisplayName("rechaza un representante que no es una cuenta: por eso el beneficiario final va en su propio campo")
    void unRepresentanteSinCuentaNoSeGuarda() throws Exception {
        ObjectNode cuerpo = pedido("negocio-con-representante");
        cuerpo.put("representanteUsuarioId", UUID.randomUUID().toString());
        assertThatThrownBy(() -> cribarSegunElContrato(cuerpo))
                .hasMessageContaining("fk_cribado_contraparte_usuario_id");
    }

    @Test
    @DisplayName(
            "Dado un beneficiario con pasaporte que esta en una lista con otro nombre · Entonces COINCIDENCIA_POTENCIAL")
    void elPasaporteDelBeneficiarioSeCoteja() throws Exception {
        ObjectNode cuerpo = pedido("beneficiario-con-pasaporte");
        ((ObjectNode) cuerpo.get("beneficiario")).put("documento", "xz-9871");
        FichaDeCribado ficha = cribarSegunElContrato(cuerpo);
        assertThat(ficha.resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
        cuerpo.put("nit", "9990001"); // el negocio tambien esta en la lista: eso va en su propio cribado
        assertThat(cribarSegunElContrato(cuerpo).coincidencias()).isEqualTo(1);
    }

    private static FichaDeCribado cribarSegunElContrato(ObjectNode cuerpo) throws Exception {
        EntradaCribado e = JSON.treeToValue(cuerpo, EntradaCribado.class);
        assertThat(VALIDADOR.validate(e)).as("lo que pide el contrato").isEmpty();
        return transaccion.execute(t -> cribar.ejecutar(
                UUID.randomUUID(),
                new CU143CribarContraparte.Entrada(
                        e.getReferenciaId(),
                        e.getRazonSocial(),
                        e.getNit(),
                        e.getRepresentanteUsuarioId(),
                        e.getRepresentanteNombre(),
                        e.getRepresentanteDocumento(),
                        e.getBeneficiario() == null
                                ? null
                                : new CU143CribarContraparte.Beneficiario(
                                        e.getBeneficiario().getNombre(),
                                        e.getBeneficiario().getDocumento())),
                publicidad()));
    }

    private static ObjectNode pedido(String id) throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        for (JsonNode i : JSON.readTree(p.resolve(PACTO).toFile()).path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return (ObjectNode) i.path("peticion").path("cuerpo");
            }
        }
        throw new AssertionError("el pacto no tiene " + id);
    }
}
