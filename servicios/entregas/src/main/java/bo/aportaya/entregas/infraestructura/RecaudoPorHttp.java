package bo.aportaya.entregas.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code aportes} cuanto del pozo es caja confirmada.
 *
 * <p>Tiempo maximo y circuit breaker ({@link ClienteConCircuito}), sin reintento y sin respuesta parcial:
 * cualquier falla (red, 4xx, 5xx, JSON roto, circuito abierto) es vacio y quien pregunta no avanza (denegar por
 * omision). FALLBACK declarado: con {@code aportes} caido el pozo no se puede afirmar, asi que la entrega NO se
 * liquida (el usuario ve «procesando», regla 98.4.1); NO se usa el ultimo recaudo conocido (decision de
 * Tesoreria pendiente, ver evidencia/carril-S2/DEUDA-circuit-breaker-clientes-http.md).
 *
 * <p>F1.L1.M07 (regla 98.6): la pregunta viaja con la identidad de SERVICIO de entregas ({@code SERVICIO_ENTREGAS}),
 * nunca con el token de una sesion. Sin credencial de servicio no sale la peticion: vacio, y la entrega no avanza.
 */
@Component
public class RecaudoPorHttp implements RecaudoDelPozo {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public RecaudoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    RecaudoPorHttp(RestClient.Builder constructor, String urlDeAportes, CredencialDeServicio servicio) {
        this(constructor, urlDeAportes, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia `aportes`. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    @Override
    public Optional<Recaudo> consultar(UUID periodoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> rest.get()
                            .uri("/aportes/periodos/{id}/recaudo", periodoId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(Respuesta.class)))
                    .map(Respuesta::aRecaudo);
        } catch (org.springframework.web.client.RestClientResponseException respondio) {
            // B1 (EJEC10): un 422 AP-CU21-05 es una RESPUESTA de aportes («el periodo no tiene obligaciones»), no una
            // caida: decir «aportes no respondio» invitaba a reintentar algo que no cambia. Cualquier otro 4xx o 5xx
            // sigue siendo vacio (denegar por omision).
            if (respondio.getStatusCode().value() == 422 && esSinObligaciones(respondio.getResponseBodyAsString())) {
                throw new RecaudoDelPozo.PeriodoSinObligaciones(periodoId);
            }
            return Optional.empty();
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    /** El cuerpo de error del contrato de aportes ({@code Error}): solo se mira el codigo. */
    private static boolean esSinObligaciones(String cuerpo) {
        try {
            var arbol = JSON.readTree(cuerpo);
            return arbol != null && "AP-CU21-05".equals(arbol.path("codigo").asText());
        } catch (java.io.IOException | RuntimeException ilegible) {
            return false;
        }
    }

    private record Importe(String monto, String moneda) {
        Dinero aDinero() {
            return Dinero.de(new BigDecimal(monto), Moneda.valueOf(moneda));
        }
    }

    private record Respuesta(
            UUID periodoId,
            UUID grupoId,
            OffsetDateTime corteEn,
            Importe pozo,
            Importe confirmado,
            Importe cubiertoMutual) {

        Recaudo aRecaudo() {
            return new Recaudo(
                    periodoId, grupoId, corteEn, pozo.aDinero(), confirmado.aDinero(), cubiertoMutual.aDinero());
        }
    }
}
