package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo.Cupo;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo.Periodo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka del aporte al fondo: el periodo que abre (se pide) y el pago acreditado (se anota). */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ConsumidorDeAportesAlFondoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final PedirElAporteAlFondo pedir;
    private final AnotarElAporteAlFondo anotar;

    public ConsumidorDeAportesAlFondoKafka(PedirElAporteAlFondo pedir, AnotarElAporteAlFondo anotar) {
        this.pedir = pedir;
        this.anotar = anotar;
    }

    @KafkaListener(
            topics = "aportaya.grupos.grupo_iniciado",
            groupId = "${spring.application.name}-aporte-al-fondo-inicio",
            properties = "auto.offset.reset=latest")
    public void alIniciar(ConsumerRecord<String, String> registro) {
        pedir.pedir(leerInicio(registro));
    }

    @KafkaListener(
            topics = "aportaya.grupos.periodo_abierto",
            groupId = "${spring.application.name}-aporte-al-fondo-periodo",
            properties = "auto.offset.reset=latest")
    public void alAbrir(ConsumerRecord<String, String> registro) {
        pedir.pedir(leerPeriodo(registro));
    }

    @KafkaListener(
            topics = "aportaya.aportes.aporte_al_fondo_pagado",
            groupId = "${spring.application.name}-aporte-al-fondo-pagado")
    public void alPagar(ConsumerRecord<String, String> registro) {
        JsonNode c = cuerpo(registro);
        anotar.anotar(new AnotarElAporteAlFondo.Pagado(
                uuid(cabecera(registro, "event_id")),
                uuid(cabecera(registro, "correlation_id")),
                uuid(texto(c, "grupoId")),
                uuid(texto(c, "participanteId")),
                uuid(texto(c, "transaccionId")),
                dinero(texto(c, "monto"), texto(c, "moneda"))));
    }

    static Periodo leerInicio(ConsumerRecord<String, String> registro) {
        JsonNode c = cuerpo(registro);
        JsonNode periodo = c.path("periodo");
        String moneda = texto(c, "moneda");
        var cupos = new ArrayList<Cupo>();
        for (JsonNode cupo : c.path("cupos")) {
            cupos.add(new Cupo(
                    uuid(texto(cupo, "cupoId")),
                    uuid(texto(cupo, "participanteId")),
                    uuid(texto(cupo, "usuarioId")),
                    dinero(texto(cupo, "montoAporte"), moneda)));
        }
        return periodo(registro, c, periodo, texto(c, "iniciadoEn"), cupos);
    }

    static Periodo leerPeriodo(ConsumerRecord<String, String> registro) {
        JsonNode c = cuerpo(registro);
        var cupos = new ArrayList<Cupo>();
        for (JsonNode cupo : c.path("cupos")) {
            cupos.add(new Cupo(
                    uuid(texto(cupo, "cupoId")),
                    uuid(texto(cupo, "participanteId")),
                    uuid(texto(cupo, "usuarioId")),
                    dinero(texto(cupo.path("montoEsperado"), "monto"), texto(cupo.path("montoEsperado"), "moneda"))));
        }
        return periodo(registro, c, c, texto(c, "abiertoEn"), cupos);
    }

    private static Periodo periodo(
            ConsumerRecord<String, String> registro,
            JsonNode c,
            JsonNode fechas,
            String abiertoEn,
            ArrayList<Cupo> cupos) {
        try {
            return new Periodo(
                    uuid(cabecera(registro, "event_id")),
                    uuid(cabecera(registro, "correlation_id")),
                    uuid(texto(c, "grupoId")),
                    uuid(texto(fechas, "periodoId")),
                    LocalDate.parse(texto(fechas, "fechaLimitePago")),
                    LocalDate.parse(texto(fechas, "fechaFinGracia")),
                    OffsetDateTime.parse(abiertoEn),
                    cupos);
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static Dinero dinero(String monto, String moneda) {
        try {
            return Dinero.de(monto, Moneda.valueOf(moneda));
        } catch (ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El importe del evento no es valido", ilegible);
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        if (!nodo.hasNonNull(campo) || nodo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return nodo.get(campo).asText();
    }

    private static UUID uuid(String texto) {
        return UUID.fromString(texto);
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
