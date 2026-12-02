package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link CuotasDelPeriodo} preguntado a `aportes` por su contrato ({@code GET /aportes/periodos/{periodoId}/recaudo}) con la
 * identidad de SERVICIO de grupos (regla 98.6), tiempo maximo y circuit breaker ({@link ClienteConCircuito}).
 *
 * <p>Se lee solo el estado y, en un 422, el codigo: 200 = {@code CON_CUOTAS}; 422 {@code AP-CU21-05} = {@code SIN_CUOTAS}.
 * Cualquier otra respuesta (otro 4xx, 5xx, red caida, circuito abierto, sin credencial) es {@code empty}: la reconciliacion
 * la cuenta como «sin respuesta» y su vuelta queda en ERROR, nunca como «tiene» ni como «no tiene».
 */
@Component
public class CuotasDelPeriodoPorHttp implements CuotasDelPeriodo {

    static final String SIN_OBLIGACIONES = "AP-CU21-05";

    private final ClienteConCircuito aportes;
    private final CredencialDeServicio servicio;

    @Autowired
    public CuotasDelPeriodoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor, urlAportes, "aportes-cuotas", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    CuotasDelPeriodoPorHttp(RestClient.Builder constructor, String urlAportes, CredencialDeServicio servicio) {
        this(constructor, urlAportes, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    @Override
    public Optional<Estado> delPeriodo(UUID periodoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return aportes.ejecutar(rest -> rest.get()
                    .uri("/aportes/periodos/" + periodoId + "/recaudo")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .exchange((pedido, respuesta) -> {
                        int estado = respuesta.getStatusCode().value();
                        if (estado == 200) {
                            return Optional.of(Estado.CON_CUOTAS);
                        }
                        if (estado == 422) {
                            Map<?, ?> cuerpo = respuesta.bodyTo(Map.class);
                            if (cuerpo != null && SIN_OBLIGACIONES.equals(cuerpo.get("codigo"))) {
                                return Optional.of(Estado.SIN_CUOTAS);
                            }
                        }
                        if (respuesta.getStatusCode().is5xxServerError()) {
                            // Cuenta como fallo del dependido para el circuito, igual que en el resto de los clientes.
                            throw new RestClientException("aportes respondio " + estado);
                        }
                        return Optional.<Estado>empty();
                    }));
        } catch (RestClientException noContesto) {
            return Optional.empty();
        }
    }
}
