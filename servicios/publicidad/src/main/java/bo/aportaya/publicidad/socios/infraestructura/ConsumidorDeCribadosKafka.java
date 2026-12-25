package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-143 paso 5 · consume {@code cumplimiento.cribado_resuelto} ({cribadoId, referenciaId, resultado, resueltoPor}) cuando el oficial
 * confirma o descarta una coincidencia: DESCARTADA → el expediente vuelve a EN_REVISION; CONFIRMADA → el negocio queda frenado (R-PUB-35).
 * Idempotente por evento ({@code evento_consumido}, en la MISMA transaccion que el cambio) y por estado (el UPDATE no
 * toca un expediente ya resuelto): la entrega es at-least-once (regla 98.3.4). Si llega antes de que el control este anotado no
 * se da por atendido: se reintenta con tope y, si nunca aparece, queda en la cola de fallos con su alarma (condicion 168).
 * Una CONFIRMADA sin control frena al negocio en el acto, con una marca por aclarar. Un sobre ilegible o con un resultado
 * fuera del enumerado, o resuelto por alguien del negocio (lo rechaza la base), no se aplica (excepcion: reintento / cola muerta). La bitacora lleva ids, nunca razon social ni NIT.
 */
@Component
public class ConsumidorDeCribadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCribadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> RESULTADOS = Set.of("CONFIRMADA", "DESCARTADA");
    static final String CONSUMIDOR = "publicidad.socios.cribado_resuelto";

    private final Datos datos;
    private final ControlesEnListasRepositorio controles;
    private final FrenoDelNegocio freno;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeCribadosKafka(
            Datos datos,
            ControlesEnListasRepositorio controles,
            FrenoDelNegocio freno,
            PlatformTransactionManager tx,
            Reloj reloj) {
        this.datos = datos;
        this.controles = controles;
        this.freno = freno;
        this.transaccion = new TransactionTemplate(tx);
        this.reloj = reloj;
    }

    @KafkaListener(topics = "aportaya.cumplimiento.cribado_resuelto", groupId = "${spring.application.name}-socios")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si movio un expediente. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("cribado_resuelto ilegible", ilegible);
        }
        String resultado = e.path("resultado").asText("");
        if (!RESULTADOS.contains(resultado)) {
            throw new IllegalArgumentException("cribado_resuelto con un resultado fuera del contrato");
        }
        UUID cribadoId = UUID.fromString(e.path("cribadoId").asText());
        UUID socioId = UUID.fromString(e.path("referenciaId").asText());
        // Un aviso emitido antes de la 1.8.0 de cumplimiento no lo trae: se aplica igual, sin saber quien fue.
        UUID quien = e.hasNonNull("resueltoPor")
                ? UUID.fromString(e.path("resueltoPor").asText())
                : null;
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Boolean movio;
        try {
            movio = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
                if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                    return false; // ya procesado
                }
                return freno.avisando(
                                dsl,
                                socioId,
                                correlationId,
                                () -> controles.resolver(
                                        dsl,
                                        socioId,
                                        cribadoId,
                                        resultado,
                                        quien,
                                        reloj.ahora().atOffset(ZoneOffset.UTC)))
                        > 0;
            }));
        } catch (ControlesEnListasRepositorio.TodaviaSinAnotar sinControl) {
            if ("CONFIRMADA".equals(resultado)) {
                frenarSinControl(sistema, correlationId, socioId, cribadoId, quien);
            }
            throw sinControl;
        }
        BITACORA.info("cribado_resuelto {} cribado {} -> {}", eventoId, cribadoId, movio);
        return Boolean.TRUE.equals(movio);
    }

    /**
     * En su propia transaccion: el aviso se rechaza para reintentarlo, y el freno no espera a que alguien lo atienda. La marca
     * se ve en la bandeja de coincidencias de cumplimiento.
     */
    private void frenarSinControl(
            ContextoSesion sistema, UUID correlationId, UUID socioId, UUID cribadoId, UUID quien) {
        Integer marcadas = transaccion.execute(t -> datos.conContexto(
                sistema,
                dsl -> freno.avisando(
                        dsl,
                        socioId,
                        correlationId,
                        () -> controles.marcarPorAclarar(
                                dsl, socioId, cribadoId, quien, reloj.ahora().atOffset(ZoneOffset.UTC)))));
        if (marcadas != null && marcadas > 0) {
            BITACORA.error(
                    "negocio {} frenado por aclarar: cribado {} confirmado y sin control anotado", socioId, cribadoId);
        }
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
