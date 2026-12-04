package bo.aportaya.identidad.infraestructura;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Elige el {@link GeneradorDeCodigoDeCorreo}.
 *
 * <p><b>Codigo fijo solo en TEST</b> (decision P2 de Pablo, 2026-12-04). Hacen falta las TRES cosas:
 *
 * <ol>
 *   <li>un perfil de prueba activo ({@code local} o {@code test}; TEST corre con {@code local});
 *   <li><b>ningun</b> perfil productivo activo ({@code production}, {@code prod} o {@code staging}), en
 *       cualquier combinacion: {@code production,local} NO activa el fijo (REV-B, R-B-03);
 *   <li>la propiedad {@code aportaya.verificacion-correo.codigo-fijo} con valor (variable
 *       {@code CODIGO_CORREO_FIJO}).
 * </ol>
 *
 * <p>Si falta cualquiera, el codigo sale de {@code SecureRandom} y la propiedad no tiene efecto. Al arrancar con
 * el fijo activo queda un WARN en el log, <b>sin el valor</b> (regla 90.2.9); si la propiedad esta cargada pero se
 * ignora por el perfil, tambien se avisa. Pruebas: {@code CodigoDeCorreoPorPerfilTest}.
 */
@Configuration(proxyBeanMethods = false)
class ConfiguracionDeCodigoDeCorreo {

    static final String PROPIEDAD = "aportaya.verificacion-correo.codigo-fijo";

    private static final Logger BITACORA = LoggerFactory.getLogger(ConfiguracionDeCodigoDeCorreo.class);
    private static final Profiles DE_PRUEBA = Profiles.of("local | test");
    private static final Profiles PRODUCTIVOS = Profiles.of("production | prod | staging");

    @Bean
    GeneradorDeCodigoDeCorreo generadorDeCodigoDeCorreo(
            Environment entorno, @Value("${" + PROPIEDAD + ":}") String codigo) {
        boolean cargado = codigo != null && !codigo.isBlank();
        boolean permitido = entorno.acceptsProfiles(DE_PRUEBA) && !entorno.acceptsProfiles(PRODUCTIVOS);
        if (!cargado) {
            return new CodigoDeCorreoAleatorio();
        }
        if (!permitido) {
            BITACORA.warn(
                    "{} esta cargada pero se IGNORA: solo vale con perfil local/test y sin perfil productivo. "
                            + "El codigo de correo es aleatorio.",
                    PROPIEDAD);
            return new CodigoDeCorreoAleatorio();
        }
        CodigoDeCorreoFijo fijo = new CodigoDeCorreoFijo(codigo);
        BITACORA.warn(
                "Codigo de correo FIJO activo (solo TEST, decision P2). Cualquier correo se confirma con el valor de {}"
                        + " (no se registra). Nunca en produccion.",
                PROPIEDAD);
        return fijo;
    }
}
