package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Las clases reales con condicion de perfil, y nada mas: vive en este paquete porque la guardia es de paquete. */
@TestConfiguration
@Import({
    GuardiaDeSimulaciones.class,
    DesembolsosProveedorLocal.class,
    RetirosProveedorSimulado.class,
    SegundoFactorStepUp.class,
    SegundoFactorLocal.class
})
public class ConfiguracionDeSimulacionesParaPruebas {

    @Bean
    JwtDecoder decodificador() {
        return Mockito.mock(JwtDecoder.class);
    }

    @Bean
    ConsumoDeEvidenciaMfa consumo() {
        return Mockito.mock(ConsumoDeEvidenciaMfa.class);
    }
}
