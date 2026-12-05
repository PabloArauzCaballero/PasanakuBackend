package bo.aportaya.plataforma.web.observabilidad;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.pattern.CompositeConverter;

/**
 * R12-07 (REV-12) · {@code %json(...)}: escapa lo que envuelve como cadena JSON, para el appender ESTRUCTURADO.
 *
 * <p>El patron armaba el JSON pegando texto: una comilla en el mensaje (p. ej. {@code token="[PROTEGIDO]"}), un salto de
 * linea o un tabulador del stack dejaban la linea invalida y el agregador la descartaba o la partia. Escapa comillas,
 * barra invertida y TODO caracter de control (RFC 8259 §7).
 */
public class EscapadoJson extends CompositeConverter<ILoggingEvent> {

    @Override
    protected String transform(ILoggingEvent evento, String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }
        StringBuilder salida = new StringBuilder(texto.length() + 16);
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            switch (c) {
                case '"' -> salida.append("\\\"");
                case '\\' -> salida.append("\\\\");
                case '\n' -> salida.append("\\n");
                case '\r' -> salida.append("\\r");
                case '\t' -> salida.append("\\t");
                default -> {
                    if (c < 0x20) {
                        salida.append(String.format("\\u%04x", (int) c));
                    } else {
                        salida.append(c);
                    }
                }
            }
        }
        return salida.toString();
    }
}
