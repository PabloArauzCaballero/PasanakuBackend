package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@code GET /cuentas-bancarias/mia} de {@code entregas} (5.2.0) con el token de la persona: {@code entregas} decide de
 * quien es la cuenta y deja el rastro de la lectura. Tiempo maximo y circuito; sin reintento.
 *
 * <p>Falla cerrado: red, 4xx, 5xx, circuito abierto o un cuerpo sin los campos que deciden es {@link NoVerificable}.
 */
@Component
public class CuentaDeCobroPorHttp implements CuentaDeCobro {

    private final ClienteConCircuito entregas;

    public CuentaDeCobroPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.entregas}") String urlDeEntregas,
            @Value("${aportaya.retiro.destino.timeout:PT2S}") Duration timeout,
            ConfiguracionDeCircuito circuito) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.entregas =
                new ClienteConCircuito(constructor.requestFactory(fabrica), urlDeEntregas, "entregas-cuenta", circuito);
    }

    @Override
    public Respuesta deQuienPide() {
        Cuerpo cuerpo;
        try {
            cuerpo = entregas.ejecutar(rest -> rest.get()
                    .uri("/cuentas-bancarias/mia")
                    .headers(ClienteDeServicio::propagarElToken)
                    .retrieve()
                    .body(Cuerpo.class));
        } catch (RuntimeException sinRespuesta) {
            return new NoVerificable(sinRespuesta.getClass().getSimpleName());
        }
        if (cuerpo == null) {
            return new NoVerificable("cuerpo vacio");
        }
        if (cuerpo.cuenta() == null) {
            return new SinCuenta();
        }
        var c = cuerpo.cuenta();
        if (c.cuentaId() == null || c.numeroEnmascarado() == null || c.estado() == null || c.moneda() == null) {
            return new NoVerificable("cuerpo incompleto");
        }
        return new Cuenta(
                c.cuentaId(),
                c.entidadFinanciera() == null ? "" : c.entidadFinanciera(),
                c.numeroEnmascarado(),
                c.moneda().strip(),
                c.estado(),
                Optional.ofNullable(c.disponibleDesde()));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Cuerpo(Detalle cuenta) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Detalle(
            UUID cuentaId,
            String numeroEnmascarado,
            String entidadFinanciera,
            String moneda,
            String estado,
            OffsetDateTime disponibleDesde) {}
}
