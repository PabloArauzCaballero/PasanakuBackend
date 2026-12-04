package bo.aportaya.identidad.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Elige el {@link GeneradorDeCodigoDeCorreo}.
 *
 * <p><b>Codigo fijo solo en TEST</b> (decision P2 de Pablo, 2026-12-04): existe unicamente con el perfil
 * {@code local} o {@code test} (TEST corre con {@code local}, despliegue/TEST.md) <i>y</i> la propiedad
 * {@code aportaya.verificacion-correo.codigo-fijo} con valor (variable {@code CODIGO_CORREO_FIJO} del entorno).
 * Con cualquier otro perfil ({@code production}, {@code staging}) la propiedad ni se lee: el codigo sale de
 * {@code SecureRandom} aunque este cargada. Es la misma idea que {@code GuardiaDeRecargaDePrueba} de
 * nucleo-financiero (el atajo de prueba atado al perfil), pero degradando a lo seguro en vez de impedir el
 * arranque, como pidio la orquestadora («con production el codigo es aleatorio y la propiedad no tiene efecto»,
 * {@code CodigoDeCorreoPorPerfilTest}).
 */
@Configuration(proxyBeanMethods = false)
class ConfiguracionDeCodigoDeCorreo {

    static final String PROPIEDAD = "aportaya.verificacion-correo.codigo-fijo";

    /** Local y TEST: el fijo si el entorno lo define; vacio o ausente, el aleatorio de siempre. */
    @Bean
    @Profile({"local", "test"})
    GeneradorDeCodigoDeCorreo codigoDeCorreoDePrueba(@Value("${" + PROPIEDAD + ":}") String codigo) {
        return codigo == null || codigo.isBlank() ? new CodigoDeCorreoAleatorio() : new CodigoDeCorreoFijo(codigo);
    }

    /** Cualquier otro perfil, incluido production y sin perfil: siempre aleatorio. */
    @Bean
    @Profile("!local & !test")
    GeneradorDeCodigoDeCorreo codigoDeCorreoAleatorio() {
        return new CodigoDeCorreoAleatorio();
    }
}
