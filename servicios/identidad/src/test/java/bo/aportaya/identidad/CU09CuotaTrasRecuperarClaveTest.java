package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * CU-09 §5 · dentro de la espera la cuota propia se firma, pero la evidencia dice cuando se recupero la clave para que
 * {@code aportes} rechace un grupo tomado despues. El pago automatico no se enciende.
 */
class CU09CuotaTrasRecuperarClaveTest extends BaseDeClaveOlvidada {

    private static final String MARCA = "claveRecuperadaEn";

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

    private Instant recuperar(Persona quien) {
        confirmar(pedirCodigo(quien.telefono(), CONOCIDO), correo.ultimo().codigo(), CLAVE_NUEVA);
        return hora.get();
    }

    private UUID abrir(Persona quien, String proposito) {
        var ligadura = LigaduraDeRetiro.de(
                proposito,
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                "50.00",
                "BOB",
                UUID.randomUUID().toString());
        return servicio.execute(t -> stepUp.abrir(proposito, Optional.empty(), ligadura, como(quien.id())))
                .id();
    }

    private JWTClaimsSet verificar(Persona quien, UUID desafio) {
        var evidencia = servicio.execute(t -> stepUp.verificar(desafio, "000000", como(quien.id())));
        try {
            return SignedJWT.parse(evidencia.jwt()).getJWTClaimsSet();
        } catch (java.text.ParseException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName(
            "cuadre · la cuota firmada en la espera lleva los segundos exactos de la recuperacion; a las 24 horas, nada")
    void laMarca() throws Exception {
        Persona ana = conFactor();
        assertThat(verificar(ana, abrir(ana, "PAGO_CUOTA")).getClaim(MARCA))
                .as("sin recuperar")
                .isNull();
        Instant cuando = recuperar(ana);
        avanzar(Duration.ofHours(24).minusSeconds(1));
        var dentro = verificar(ana, abrir(ana, "PAGO_CUOTA"));
        assertThat(dentro.getLongClaim(MARCA)).isEqualTo(cuando.getEpochSecond());
        assertThat(dentro.getStringClaim("proposito")).isEqualTo("PAGO_CUOTA");
        avanzar(Duration.ofSeconds(1));
        assertThat(verificar(ana, abrir(ana, "PAGO_CUOTA")).getClaim(MARCA))
                .as("cumplido el plazo")
                .isNull();
    }

    @Test
    @DisplayName("rechaza · recuperar otra vez no corre la marca: vale la primera de la espera")
    void laPrimera() throws Exception {
        Persona ana = conFactor();
        Instant primera = recuperar(ana);
        avanzar(Duration.ofHours(3));
        Instant segunda = recuperar(ana);
        assertThat(segunda).isAfter(primera);
        assertThat(verificar(ana, abrir(ana, "PAGO_CUOTA")).getLongClaim(MARCA)).isEqualTo(primera.getEpochSecond());
    }

    @Test
    @DisplayName("fuera de orden · un desafio de cuota abierto antes de recuperar sale marcado igual")
    void abiertoAntes() throws Exception {
        Persona ana = conFactor();
        UUID desafio = abrir(ana, "PAGO_CUOTA");
        Instant cuando = recuperar(ana);
        assertThat(verificar(ana, desafio).getLongClaim(MARCA)).isEqualTo(cuando.getEpochSecond());
    }

    @Test
    @DisplayName(
            "rechaza · en la espera no se enciende el pago automatico ni se compra en el mercado (CUENTA_EN_ESPERA)")
    void loDemasNo() {
        Persona ana = conFactor();
        UUID abierto = abrir(ana, "PAGO_AUTOMATICO");
        recuperar(ana);
        for (String proposito : new String[] {"PAGO_AUTOMATICO", "COMPRA_EN_MERCADO"}) {
            assertThatThrownBy(() -> abrir(ana, proposito))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU09-14"));
        }
        assertThatThrownBy(() -> verificar(ana, abierto)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU09-14"));
        avanzar(Duration.ofHours(24));
        assertThat(abrir(ana, "PAGO_AUTOMATICO")).isNotNull();
    }

    @Test
    @DisplayName("rls · la recuperacion de otra persona no marca mi cuota")
    void laDeOtra() {
        Persona ana = conFactor();
        recuperar(persona());
        assertThat(verificar(ana, abrir(ana, "PAGO_CUOTA")).getClaim(MARCA)).isNull();
    }
}
