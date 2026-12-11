package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.nimbusds.jwt.SignedJWT;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M17 · en un retiro, la evidencia step-up sale LIGADA al retiro (claim {@code ligadura}) y el algoritmo es el del pacto
 * con nucleo-financiero (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json), con el vector que lee
 * tambien la prueba del consumidor. Dos replicas contra la misma base ({@link BaseDeReplicasDeIdentidad}).
 */
class CU04StepUpLigadoTest extends BaseDeReplicasDeIdentidad {

    @Test
    @DisplayName(
            "Dado un retiro de 10.00 BOB con step-up ligado · Cuando se verifica en otra replica · Entonces la evidencia lleva la huella de ESE retiro")
    void laEvidenciaSaleLigadaAlRetiro() throws Exception {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var ligadura = LigaduraDeRetiro.de(
                        "RETIRO",
                        "11111111-1111-4111-8111-111111111111",
                        "22222222-2222-4222-8222-222222222222",
                        "10.00",
                        "BOB",
                        "clave-1")
                .orElseThrow();
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", Optional.empty(), Optional.of(ligadura), como(usuario));
        });

        var evidencia = transaccion.execute(
                t -> b.stepUp().verificar(desafio.id(), a.correo().ultimo().codigo(), como(usuario)));

        // El vector sale del pacto con nucleo-financiero: el mismo archivo que lee la prueba del consumidor.
        java.nio.file.Path raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (raiz != null && !java.nio.file.Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var vector = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(java.nio.file.Files.readString(raiz.resolve(PACTO)))
                .path("vector");
        assertThat(ligadura.huella()).isEqualTo(vector.path("huella").asText());
        assertThat(SignedJWT.parse(evidencia.jwt()).getJWTClaimsSet().getStringClaim("ligadura"))
                .isEqualTo(ligadura.huella());
    }

    @Test
    @DisplayName("rechaza: una ligadura a medias, con monto mal formado o con otro proposito (AP-CU04-12)")
    void ligaduraInvalida() {
        assertThatThrownBy(() -> LigaduraDeRetiro.de("RETIRO", UUID.randomUUID().toString(), null, "10.00", "BOB", "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> LigaduraDeRetiro.de(
                        "RETIRO",
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                        "10.5",
                        "BOB",
                        "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> LigaduraDeRetiro.de(
                        "ADMIN", UUID.randomUUID().toString(), UUID.randomUUID().toString(), "10.00", "BOB", "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(LigaduraDeRetiro.de("RETIRO", null, null, null, null, null)).isEmpty();
    }
}
