package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Tope;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Los topes del cupo de correos. Un valor que falta o imposible impide arrancar (regla 90.3.4). */
@Configuration
class ConfiguracionDelCupoDeCorreos {

    private static final String RAIZ = "aportaya.correo.cupo.";

    @Bean
    RepartoDeCorreos repartoDeCorreos(Environment entorno) {
        Map<Parte, Tope> partes = new EnumMap<>(Parte.class);
        for (Parte parte : Parte.values()) {
            String nombre = parte.name().toLowerCase(Locale.ROOT);
            int total = numero(entorno, nombre + ".total");
            // Al pedir el codigo del alta todavia no hay cuenta: ahi cuentan el correo y la red.
            partes.put(parte, new Tope(total, parte == Parte.ALTA ? total : numero(entorno, nombre + ".por-persona")));
        }
        return new RepartoDeCorreos(
                partes,
                numero(entorno, "alta.por-red"),
                numero(entorno, "socio.por-negocio"),
                numero(entorno, "aviso-por-ciento"));
    }

    private static int numero(Environment entorno, String nombre) {
        return entorno.getRequiredProperty(RAIZ + nombre, Integer.class);
    }
}
