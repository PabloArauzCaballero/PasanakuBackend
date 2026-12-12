package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * D39: enciende el codigo por correo del operador solo si hacen falta las DOS cosas: la propiedad
 * {@code aportaya.identidad.operador.factor-por-correo=true} (variable {@code IDENTIDAD_FACTOR_CORREO_OPERADOR}) y
 * perfiles de prueba solamente (misma lista blanca que el codigo fijo de correo). Con cualquier perfil productivo
 * queda APAGADO aunque la variable este cargada, y se avisa.
 */
@Configuration(proxyBeanMethods = false)
class ConfiguracionDeFactorPorCorreoDeOperador {

    static final String PROPIEDAD = "aportaya.identidad.operador.factor-por-correo";

    private static final Logger BITACORA = LoggerFactory.getLogger(ConfiguracionDeFactorPorCorreoDeOperador.class);

    @Bean
    FactorPorCorreoDeOperador factorPorCorreoDeOperador(
            Environment entorno, @Value("${" + PROPIEDAD + ":false}") boolean pedido) {
        if (!pedido) {
            return FactorPorCorreoDeOperador.APAGADO;
        }
        if (!ConfiguracionDeCodigoDeCorreo.soloPerfilesDePrueba(entorno.getActiveProfiles())) {
            BITACORA.warn(
                    "{} esta en true pero se IGNORA: solo vale con perfil local/test y sin perfil productivo. "
                            + "El operador sigue con TOTP.",
                    PROPIEDAD);
            return FactorPorCorreoDeOperador.APAGADO;
        }
        BITACORA.warn("Codigo por correo para OPERADORES activo (solo TEST, D39). Produccion sigue con TOTP.");
        return new FactorPorCorreoDeOperador(true);
    }
}
