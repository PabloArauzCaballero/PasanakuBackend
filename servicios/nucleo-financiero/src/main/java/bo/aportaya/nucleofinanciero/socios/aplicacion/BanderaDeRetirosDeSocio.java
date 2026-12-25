package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * {@code aportaya.socios.retiros.habilitados} (D4, ADR-065): APAGADA por omision y en produccion hasta el dictamen L-11;
 * el compose de TEST la enciende. Apagada, el retiro del socio responde 409 AP-CU149-01 ANTES de tocar nada (ni
 * publicidad, ni la base): no hay efecto que deshacer. La billetera igual informa el valor para que el portal oculte el
 * boton, pero ocultarlo no protege nada (regla 95.6.1): la barrera es esta.
 */
@Component
public class BanderaDeRetirosDeSocio {

    private final boolean habilitados;

    public BanderaDeRetirosDeSocio(@Value("${aportaya.socios.retiros.habilitados:false}") boolean habilitados) {
        this.habilitados = habilitados;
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
