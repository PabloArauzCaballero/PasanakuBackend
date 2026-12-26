package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.ParticipacionesDeLaSesion;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos}, con el token de la persona, en que participaciones esta ({@code listarMisParticipaciones}).
 *
 * <p>FALLBACK declarado (falla CERRADO): red caida, circuito abierto, 4xx, 5xx, cuerpo ilegible o una participacion sin
 * identificador es vacio: no se sabe, que no es lo mismo que «no esta en ninguno».
 */
@Component
public class ParticipacionesDeLaSesionPorHttp implements ParticipacionesDeLaSesion {

    private final ClienteConCircuito grupos;

    public ParticipacionesDeLaSesionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            ConfiguracionDeCircuito circuito) {
        this.grupos = new ClienteConCircuito(constructor, url, "grupos-participaciones", circuito);
    }

    @Override
    public Optional<List<UUID>> consultar() {
        try {
            return grupos.consultar("/grupos/participaciones", Participacion[].class)
                    .filter(p -> Arrays.stream(p).allMatch(x -> x != null && x.participanteId() != null))
                    .map(p ->
                            Arrays.stream(p).map(Participacion::participanteId).toList());
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Participacion(UUID participanteId) {}
}
