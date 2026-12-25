package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import com.nimbusds.jwt.SignedJWT;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;

/** CU-134 (D-10) · con la cuenta suspendida se firma el pago de la cuota y nada mas, se haya pedido antes o despues. */
class CU04CuentaSuspendidaFirmaTest extends BaseDeClaveOlvidada {

    /** Los que lista el dominio: un proposito nuevo entra solo a la prueba, y nace cerrado. */
    static Stream<String> todoLoDemas() {
        return Stream.concat(LigaduraDeRetiro.PROPOSITOS.stream(), Stream.of("CAMBIO_CUENTA"))
                .filter(p -> !"PAGO_CUOTA".equals(p));
    }

    @BeforeEach
    void elCodigoEsBueno() {
        Mockito.when(factor.validar(Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(true);
    }

    private Persona conFactor() {
        Persona p = persona();
        fixtura.factor(p.id(), "TOTP", true, true);
        return p;
    }

    private static void ponerEn(Persona quien, String estado) {
        dsl.execute("UPDATE identidad.usuario SET estado = ? WHERE id = ?", estado, quien.id());
    }

    private UUID abrir(Persona quien, String proposito) {
        Optional<LigaduraDeRetiro> ligadura = "CAMBIO_CUENTA".equals(proposito)
                ? Optional.empty()
                : LigaduraDeRetiro.de(
                        proposito,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                        "50.00",
                        "BOB",
                        UUID.randomUUID().toString());
        return servicio.execute(t -> stepUp.abrir(proposito, Optional.empty(), ligadura, como(quien.id())))
                .id();
    }

    private String verificar(Persona quien, UUID desafio) {
        return servicio.execute(t -> stepUp.verificar(desafio, "000000", como(quien.id())))
                .jwt();
    }

    @Test
    @DisplayName("rls · la cuenta suspendida confirma el pago de su cuota, y la evidencia dice que es para eso")
    void suCuota() throws Exception {
        Persona ana = conFactor();
        ponerEn(ana, "SUSPENDIDO");
        var claims = SignedJWT.parse(verificar(ana, abrir(ana, "PAGO_CUOTA"))).getJWTClaimsSet();
        assertThat(claims.getStringClaim("proposito")).isEqualTo("PAGO_CUOTA");
        assertThat(claims.getSubject()).isEqualTo(ana.id().toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("todoLoDemas")
    @DisplayName(
            "rechaza · suspendida no pide el codigo para otra cosa, ni usa el que habia pedido antes; al volver, si")
    void nadaMas(String proposito) {
        Persona ana = conFactor();
        UUID deAntes = abrir(ana, proposito);
        ponerEn(ana, "SUSPENDIDO");
        assertThatThrownBy(() -> abrir(ana, proposito)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> verificar(ana, deAntes)).isInstanceOf(AccessDeniedException.class);
        ponerEn(ana, "ACTIVO");
        assertThat(verificar(ana, abrir(ana, proposito))).isNotBlank();
    }

    @Test
    @DisplayName("rechaza · el codigo de la cuota de una persona no lo verifica otra")
    void ajeno() {
        Persona ana = conFactor();
        Persona eva = conFactor();
        ponerEn(ana, "SUSPENDIDO");
        ponerEn(eva, "SUSPENDIDO");
        UUID deAna = abrir(ana, "PAGO_CUOTA");
        assertThatThrownBy(() -> verificar(eva, deAna))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
        assertThat(verificar(ana, deAna)).isNotBlank();
    }
}
