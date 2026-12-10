package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * R19-02 / EJEC-19d · le pregunta a {@code grupos} de que usuario es un participante
 * ({@code GET /grupos/participantes/{id}/titular}, {@code consultarTitularDelParticipante}), para abrir el expediente
 * automatico de CU-25 contra la PERSONA. Es el adaptador real del puerto {@link TitularDelParticipante}.
 *
 * <p>Con la identidad de SERVICIO de garantia ({@code SERVICIO_GARANTIA}), nunca con el token de una sesion (regla 98.6);
 * sin credencial no sale ninguna peticion. Tiempo maximo del cliente de la plataforma y circuit breaker
 * ({@link ClienteConCircuito}); SIN reintento propio: la pregunta es una lectura idempotente y quien reintenta es el
 * broker, que vuelve a entregar el evento mientras no haya titular.
 *
 * <p>FALLBACK declarado (falla cerrado): {@code grupos} caido, lento, con el circuito abierto, 404 (participante
 * inexistente), 4xx, 5xx, cuerpo ilegible o que responde por OTRO participante => {@link Optional#empty()}. Quien
 * pregunta no abre nada y el evento se reintenta; nunca se completa el titular con un valor supuesto. Como el expediente
 * es idempotente por evento y por obligacion, el reintento al volver {@code grupos} no duplica nada.
 *
 * <p>Siempre vivo: lo usan el expediente automatico (CU-25, con su bandera) y la devolucion del fondo (CU-29, D24), que
 * necesita el usuario de cada beneficiario para acreditar su billetera.
 */
@Component
public class TitularDelParticipantePorHttp implements TitularDelParticipante {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public TitularDelParticipantePorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeGrupos, "grupos", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    TitularDelParticipantePorHttp(RestClient.Builder constructor, String urlDeGrupos, CredencialDeServicio servicio) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia `grupos`. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    @Override
    public Optional<UUID> usuarioDe(UUID participanteId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> rest.get()
                            .uri("/grupos/participantes/{id}/titular", participanteId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(Respuesta.class)))
                    // Defensa del borde: la respuesta tiene que ser de ESTE participante y traer su usuario.
                    .filter(r -> participanteId.equals(r.participanteId()) && r.usuarioId() != null)
                    .map(Respuesta::usuarioId);
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    private record Respuesta(UUID participanteId, UUID usuarioId) {}
}
