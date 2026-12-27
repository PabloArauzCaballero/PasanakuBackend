package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * {@code aportaya.socios.retiros.habilitados} (D4, ADR-065): APAGADA por omision y en produccion hasta el dictamen L-11;
 * ningun compose la enciende: se enciende a mano por ambiente. Apagada, el retiro del socio responde 409 AP-CU149-01 ANTES de tocar nada (ni
 * publicidad, ni la base): no hay efecto que deshacer. La billetera igual informa el valor para que el portal oculte el
 * boton, pero ocultarlo no protege nada (regla 95.6.1): la barrera es esta.
 */
@Component
public class BanderaDeRetirosDeSocio {

    private final boolean habilitados;
    private final Optional<OffsetDateTime> salenDesde;

    /**
     * @param despachoDesde los pedidos desde este momento salen solos; los anteriores esperan que Tesoreria los libere con dos
     *     personas. Sin fecha no sale ninguno solo: encender el despacho no manda lo acumulado.
     */
    @Autowired
    public BanderaDeRetirosDeSocio(
            @Value("${aportaya.socios.retiros.habilitados:false}") boolean habilitados,
            @Value("${aportaya.socios.retiros.despacho-desde:}") String despachoDesde) {
        this.habilitados = habilitados;
        this.salenDesde = despachoDesde.isBlank() ? Optional.empty() : Optional.of(OffsetDateTime.parse(despachoDesde));
    }

    public BanderaDeRetirosDeSocio(boolean habilitados) {
        this(habilitados, "");
    }

    public Optional<OffsetDateTime> salenDesde() {
        return salenDesde;
    }

    public boolean habilitados() {
        return habilitados;
    }

    public void exigir() {
        if (!habilitados) {
            throw new ErrorDeSocio(
                    HttpStatus.CONFLICT,
                    CodigoError.de(149, 1),
                    "Los retiros del saldo del socio todavia no estan habilitados.");
        }
    }
}
