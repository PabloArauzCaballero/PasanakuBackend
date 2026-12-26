package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Deja en la base los numeros de los plazos (R-UIF-24), para que la pantalla y la alarma lean los mismos.
 *
 * <p>Cuanto puede esperar una alerta sin analista lo define Cumplimiento. En produccion el proceso NO ARRANCA sin ese numero; en
 * TEST y en desarrollo arranca, y la pantalla dice que el plazo esta sin definir. Nunca se inventa uno.
 */
@Component
public class PlazosConfigurados implements ApplicationRunner {

    private final DSLContext dsl;
    private final PlazosRepositorio plazos;
    private final Reloj reloj;
    private final Map<Tipo, Integer> diasDeAviso = new EnumMap<>(Tipo.class);
    private final Optional<Integer> horasParaTomarUnaAlerta;

    public PlazosConfigurados(
            DSLContext dsl,
            PlazosRepositorio plazos,
            Reloj reloj,
            Environment entorno,
            @Value("${cumplimiento.plazos.horas-para-tomar-una-alerta:}") String horas) {
        this.dsl = dsl;
        this.plazos = plazos;
        this.reloj = reloj;
        for (Tipo tipo : Tipo.values()) {
            String propiedad = "cumplimiento.plazos.dias-de-aviso."
                    + tipo.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
            int dias = entorno.getRequiredProperty(propiedad, Integer.class);
            if (dias < 0 || dias > 90) {
                throw new IllegalStateException(propiedad + " tiene que estar entre 0 y 90");
            }
            diasDeAviso.put(tipo, dias);
        }
        this.horasParaTomarUnaAlerta = horas(horas);
        if (horasParaTomarUnaAlerta.isEmpty() && entorno.acceptsProfiles(Profiles.of("production", "staging"))) {
            throw new IllegalStateException(
                    "Falta CUMPLIMIENTO_HORAS_PARA_TOMAR_UNA_ALERTA: cuantas horas puede esperar una"
                            + " alerta sin analista. Lo define Cumplimiento; en produccion el servicio no arranca sin ese numero.");
        }
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        diasDeAviso.forEach((tipo, dias) -> plazos.configurar(
                dsl,
                tipo,
                dias,
                tipo == Tipo.ALERTA_SIN_ANALISTA ? horasParaTomarUnaAlerta : Optional.empty(),
                reloj.hoy(),
                ahora));
    }

    private static Optional<Integer> horas(String valor) {
        if (valor == null || valor.isBlank()) {
            return Optional.empty();
        }
        try {
            int horas = Integer.parseInt(valor.strip());
            if (horas > 0) {
                return Optional.of(horas);
            }
        } catch (NumberFormatException e) {
            throw new IllegalStateException("CUMPLIMIENTO_HORAS_PARA_TOMAR_UNA_ALERTA no es un numero entero", e);
        }
        throw new IllegalStateException("CUMPLIMIENTO_HORAS_PARA_TOMAR_UNA_ALERTA tiene que ser mayor que cero");
    }
}
