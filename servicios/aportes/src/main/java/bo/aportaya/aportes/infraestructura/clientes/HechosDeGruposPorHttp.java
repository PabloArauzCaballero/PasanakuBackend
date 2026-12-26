package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos.Rotulo;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a `grupos` por su contrato, con el token de quien paga (el destino aplica SU politica de
 * fila). Si grupos no contesta, vacio: para dinero eso se rechaza, no se asume que si. Con tiempo maximo y
 * circuit breaker ({@link ClienteConCircuito}); con el circuito abierto la respuesta es la misma (vacio).
 */
@Component
public class HechosDeGruposPorHttp implements HechosDeGrupos {
    private final ClienteConCircuito grupos;

    @Autowired
    public HechosDeGruposPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            ConfiguracionDeCircuito circuito) {
        this.grupos = new ClienteConCircuito(constructor, url, "grupos-admisibilidad", circuito);
    }

    /** Con los parametros del plan de resiliencia: la usan las pruebas del adaptador. */
    HechosDeGruposPorHttp(RestClient.Builder constructor, String url) {
        this(constructor, url, ConfiguracionDeCircuito.porOmision());
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia `grupos`. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return grupos.estado();
    }

    /**
     * REV1-R3-05 · todo lo que no sea un 200 legible y completo es vacio, y quien pregunta responde AP-CU21-07: un 5xx
     * o un cuerpo ilegible NO salen como AP-DOM-01 ni como 500 (ni con el nombre del dependido en el mensaje). El
     * circuito igual los cuenta como fallo: {@link ClienteConCircuito} los registra antes de que se traduzcan aca.
     */
    @Override
    public Optional<Admisibilidad> admisibilidad(UUID participanteId, UUID periodoId) {
        try {
            return grupos.consultar(
                            "/grupos/obligaciones/admisibilidad?participanteId=" + participanteId + "&periodoId="
                                    + periodoId,
                            Respuesta.class)
                    .flatMap(Respuesta::aAdmisibilidad);
        } catch (RuntimeException noSePudo) {
            // 5xx o cuerpo ilegible: no se sabe, y quien pregunta rechaza (denegar por omision).
            return Optional.empty();
        }
    }

    /** Sin alguno de los dos hechos no hay respuesta: no se completa con {@code false} lo que grupos no dijo. */
    private record Respuesta(
            Boolean esDelUsuario,
            Boolean periodoAbierto,
            String grupoNombre,
            Integer periodoNumero,
            String participaDesde) {
        Optional<Admisibilidad> aAdmisibilidad() {
            if (esDelUsuario == null || periodoAbierto == null) {
                return Optional.empty();
            }
            // B-58: el rotulo es opcional (grupos 1.1.0); a medias o mal formado no se inventa, se omite.
            Optional<Rotulo> rotulo =
                    grupoNombre != null && !grupoNombre.isBlank() && periodoNumero != null && periodoNumero > 0
                            ? Optional.of(new Rotulo(grupoNombre, periodoNumero))
                            : Optional.empty();
            return Optional.of(new Admisibilidad(esDelUsuario, periodoAbierto, rotulo, instante(participaDesde)));
        }

        /** Una fecha que no se entiende es no tenerla: quien la necesita rechaza. */
        private static Optional<Instant> instante(String texto) {
            try {
                return Optional.ofNullable(texto)
                        .map(t -> OffsetDateTime.parse(t).toInstant());
            } catch (DateTimeParseException ilegible) {
                return Optional.empty();
            }
        }
    }
}
