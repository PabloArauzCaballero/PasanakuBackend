package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CU215RepartirAlCierre} (pacto {@code contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json}).
 * Un mensaje mal formado se RECHAZA: perderlo en silencio deja a alguien sin su plata.
 *
 * <p>Va con la misma bandera que el asiento de las entregas ({@code consumo-de-asientos.habilitado}): sin esos asientos no se
 * sabe cuanto salio y no se podria repartir.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ConsumidorDeRepartoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeRepartoKafka.class);

    private final CU215RepartirAlCierre repartos;

    public ConsumidorDeRepartoKafka(CU215RepartirAlCierre repartos) {
        this.repartos = repartos;
    }

    @KafkaListener(
            topics = "aportaya.grupos.reparto_del_cierre",
            groupId = "${spring.application.name}-reparto-del-cierre")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        GrupoTerminado grupo = leer(registro);
        var salida = repartos.procesar(grupo);
        // Identificadores y conteos, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "CU-215 · grupo {}: nuevo={} anotados={} pagados={}",
                grupo.grupoId(),
                salida.nuevo(),
                salida.anotados(),
                salida.pagados());
    }

    static GrupoTerminado leer(ConsumerRecord<String, String> registro) {
        try {
            var sobre = SobreDeEvento.de(registro);
            Moneda moneda = Moneda.valueOf(sobre.texto("moneda"));
            List<TurnoCobrado> turnos = new ArrayList<>();
            for (JsonNode t : exigida(sobre, "turnos")) {
                turnos.add(new TurnoCobrado(
                        Integer.parseInt(texto(t, "numero")),
                        uuid(t, "entregaId"),
                        uuid(t, "participanteId"),
                        uuid(t, "usuarioId")));
            }
            List<Retirado> retirados = new ArrayList<>();
            for (JsonNode r : exigida(sobre, "retirados")) {
                retirados.add(new Retirado(
                        uuid(r, "solicitudId"),
                        uuid(r, "participanteId"),
                        uuid(r, "usuarioId"),
                        Dinero.de(texto(r, "maximo"), moneda),
                        r.hasNonNull("deuda") ? Optional.of(Dinero.de(texto(r, "deuda"), moneda)) : Optional.empty()));
            }
            // Opcional: un grupos anterior no lo manda, y entonces la plata de una entrega devuelta se guarda.
            List<UUID> sinNuevaEntrega = new ArrayList<>();
            if (sobre.trae("sinNuevaEntrega")) {
                for (JsonNode e : sobre.lista("sinNuevaEntrega")) {
                    sinNuevaEntrega.add(UUID.fromString(e.asText()));
                }
            }
            return new GrupoTerminado(
                    sobre.eventoId(),
                    sobre.correlationId(),
                    sobre.uuid("grupoId"),
                    Dinero.de(sobre.texto("bolsa"), moneda),
                    List.copyOf(turnos),
                    List.copyOf(retirados),
                    List.copyOf(sinNuevaEntrega));
        } catch (IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    /** Una lista ausente no es una lista vacia: leerla asi repartiria sin quien se fue. */
    private static List<JsonNode> exigida(SobreDeEvento sobre, String campo) {
        if (!sobre.trae(campo)) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return sobre.lista(campo);
    }

    private static UUID uuid(JsonNode nodo, String campo) {
        return UUID.fromString(texto(nodo, campo));
    }

    private static String texto(JsonNode nodo, String campo) {
        if (!nodo.hasNonNull(campo) || nodo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return nodo.get(campo).asText();
    }
}
