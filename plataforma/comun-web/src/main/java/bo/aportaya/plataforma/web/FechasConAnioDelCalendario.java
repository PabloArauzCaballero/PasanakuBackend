package bo.aportaya.plataforma.web;

import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.format.Parser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.datetime.standard.Jsr310DateTimeFormatAnnotationFormatterFactory;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Una fecha de la peticion tiene un año de cuatro cifras.
 *
 * <p>ISO 8601 admite años de hasta nueve cifras con signo, y Java los lee; ninguno es una fecha de este producto. Se
 * rechazan al leerlos, como cualquier otro parametro mal formado: 400 {@code AP-VAL-02}.
 */
@Configuration
public class FechasConAnioDelCalendario implements WebMvcConfigurer {

    private static final int PRIMERO = 1;
    private static final int ULTIMO = 9999;

    /** La misma fecha, o {@link IllegalArgumentException} si el año no es de cuatro cifras. */
    static <T extends TemporalAccessor> T exigir(T fecha) {
        if (fecha.isSupported(ChronoField.YEAR)) {
            int anio = fecha.get(ChronoField.YEAR);
            if (anio < PRIMERO || anio > ULTIMO) {
                throw new IllegalArgumentException("El año no es de cuatro cifras");
            }
        }
        return fecha;
    }

    @Override
    public void addFormatters(FormatterRegistry registro) {
        registro.addFormatterForFieldAnnotation(new Fechas());
    }

    private static final class Fechas extends Jsr310DateTimeFormatAnnotationFormatterFactory {
        @Override
        public Parser<?> getParser(DateTimeFormat formato, Class<?> tipo) {
            Parser<?> lector = super.getParser(formato, tipo);
            return (texto, idioma) -> exigir((TemporalAccessor) lector.parse(texto, idioma));
        }
    }
}
