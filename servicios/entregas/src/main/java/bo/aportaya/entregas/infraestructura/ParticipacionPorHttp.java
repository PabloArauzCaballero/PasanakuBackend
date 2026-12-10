package bo.aportaya.entregas.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.entregas.dominio.puertos.ParticipacionEnGrupo;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos} por las participaciones de QUIEN CONSULTA ({@code GET /grupos/participaciones},
 * {@code listarMisParticipaciones}), con el token de esa persona: grupos solo devuelve lo propio, asi que nadie puede
 * preguntar por otro. Tiempo maximo y circuit breaker ({@link ClienteConCircuito}); toda falla es vacio y quien pregunta
 * falla cerrado (no muestra nada). Pacto: {@code contratos/pactos/grupos-entregas-participaciones.json}.
 */
@Component
public class ParticipacionPorHttp implements ParticipacionEnGrupo {

    private final ClienteConCircuito cliente;

    @Autowired
    public ParticipacionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito) {
        this.cliente = new ClienteConCircuito(constructor, urlDeGrupos, "grupos", circuito);
    }

    /** Con los parametros del plan de resiliencia: lo usan las pruebas del adaptador. */
    ParticipacionPorHttp(RestClient.Builder constructor, String urlDeGrupos) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision());
    }

    @Override
    public Optional<Respuesta> deQuienConsulta(UUID grupoId) {
        try {
            return cliente.consultar("/grupos/participaciones", Participacion[].class)
                    .map(lista -> Arrays.stream(lista)
                            .filter(p -> p != null && grupoId.equals(p.grupoId()) && p.participanteId() != null)
                            .findFirst()
                            .map(p -> new Respuesta(true, p.participanteId()))
                            .orElse(Respuesta.noIntegra()));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    /** Solo lo que se usa de {@code Participacion} (grupos.yaml); el resto se ignora al leer. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record Participacion(UUID grupoId, UUID participanteId, String estado) {}
}
