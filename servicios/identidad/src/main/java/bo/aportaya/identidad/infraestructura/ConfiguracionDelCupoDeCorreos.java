package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Tope;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Los topes del cupo de correos. Un valor que falta o imposible impide arrancar (regla 90.3.4). */
@Configuration
class ConfiguracionDelCupoDeCorreos {

    private static final String RAIZ = "aportaya.correo.cupo.";
    /** Las que se piden sin una cuenta aprobada: con varias cuentas propias se agotaria la parte entera. */
    private static final Set<Parte> CON_RED = Set.of(Parte.ALTA, Parte.RECUPERACION, Parte.INGRESO);

    @Bean
    RepartoDeCorreos repartoDeCorreos(Environment entorno) {
        Map<Parte, Tope> partes = new EnumMap<>(Parte.class);
        for (Parte parte : Parte.values()) {
            String nombre = parte.name().toLowerCase(Locale.ROOT);
            int total = numero(entorno, nombre + ".total");
            // Al pedir el codigo del alta todavia no hay cuenta: ahi cuentan el correo y la red.
            partes.put(
                    parte,
                    new Tope(
                            total,
                            parte == Parte.ALTA ? total : numero(entorno, nombre + ".por-persona"),
                            CON_RED.contains(parte) ? numero(entorno, nombre + ".por-red") : total));
        }
        return new RepartoDeCorreos(partes, numero(entorno, "socio.por-negocio"), numero(entorno, "aviso-por-ciento"));
    }

    private static int numero(Environment entorno, String nombre) {
        return entorno.getRequiredProperty(RAIZ + nombre, Integer.class);
    }
}
