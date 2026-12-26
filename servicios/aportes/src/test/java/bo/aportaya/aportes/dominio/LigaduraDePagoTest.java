package bo.aportaya.aportes.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** La mitad de {@code aportes} del pacto del step-up: la huella que rehace es la que firma identidad. */
class LigaduraDePagoTest {

    private static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json";

    @ParameterizedTest
    @EnumSource(ActoConfirmado.class)
    @DisplayName("pacto · la huella de cada acto es la del vector que firma identidad")
    void laDelPacto(ActoConfirmado acto) throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(PACTO)));
        var v = pacto.path("vector");
        String esperada = null;
        for (var p : pacto.path("vectoresPorProposito")) {
            esperada = acto.name().equals(p.path("proposito").asText())
                    ? p.path("huella").asText()
                    : esperada;
        }

        var ligadura = new LigaduraDePago(
                acto,
                UUID.fromString(v.path("cuentaBilleteraId").asText()),
                UUID.fromString(v.path("instrumentoDestinoId").asText()),
                Dinero.de(v.path("monto").asText(), Moneda.BOB),
                v.path("claveIdempotencia").asText());

        assertThat(ligadura.huella()).isEqualTo(esperada);
    }
}
