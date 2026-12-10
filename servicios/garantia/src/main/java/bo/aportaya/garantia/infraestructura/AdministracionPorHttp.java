package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.garantia.dominio.puertos.AdministracionDelGrupo;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos} por las participaciones de QUIEN LLAMA ({@code GET /grupos/participaciones},
 * {@code listarMisParticipaciones}) con el token de esa persona: grupos solo devuelve lo propio y marca
 * {@code esOrganizador} donde esa persona administra, asi que nadie puede preguntar por otro. Mismo contrato que usa
 * {@code entregas} (pacto {@code contratos/pactos/grupos-entregas-participaciones.json}); el de este consumidor es
 * {@code garantia-grupos-administracion-del-grupo.json}.
 *
 * <p>Tiempo maximo y circuit breaker ({@link ClienteConCircuito}). FALLBACK declarado (falla cerrado): toda falla —red,
 * 4xx, 5xx, cuerpo ilegible, circuito abierto— es vacio y quien pregunta responde 503; una lista sin ese grupo, o con el
 * grupo sin {@code esOrganizador}, es {@code false} (404 para quien llama).
 */
@Component
public class AdministracionPorHttp implements AdministracionDelGrupo {

    private final ClienteConCircuito cliente;

    @Autowired
    public AdministracionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito) {
        this.cliente = new ClienteConCircuito(constructor, urlDeGrupos, "grupos", circuito);
    }

    /** Con los parametros del plan de resiliencia: lo usan las pruebas del adaptador. */
    AdministracionPorHttp(RestClient.Builder constructor, String urlDeGrupos) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision());
    }

    @Override
    public Optional<Boolean> administra(UUID grupoId) {
        try {
            return cliente.consultar("/grupos/participaciones", Participacion[].class)
                    .map(lista -> Arrays.stream(lista)
                            .filter(Objects::nonNull)
                            .anyMatch(p -> grupoId.equals(p.grupoId()) && Boolean.TRUE.equals(p.esOrganizador())));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    /** Solo lo que se usa de {@code Participacion} (grupos.yaml); el resto se ignora al leer. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Participacion(UUID grupoId, Boolean esOrganizador) {}
}
