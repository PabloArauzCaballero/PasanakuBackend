package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

/** El aviso de que un grupo termino, como se guarda para volver a leerlo. Los importes van como cadena decimal. */
final class AvisoDeCierre {

    private static final ObjectMapper JSON = new ObjectMapper();

    private AvisoDeCierre() {}

    static String escribir(GrupoTerminado g) {
        var raiz = JSON.createObjectNode()
                .put("eventoId", g.eventoId().toString())
                .put("correlationId", g.correlationId().toString())
                .put("grupoId", g.grupoId().toString())
                .put("moneda", g.bolsa().moneda().name())
                .put("bolsa", g.bolsa().monto().toPlainString());
        var turnos = raiz.putArray("turnos");
        for (TurnoCobrado t : g.turnos()) {
            turnos.addObject()
                    .put("numero", t.numero())
                    .put("entregaId", t.entregaId().toString())
                    .put("participanteId", t.participanteId().toString())
                    .put("usuarioId", t.usuarioId().toString());
        }
        var retirados = raiz.putArray("retirados");
        for (Retirado r : g.retirados()) {
            var nodo = retirados
                    .addObject()
                    .put("solicitudId", r.solicitudId().toString())
                    .put("participanteId", r.participanteId().toString())
                    .put("usuarioId", r.usuarioId().toString())
                    .put("maximo", r.maximo().monto().toPlainString());
            r.deuda().ifPresent(d -> nodo.put("deuda", d.monto().toPlainString()));
        }
        return raiz.toString();
    }

    static GrupoTerminado leer(String json) {
        try {
            JsonNode n = JSON.readTree(json);
            Moneda moneda = Moneda.valueOf(n.get("moneda").asText());
            var turnos = new ArrayList<TurnoCobrado>();
            n.get("turnos")
                    .forEach(t -> turnos.add(new TurnoCobrado(
                            t.get("numero").asInt(),
                            uuid(t, "entregaId"),
                            uuid(t, "participanteId"),
                            uuid(t, "usuarioId"))));
            var retirados = new ArrayList<Retirado>();
            n.get("retirados")
                    .forEach(r -> retirados.add(new Retirado(
                            uuid(r, "solicitudId"),
                            uuid(r, "participanteId"),
                            uuid(r, "usuarioId"),
                            Dinero.de(r.get("maximo").asText(), moneda),
                            Optional.ofNullable(r.get("deuda")).map(d -> Dinero.de(d.asText(), moneda)))));
            return new GrupoTerminado(
                    uuid(n, "eventoId"),
                    uuid(n, "correlationId"),
                    uuid(n, "grupoId"),
                    Dinero.de(n.get("bolsa").asText(), moneda),
                    turnos,
                    retirados);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("El aviso guardado no se puede leer", ilegible);
        }
    }

    private static UUID uuid(JsonNode n, String campo) {
        return UUID.fromString(n.get(campo).asText());
    }
}
