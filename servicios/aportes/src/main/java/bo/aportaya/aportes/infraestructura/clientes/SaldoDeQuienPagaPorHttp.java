package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.SaldoDeQuienPaga;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta a {@code nucleo-financiero}, con el token de la persona, cual es su billetera ({@code consultarCuentaPropia}) y
 * cuanto tiene disponible ({@code consultarSaldo}). El usuario sale del token: no hay forma de preguntar por otro.
 *
 * <p>FALLBACK declarado (falla CERRADO): red caida, circuito abierto, 4xx, 5xx, cuerpo ilegible, otra cuenta u otra moneda, todo
 * es vacio y la cuota no se cobra (AP-CU21-15).
 */
@Component
public class SaldoDeQuienPagaPorHttp implements SaldoDeQuienPaga {

    private final ClienteConCircuito nucleo;

    @Autowired
    public SaldoDeQuienPagaPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String url,
            ConfiguracionDeCircuito circuito) {
        this.nucleo = new ClienteConCircuito(constructor, url, "nucleo-financiero-saldo-propio", circuito);
    }

    @Override
    public Optional<Dinero> disponible(Moneda moneda) {
        try {
            return nucleo.consultar("/billetera/cuentas/propia?moneda=" + moneda.name(), Cuenta.class)
                    .filter(c -> c.cuentaId() != null)
                    .flatMap(c -> nucleo.consultar("/billetera/" + c.cuentaId() + "/saldo?soloLibro=true", Saldo.class)
                            .filter(s -> c.cuentaId().equals(s.cuentaId())))
                    .map(Saldo::disponible)
                    .filter(d -> d != null && moneda.name().equals(d.moneda()))
                    .map(d -> Dinero.de(new BigDecimal(d.monto()), moneda));
        } catch (RuntimeException noSePudo) {
            // 5xx o cuerpo ilegible: no se sabe, y quien pregunta no cobra (denegar por omision).
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Cuenta(UUID cuentaId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Saldo(UUID cuentaId, Importe disponible) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Importe(String monto, String moneda) {}
}
