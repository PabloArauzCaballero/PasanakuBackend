package bo.aportaya.organizador.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.organizador.dominio.AdministradoresDeGrupo;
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
 * {@code esOrganizador} donde esa persona administra, asi que nadie puede preguntar por otro. Es el mismo contrato que
 * consumen {@code garantia} y {@code entregas}; el de este consumidor es
 * {@code contratos/pactos/organizador-grupos-administracion-del-grupo.json}. No se agrego ningun endpoint a grupos.
 *
 * <p>Tiempo maximo y circuit breaker ({@link ClienteConCircuito}). FALLBACK declarado (falla cerrado): toda falla —red,
 * 4xx, 5xx, cuerpo ilegible, circuito abierto— es vacio y quien pregunta responde 503; una lista sin ese grupo, o con
 * el grupo sin {@code esOrganizador}, es {@code false} (404 para quien llama).
 */
@Component
public class AdministradoresDeGrupoPorHttp implements AdministradoresDeGrupo {

    private final ClienteConCircuito cliente;

    @Autowired
    public AdministradoresDeGrupoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito) {
        this.cliente = new ClienteConCircuito(constructor, urlDeGrupos, "grupos", circuito);
    }

    /** Con los parametros del plan de resiliencia: lo usan las pruebas del adaptador. */
    AdministradoresDeGrupoPorHttp(RestClient.Builder constructor, String urlDeGrupos) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision());
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code grupos}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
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
