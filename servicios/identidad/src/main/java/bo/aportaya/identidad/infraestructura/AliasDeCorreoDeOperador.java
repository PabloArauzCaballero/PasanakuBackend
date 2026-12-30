package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Decision D-7 del dueno: en produccion, una persona por cargo. Un correo con alias ({@code casilla+cargo@}) llega a la
 * misma casilla que otro cargo, asi que solo vale con perfiles de prueba.
 */
@Component
public class AliasDeCorreoDeOperador {

    private final boolean admitidos;

    public AliasDeCorreoDeOperador(Environment entorno) {
        this.admitidos = ConfiguracionDeCodigoDeCorreo.soloPerfilesDePrueba(entorno.getActiveProfiles());
    }

    public void exigirCasillaPropia(String correo) {
        if (!admitidos && correo.substring(0, correo.indexOf('@') + 1).contains("+")) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 24),
                    "Usa el correo propio de la persona: un alias (con +) no es otra persona en produccion.");
        }
    }
}
