package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link CuotasDelPeriodo} preguntado a `aportes` por su contrato ({@code GET /aportes/periodos/{periodoId}/cuotas},
 * {@code consultarCuotasDelPeriodo}, solo {@code SERVICIO_GRUPOS}) con la identidad de SERVICIO de grupos (regla 98.6),
 * tiempo maximo y circuit breaker ({@link ClienteConCircuito}).
 *
 * <p>200 con {@code generadas >= 0} para el MISMO periodo = ese conteo (R8-20: lo compara con los cupos quien pregunta).
 * Cualquier otra respuesta (4xx, 5xx, cuerpo sin el conteo, red caida, circuito abierto, sin credencial) es {@code empty}: la reconciliacion
 * la cuenta como «sin respuesta» y su vuelta queda en ERROR, nunca como «tiene» ni como «no tiene».
 */
@Component
public class CuotasDelPeriodoPorHttp implements CuotasDelPeriodo {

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
    public Optional<Integer> generadas(UUID periodoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return aportes.consultarComoServicio(
                            "/aportes/periodos/" + periodoId + "/cuotas", Respuesta.class, token.get())
                    .filter(r -> periodoId.equals(r.periodoId()) && r.generadas() != null && r.generadas() >= 0)
                    .map(Respuesta::generadas);
        } catch (RuntimeException noContesto) {
            // 5xx o cuerpo ilegible: no se sabe.
            return Optional.empty();
        }
    }

    /** El cuerpo del contrato de aportes. */
    private record Respuesta(UUID periodoId, Integer generadas) {}
}
