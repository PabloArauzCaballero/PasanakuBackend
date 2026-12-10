package bo.aportaya.organizador.infraestructura;

import bo.aportaya.organizador.dominio.AdministradoresDeGrupo;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Adaptador real de {@link AdministradoresDeGrupo}: pregunta a {@code grupos} por su contrato
 * ({@code consultarSiAdministroElGrupo}) con el token de quien llama. ADMINISTRA solo con un 200 entendible, con el
 * mismo {@code grupoId} que se pidio y {@code administra: true} (un booleano de verdad, no un texto); todo lo demas
 * que no sea un {@code false} explicito es SIN_RESPUESTA (servicio caido, circuito abierto, 4xx incluido el 403,
 * 5xx, JSON ilegible, respuesta de otro grupo, respuesta lenta). Tiempo maximo y circuit breaker
 * ({@link ClienteConCircuito}); sin reintento: es una lectura.
 */
@Component
public class AdministradoresDeGrupoPorHttp implements AdministradoresDeGrupo {

    private final ClienteConCircuito grupos;

    @Autowired
    public AdministradoresDeGrupoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito) {
        this.grupos = new ClienteConCircuito(constructor, urlDeGrupos, "grupos", circuito);
    }

    /** Con los parametros del plan de resiliencia: la usan las pruebas del adaptador. */
    AdministradoresDeGrupoPorHttp(RestClient.Builder constructor, String urlDeGrupos) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision());
    }

    @Override
    public Respuesta consultar(UUID grupoId, UUID usuarioId) {
        try {
            return grupos.consultar("/grupos/" + grupoId + "/administrador/propio", JsonNode.class)
                    .map(cuerpo -> leer(cuerpo, grupoId))
                    .orElse(Respuesta.SIN_RESPUESTA);
        } catch (RuntimeException noSePudo) {
            return Respuesta.SIN_RESPUESTA;
        }
    }

    static Respuesta leer(JsonNode cuerpo, UUID grupoId) {
        JsonNode administra = cuerpo.path("administra");
        if (!administra.isBoolean()
                || !grupoId.toString().equals(cuerpo.path("grupoId").asText())) {
            return Respuesta.SIN_RESPUESTA;
        }
        return administra.asBoolean() ? Respuesta.ADMINISTRA : Respuesta.NO_ADMINISTRA;
    }
}
