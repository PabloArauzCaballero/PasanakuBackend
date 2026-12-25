package bo.aportaya.identidad.infraestructura;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Elige el {@link GeneradorDeCodigoDeCorreo}.
 *
 * <p><b>Codigo fijo solo en TEST</b> (decision P2 de Pablo, 2026-12-04). Hacen falta las TRES cosas:
 *
 * <ol>
 *   <li>un perfil de prueba activo ({@code local} o {@code test}; TEST corre con {@code local});
 *   <li><b>ningun</b> otro perfil activo (lista blanca, sin distinguir mayusculas): {@code production,local},
 *       {@code PRODUCTION,local} o {@code produccion,local} NO activan el fijo (REV-B, R-B-03 y R-B-12);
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
    /** Lista BLANCA (R-B-12): solo estos perfiles, en cualquier mayuscula; cualquier otro anula el fijo. */
    private static final Set<String> DE_PRUEBA = Set.of("local", "test");

    @Bean
    GeneradorDeCodigoDeCorreo generadorDeCodigoDeCorreo(
            Environment entorno, @Value("${" + PROPIEDAD + ":}") String codigo) {
        boolean cargado = codigo != null && !codigo.isBlank();
        boolean permitido = soloPerfilesDePrueba(entorno.getActiveProfiles());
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

    /**
     * {@code true} solo si hay al menos un perfil activo y TODOS son {@code local} o {@code test}, sin distinguir
     * mayusculas: {@code production,local}, {@code PRODUCTION,local}, {@code produccion,local}, {@code prod} o
     * {@code staging} lo anulan, igual que cualquier perfil desconocido.
     */
    static boolean soloPerfilesDePrueba(String[] activos) {
        return activos.length > 0
                && Arrays.stream(activos)
                        .map(p -> p.trim().toLowerCase(Locale.ROOT))
                        .allMatch(DE_PRUEBA::contains);
    }
}
