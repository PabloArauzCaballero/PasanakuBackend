package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.LectorDeAvisoDeRecarga;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Doble declarado, solo en {@code local}/{@code test}: el aviso es un JSON con {@code referencia}. El real llega con la pasarela. */
@Component
@Profile(PerfilDePrueba.SI)
public class LectorDeAvisoSimulado implements LectorDeAvisoDeRecarga {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public Optional<UUID> ordenDe(String cuerpoCrudo) {
        try {
            var cuerpo = JSON.readTree(cuerpoCrudo);
            return cuerpo == null
                    ? Optional.empty()
                    : Optional.of(UUID.fromString(cuerpo.path("referencia").asText()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            return Optional.empty();
        }
    }
}
