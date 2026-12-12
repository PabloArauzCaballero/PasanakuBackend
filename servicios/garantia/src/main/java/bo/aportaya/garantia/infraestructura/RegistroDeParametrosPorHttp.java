package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.RegistroDeParametros;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Lee los parametros vigentes de {@code tarifas} (F3.S8.M2): {@code GET /tarifas/parametros/{codigo}/vigente}, con la
 * identidad de SERVICIO de garantia (regla 98.6), tiempo maximo y circuit breaker ({@link ClienteConCircuito}), sin
 * reintento (es una lectura que se vuelve a pedir en la proxima operacion).
 *
 * <p>FALLBACK declarado: sin credencial, red caida, circuito abierto, 4xx/5xx o cuerpo vacio la respuesta es
 * {@link RegistroDeParametros.ParametroSinCargar} con el codigo; quien lo usa no avanza (falla cerrado). Nunca un
 * valor por defecto.
 */
@Component
public class RegistroDeParametrosPorHttp implements RegistroDeParametros {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public RegistroDeParametrosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.tarifas}") String urlDeTarifas,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeTarifas, "tarifas", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia: la usan las pruebas del adaptador. */
    RegistroDeParametrosPorHttp(RestClient.Builder constructor, String urlDeTarifas, CredencialDeServicio servicio) {
        this(constructor, urlDeTarifas, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    private record Version(String nivel, String valor, String moneda) {}

    @Override
    public List<Vigente> vigentes(String codigo) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            throw new ParametroSinCargar(codigo, "garantia no tiene credencial de servicio");
        }
        Version[] versiones;
        try {
            versiones = cliente.ejecutar(rest -> rest.get()
                    .uri("/tarifas/parametros/{codigo}/vigente", codigo)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(Version[].class));
        } catch (RuntimeException noSePudo) {
            throw new ParametroSinCargar(codigo, "el registro no respondio o no lo tiene cargado");
        }
        if (versiones == null || versiones.length == 0) {
            throw new ParametroSinCargar(codigo, "el registro no devolvio ninguna version vigente");
        }
        try {
            return java.util.Arrays.stream(versiones)
                    .map(v -> new Vigente(v.nivel(), new BigDecimal(v.valor()), v.moneda()))
                    .toList();
        } catch (NumberFormatException ilegible) {
            throw new ParametroSinCargar(codigo, "el registro devolvio un valor que no es un decimal");
        }
    }
}
