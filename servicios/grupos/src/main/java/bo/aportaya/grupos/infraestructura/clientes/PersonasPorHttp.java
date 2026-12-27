package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.Contacto;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Lo que {@code identidad} dice de una persona: su nivel de KYC y el contacto de la sesion.
 *
 * <p>Salio de {@link HechosPorHttp} (limite de 300 lineas) sin cambiar lo que hace, igual que
 * {@link TokensDeInvitacionPorHttp}: mismo {@link ClienteConCircuito} hacia identidad y la misma degradacion.
 */
final class PersonasPorHttp {

    private static final Logger BITACORA = LoggerFactory.getLogger(PersonasPorHttp.class);

    private final ClienteConCircuito identidad;

    PersonasPorHttp(ClienteConCircuito identidad) {
        this.identidad = identidad;
    }

    String nivelDeKyc(UUID usuarioId) {
        return identidad
                .consultar("/usuarios/" + usuarioId + "/kyc", Kyc.class)
                .map(Kyc::nivel)
                .orElse("NINGUNO");
    }

    /**
     * Vacio si identidad no contesto: red caida, circuito abierto, 5xx, cuerpo ilegible u otro rechazo que no es «no
     * existe». Un 404 es una persona sin KYC: NINGUNO. {@link #nivelDeKyc} no cambia (alta de grupo y postulacion).
     */
    Optional<String> nivelDeKycSiResponde(UUID usuarioId) {
        try {
            var kyc = identidad.ejecutar(rest -> rest.get()
                    .uri("/usuarios/" + usuarioId + "/kyc")
                    .headers(ClienteDeServicio::propagarElToken)
                    .retrieve()
                    .body(Kyc.class));
            return Optional.of(kyc == null || kyc.nivel() == null ? "NINGUNO" : kyc.nivel());
        } catch (RestClientResponseException respondio) {
            return respondio.getStatusCode().value() == 404 ? Optional.of("NINGUNO") : Optional.empty();
        } catch (RestClientException seCayo) { // red caida, circuito abierto o cuerpo ilegible
            return Optional.empty();
        }
    }

    Optional<Contacto> contactoDeLaSesion() {
        return identidad
                .consultar("/usuarios/yo/perfil", Perfil.class)
                .map(p -> new Contacto(
                        p.nombreCompleto() != null ? p.nombreCompleto() : p.nombreVisible(), p.telefono(), p.correo()));
    }

    private record Kyc(String nivel) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Perfil(String nombreVisible, String nombreCompleto, String telefono, String correo) {}
}
