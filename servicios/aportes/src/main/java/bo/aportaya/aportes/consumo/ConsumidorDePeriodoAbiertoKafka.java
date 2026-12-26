package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CU21AbrirCuotaDelPeriodo}: escucha {@code grupos.periodo_abierto}
 * (pacto {@code contratos/pactos/grupos-aportes-periodo-abierto.json}).
 *
 * <p>No decide nada: lee el sobre (cabeceras {@code event_id} y {@code correlation_id}, cuerpo JSON con el periodo, su
 * estado, sus fechas y los cupos con su titular y su aporte) y se lo entrega. Un mensaje al que le falta una cabecera o un
 * campo, con un identificador que no es UUID, una fecha que no es ISO o un importe que no es una cadena de dos decimales,
 * se RECHAZA (excepcion) en vez de ignorarse: perderlo en silencio deja un periodo abierto sin cuotas, que nadie cobra.
 *
 * <p><b>Encendido por omision</b> ({@code aportaya.periodo-abierto.consumo-habilitado}): es el camino normal de cada
 * periodo. El manejo de errores es el del contenedor de Spring Kafka. Un rechazo NO marca el evento como consumido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.periodo-abierto.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDePeriodoAbiertoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDePeriodoAbiertoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU21AbrirCuotaDelPeriodo abrir;

    public ConsumidorDePeriodoAbiertoKafka(CU21AbrirCuotaDelPeriodo abrir) {
        this.abrir = abrir;
    }

    @KafkaListener(topics = "aportaya.grupos.periodo_abierto", groupId = "${spring.application.name}-periodo-abierto")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        PeriodoAbierto abierto = leer(registro);
        var salida = abrir.procesar(abierto);
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "periodo abierto {} (grupo {}, periodo {}) -> {} ({} obligaciones nuevas, {} cuota(s) anteriores a EN_MORA)",
                abierto.eventoId(),
                abierto.periodo().grupoId(),
                abierto.periodo().periodoId(),
                salida.resultado(),
                salida.creadas(),
                salida.enMora());
    }

    static PeriodoAbierto leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            JsonNode cupos = cuerpo.get("cupos");
            if (cupos == null || !cupos.isArray()) {
                throw new IllegalArgumentException("El evento no trae cupos");
            }
            List<CalendarioDelPeriodo.Cupo> leidos = new ArrayList<>();
            for (JsonNode c : cupos) {
                JsonNode importe = c.get("montoEsperado");
                if (importe == null || !importe.isObject()) {
                    throw new IllegalArgumentException("Un cupo no trae montoEsperado");
                }
                leidos.add(new CalendarioDelPeriodo.Cupo(
                        uuid(c, "cupoId"),
                        uuid(c, "participanteId"),
                        deQuienEs(c),
                        Dinero.de(texto(importe, "monto"), Moneda.valueOf(texto(importe, "moneda")))));
            }
            JsonNode numero = cuerpo.get("numero");
            if (numero == null || !numero.canConvertToInt()) {
                throw new IllegalArgumentException("El evento no trae numero");
            }
            var periodo = new CalendarioDelPeriodo.Periodo(
                    uuid(cuerpo, "periodoId"),
                    uuid(cuerpo, "grupoId"),
                    numero.asInt(),
                    texto(cuerpo, "estado"),
                    fecha(cuerpo, "fechaLimitePago"),
                    fecha(cuerpo, "fechaFinGracia"),
                    List.copyOf(leidos));
            return new PeriodoAbierto(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    periodo);
        } catch (JsonProcessingException
                | IllegalArgumentException
                | DateTimeParseException
                | ErrorDeDominio ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    /** Solo sirve para contar personas: si falta o viene mal, el periodo tiene que tener sus cuotas igual. */
    private static Optional<UUID> deQuienEs(JsonNode cupo) {
        if (!cupo.hasNonNull("usuarioId")) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(cupo.get("usuarioId").asText()));
        } catch (IllegalArgumentException malFormado) {
            BITACORA.warn(
                    "el cupo {} trae un usuarioId que no es un identificador: se sigue sin el", texto(cupo, "cupoId"));
            return Optional.empty();
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }

    private static LocalDate fecha(JsonNode cuerpo, String campo) {
        return LocalDate.parse(texto(cuerpo, campo));
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
