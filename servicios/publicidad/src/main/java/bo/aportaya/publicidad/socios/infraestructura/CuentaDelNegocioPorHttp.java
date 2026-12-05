package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ClienteConCircuito;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link CuentaDelNegocio} por {@code GET /billeteras-de-socio/{socioId}/cuenta-bancaria} de nucleo-financiero 1.10.0
 * ({@code consultarCuentaBancariaDeSocio}) con la identidad de SERVICIO. Solo se lee lo enmascarado y la verificacion.
 * 404 = sin cuenta; lo demas fuera de forma → NO_DISPONIBLE (falla cerrado).
 */
@Component
public class CuentaDelNegocioPorHttp implements CuentaDelNegocio {

    private static final Set<String> ESTADOS = Set.of("PENDIENTE", "VERIFICADO", "RECHAZADO", "VENCIDO");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public CuentaDelNegocioPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "nucleo-cuenta-de-socio", circuito);
        this.servicio = servicio;
    }

    @Override
    public Cuenta deSocio(UUID socioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Cuenta.noDisponible();
        }
        JsonNode r;
        try {
            r = cliente.ejecutar(rest -> rest.get()
                    .uri("/billeteras-de-socio/{id}/cuenta-bancaria", socioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.NotFound sinCuenta) {
            return Cuenta.sinCuenta();
        } catch (RuntimeException noSePudo) {
            return Cuenta.noDisponible();
        }
        return leer(r);
    }

    static Cuenta leer(JsonNode r) {
        if (r == null || !ESTADOS.contains(r.path("estadoVerificacion").asText("")) || !r.hasNonNull("enmascarado")) {
            return Cuenta.noDisponible();
        }
        // VENCIDO no esta en el enumerado de la ficha (PENDIENTE/VERIFICADO/RECHAZADO): para el expediente no es
        // valida.
        String estado = "VENCIDO".equals(r.path("estadoVerificacion").asText())
                ? "RECHAZADO"
                : r.path("estadoVerificacion").asText();
        return Cuenta.leida(r.path("enmascarado").asText(), estado);
    }
}
