package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.Contacto;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Lo que {@code identidad} dice de una persona: su nivel de KYC, el contacto de la sesion y quien tiene un telefono.
 *
 * <p>Salio de {@link HechosPorHttp} (limite de 300 lineas) sin cambiar lo que hace, igual que
 * {@link TokensDeInvitacionPorHttp}: mismo {@link ClienteConCircuito} hacia identidad y la misma degradacion.
 */
final class PersonasPorHttp {

    private static final Logger BITACORA = LoggerFactory.getLogger(PersonasPorHttp.class);

    private final ClienteConCircuito identidad;
    private final CredencialDeServicio servicio;

    PersonasPorHttp(ClienteConCircuito identidad, CredencialDeServicio servicio) {
        this.identidad = identidad;
        this.servicio = servicio;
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

    /**
     * El telefono viaja en el CUERPO de {@code POST /usuarios/busquedas/por-telefono}, no en la URL (regla 90.2.2).
     * Reemplaza al {@code GET /usuarios/por-telefono}, deprecado por {@code identidad}.
     *
     * <p>F1.L4.M19 (98.6): con la identidad de SERVICIO de grupos ({@code SERVICIO_GRUPOS}), no con la sesion de quien
     * organiza: identidad solo atiende esta ruta de servicio a servicio y le pone un tope persistente por actor. Sin
     * credencial la busqueda FALLA CERRADO (la invitacion no sale), igual que cualquier otra falla de esta consulta.
     */
    Optional<UUID> usuarioDelTelefono(String telefonoE164) {
        String credencial = servicio.vigente().orElseThrow(() -> {
            BITACORA.error("grupos no tiene credencial de servicio: no puede verificar al destinatario");
            return noDisponible();
        });
        try {
            var encontrado = identidad.ejecutar(rest -> rest.post()
                    .uri("/usuarios/busquedas/por-telefono")
                    .headers(h -> h.setBearerAuth(credencial))
                    .body(Map.of("telefono", telefonoE164))
                    .retrieve()
                    .body(Encontrado.class));
            return encontrado != null && encontrado.existe()
                    ? Optional.ofNullable(encontrado.usuarioId())
                    : Optional.empty();
        } catch (RuntimeException noSePudo) {
            RechazoAlServicio.registrar(BITACORA, "identidad", noSePudo);
            throw noDisponible();
        }
    }

    private static ServicioNoDisponible noDisponible() {
        return new ServicioNoDisponible(
                CodigoError.de(69, 20), "No pudimos crear la invitación ahora, probá en un minuto.", 30);
    }

    private record Kyc(String nivel) {}

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Perfil(String nombreVisible, String nombreCompleto, String telefono, String correo) {}

    private record Encontrado(boolean existe, UUID usuarioId) {}
}
