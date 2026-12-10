package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.EnfriamientoDeCuentas;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Lee la ventana de enfriamiento de {@code tarifas} (F3.S8.M2): {@code GET /tarifas/parametros/{codigo}/vigente},
 * con la identidad de SERVICIO de entregas (regla 98.6), tiempo maximo y circuit breaker ({@link ClienteConCircuito}),
 * sin reintento (una lectura que se repite en la proxima operacion).
 *
 * <p>La unidad del catalogo es DIAS y admite fraccion: {@code 1} son 24 h, {@code 0.5} son 12 h. FALLBACK declarado:
 * sin credencial, red caida, circuito abierto, 4xx/5xx, cuerpo ilegible, valor que no es decimal o no positivo, la
 * respuesta es {@link EnfriamientoDeCuentas.ParametroSinCargar}: no se verifica ni se desembolsa (falla cerrado).
 */
@Component
public class EnfriamientoDeCuentasPorRegistro implements EnfriamientoDeCuentas {

    private static final BigDecimal SEGUNDOS_POR_DIA =
            BigDecimal.valueOf(Duration.ofDays(1).getSeconds());

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public EnfriamientoDeCuentasPorRegistro(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.tarifas}") String urlDeTarifas,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeTarifas, "tarifas", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia: la usan las pruebas del adaptador. */
    EnfriamientoDeCuentasPorRegistro(
            RestClient.Builder constructor, String urlDeTarifas, CredencialDeServicio servicio) {
        this(constructor, urlDeTarifas, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    private record Version(String valor) {}

    @Override
    public Duration vigente() {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            throw new ParametroSinCargar("entregas no tiene credencial de servicio");
        }
        Version[] versiones;
        try {
            versiones = cliente.ejecutar(rest -> rest.get()
                    .uri("/tarifas/parametros/{codigo}/vigente", CODIGO)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(Version[].class));
        } catch (RuntimeException noSePudo) {
            throw new ParametroSinCargar("el registro no respondio o no lo tiene cargado");
        }
        if (versiones == null || versiones.length == 0) {
            throw new ParametroSinCargar("el registro no devolvio ninguna version vigente");
        }
        BigDecimal dias;
        try {
            dias = new BigDecimal(versiones[0].valor());
        } catch (NumberFormatException | NullPointerException ilegible) {
            throw new ParametroSinCargar("el registro devolvio un valor que no es un decimal");
        }
        if (dias.signum() <= 0) {
            throw new ParametroSinCargar("el valor tiene que ser positivo (regla 90.3.4)");
        }
        return Duration.ofSeconds(dias.multiply(SEGUNDOS_POR_DIA)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact());
    }
}
