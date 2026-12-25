package bo.aportaya.entregas.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LigaduraDeCuentaTest {

    private static final UUID PERSONA = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Path PACTO =
            Path.of("contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json");

    @Test
    @DisplayName("pacto · la huella es la que firma identidad: el mismo vector de los dos lados")
    void vector() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var v = new ObjectMapper().readTree(raiz.resolve(PACTO).toFile()).path("vectorDeCuentaDestino");
        var ligadura = LigaduraDeCuenta.dePrincipal(
                UUID.fromString(v.path("usuarioId").asText()),
                UUID.fromString(v.path("cuentaId").asText()),
                Optional.empty(),
                v.path("moneda").asText());
        assertThat(ligadura.huella()).isEqualTo(v.path("huella").asText());
    }

    @Test
    @DisplayName(
            "limite · cambiar la persona, el numero, el banco, el tipo, la moneda o la principal anterior cambia la huella")
    void cadaCampoCuenta() {
        var huellas = List.of(
                LigaduraDeCuenta.deRegistro(PERSONA, "h1", "Banco", "AHORRO", "BOB"),
                LigaduraDeCuenta.deRegistro(UUID.randomUUID(), "h1", "Banco", "AHORRO", "BOB"),
                LigaduraDeCuenta.deRegistro(PERSONA, "h2", "Banco", "AHORRO", "BOB"),
                LigaduraDeCuenta.deRegistro(PERSONA, "h1", "Otro", "AHORRO", "BOB"),
                LigaduraDeCuenta.deRegistro(PERSONA, "h1", "Banco", "CORRIENTE", "BOB"),
                LigaduraDeCuenta.deRegistro(PERSONA, "h1", "Banco", "AHORRO", "USD"),
                LigaduraDeCuenta.dePrincipal(PERSONA, PERSONA, Optional.empty(), "BOB"),
                LigaduraDeCuenta.dePrincipal(PERSONA, PERSONA, Optional.of(PERSONA), "BOB"));
        assertThat(huellas.stream().map(LigaduraDeCuenta::huella).collect(Collectors.toSet()))
                .hasSize(huellas.size());
        assertThat(huellas).allSatisfy(l -> assertThat(l.clave()).matches("^[A-Za-z0-9._:-]{1,80}$"));
        assertThat(huellas.getFirst().destinoId().version()).isEqualTo(8);
    }
}
