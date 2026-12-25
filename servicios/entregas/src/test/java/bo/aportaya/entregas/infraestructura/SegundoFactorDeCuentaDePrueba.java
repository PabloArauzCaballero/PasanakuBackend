package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.SegundoFactorDeCuenta;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Da el validador de PRODUCCION a las pruebas de otros paquetes, sin hacerlo publico. */
public final class SegundoFactorDeCuentaDePrueba {

    private SegundoFactorDeCuentaDePrueba() {}

    public static SegundoFactorDeCuenta real(JwtDecoder decodificador, String audiencia) {
        return new SegundoFactorDeCuentaPorJwt(decodificador, audiencia);
    }
}
