package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;

/**
 * Le pregunta a {@code notificaciones} si un contacto pidio no recibir mas, con la identidad de servicio de grupos: quien
 * crea un grupo es PARTICIPANTE y no tiene permiso para esa pregunta, que con su sesion serviria para recorrer una agenda.
 */
final class SupresionPorHttp {

    private static final Logger BITACORA = LoggerFactory.getLogger(SupresionPorHttp.class);

    private final ClienteConCircuito notificaciones;
    private final CredencialDeServicio servicio;

    SupresionPorHttp(ClienteConCircuito notificaciones, CredencialDeServicio servicio) {
        this.notificaciones = notificaciones;
        this.servicio = servicio;
    }

    /** Vacio si no se pudo saber. El motivo queda en la bitacora, sin el contacto (regla 90.2.1). */
    Optional<Boolean> preguntar(String identificador, String categoria, UUID quienInvita) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            BITACORA.error("grupos no tiene credencial de servicio: no puede preguntar por la supresion");
            return Optional.empty();
        }
        try {
            // El contacto viaja en el CUERPO, no en la URL (90.2.2): una URL queda en historiales y logs.
            var respuesta = notificaciones.ejecutar(rest -> rest.post()
                    .uri("/notificaciones/supresion/consultas")
                    .headers(ClienteDeServicio::propagarTraza)
                    .header("Authorization", "Bearer " + token.get())
                    .body(Map.of("identificador", identificador, "categoria", categoria, "quienInvitaId", quienInvita))
                    .retrieve()
                    .body(Suprimido.class));
            return Optional.ofNullable(respuesta).map(Suprimido::suprimido);
        } catch (RestClientException noSePudo) {
            RechazoAlServicio.registrar(BITACORA, "notificaciones", noSePudo);
            return Optional.empty();
        }
    }

    private record Suprimido(boolean suprimido) {}
}
