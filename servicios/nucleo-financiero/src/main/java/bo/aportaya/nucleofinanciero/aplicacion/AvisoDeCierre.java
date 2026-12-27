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
import java.util.stream.Stream;

/** El aviso de que un grupo termino, como se guarda para volver a leerlo. Los importes van como cadena decimal. */
final class AvisoDeCierre {

    private static final ObjectMapper JSON = new ObjectMapper();

    private AvisoDeCierre() {}

    /** El aviso guardado con lo que trae de nuevo otro posterior. Lo que ya se sabia no cambia; sin nada nuevo, es el mismo. */
    static GrupoTerminado juntar(GrupoTerminado guardado, GrupoTerminado otro) {
        var nuevas = otro.sinNuevaEntrega().stream()
                .filter(e -> !guardado.sinNuevaEntrega().contains(e))
                .toList();
        if (nuevas.isEmpty()) {
            return guardado;
        }
        var conocidos =
                guardado.retirados().stream().map(Retirado::solicitudId).toList();
        return new GrupoTerminado(
                guardado.eventoId(),
                guardado.correlationId(),
                guardado.grupoId(),
                guardado.bolsa(),
                guardado.turnos().stream()
                        .filter(t -> !nuevas.contains(t.entregaId()))
                        .toList(),
                Stream.concat(
                                guardado.retirados().stream(),
                                otro.retirados().stream().filter(r -> !conocidos.contains(r.solicitudId())))
                        .toList(),
                Stream.concat(guardado.sinNuevaEntrega().stream(), nuevas.stream())
                        .toList());
    }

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
        var devueltas = raiz.putArray("sinNuevaEntrega");
        g.sinNuevaEntrega().forEach(e -> devueltas.add(e.toString()));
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
            // Los avisos guardados antes de este campo no lo traen.
            var devueltas = new ArrayList<UUID>();
            n.path("sinNuevaEntrega").forEach(e -> devueltas.add(UUID.fromString(e.asText())));
            return new GrupoTerminado(
                    uuid(n, "eventoId"),
                    uuid(n, "correlationId"),
                    uuid(n, "grupoId"),
                    Dinero.de(n.get("bolsa").asText(), moneda),
                    turnos,
                    retirados,
                    devueltas);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("El aviso guardado no se puede leer", ilegible);
        }
    }

    private static UUID uuid(JsonNode n, String campo) {
        return UUID.fromString(n.get(campo).asText());
    }
}
