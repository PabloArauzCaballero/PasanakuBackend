package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code grupos} quien es hoy el dueño de un turno ({@code consultarTitularDelTurno}), con la identidad de
 * SERVICIO de entregas. Tiempo maximo y circuit breaker; toda falla, y una respuesta de OTRO turno, es vacio: no se paga.
 * Pacto: {@code contratos/pactos/grupos-entregas-titular-del-turno.json}.
 */
@Component
public class TitularDelTurnoPorHttp implements TitularDelTurno {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public TitularDelTurnoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeGrupos, "grupos-titular", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia: lo usan las pruebas del adaptador. */
    TitularDelTurnoPorHttp(RestClient.Builder constructor, String urlDeGrupos, CredencialDeServicio servicio) {
        this(constructor, urlDeGrupos, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    @Override
    public Optional<Respuesta> delTurno(UUID turnoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> rest.get()
                            .uri("/grupos/turnos/{id}/titular", turnoId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(Cuerpo.class)))
                    .filter(c -> turnoId.equals(c.turnoId()))
                    // «Sin dueño» lo tiene que decir grupos: un cuerpo sin el campo no se lee como que no lo hay.
                    .filter(c -> c.tieneTitular() != null && c.tieneTitular() == (c.participanteId() != null))
                    .map(c -> new Respuesta(Optional.ofNullable(c.participanteId())));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    private record Cuerpo(UUID turnoId, Boolean tieneTitular, UUID participanteId) {}
}
