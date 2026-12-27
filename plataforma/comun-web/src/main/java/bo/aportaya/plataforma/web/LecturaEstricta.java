package bo.aportaya.plataforma.web;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.deser.InstantDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAccessor;

/**
 * Lo que un cuerpo puede traer bien escrito como JSON y no es un dato: un caracter partido (que despues no se puede
 * guardar ni volver a escribir) y una fecha con un año que no es de cuatro cifras. Los dos son 400.
 */
final class LecturaEstricta extends SimpleModule {

    private static final long serialVersionUID = 1L;

    LecturaEstricta() {
        super("aportaya-lectura-estricta");
        addDeserializer(String.class, new Texto());
        addDeserializer(LocalDate.class, new Fecha<>(LocalDate.class, LocalDateDeserializer.INSTANCE));
        addDeserializer(OffsetDateTime.class, new Fecha<>(OffsetDateTime.class, InstantDeserializer.OFFSET_DATE_TIME));
    }

    private static final class Texto extends StdScalarDeserializer<String> {
        private static final long serialVersionUID = 1L;

        Texto() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser cuerpo, DeserializationContext contexto) throws IOException {
            String texto = StringDeserializer.instance.deserialize(cuerpo, contexto);
            if (texto != null && tieneUnCaracterPartido(texto)) {
                // Sin el texto en el mensaje: lo escribio una persona.
                return (String) contexto.handleWeirdStringValue(String.class, "", "caracter invalido");
            }
            return texto;
        }

        private static boolean tieneUnCaracterPartido(String texto) {
            for (int i = 0; i < texto.length(); i++) {
                char c = texto.charAt(i);
                if (Character.isHighSurrogate(c)
                        && i + 1 < texto.length()
                        && Character.isLowSurrogate(texto.charAt(i + 1))) {
                    i++;
                } else if (Character.isSurrogate(c)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Fecha<T extends TemporalAccessor> extends StdScalarDeserializer<T> {
        private static final long serialVersionUID = 1L;

        private final transient JsonDeserializer<T> lector;

        Fecha(Class<T> tipo, JsonDeserializer<T> lector) {
            super(tipo);
            this.lector = lector;
        }

        @Override
        @SuppressWarnings("unchecked")
        public T deserialize(JsonParser cuerpo, DeserializationContext contexto) throws IOException {
            T fecha = lector.deserialize(cuerpo, contexto);
            try {
                return fecha == null ? null : FechasConAnioDelCalendario.exigir(fecha);
            } catch (IllegalArgumentException fueraDelCalendario) {
                return (T) contexto.handleWeirdStringValue(_valueClass, "", fueraDelCalendario.getMessage());
            }
        }
    }
}
