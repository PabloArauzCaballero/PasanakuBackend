package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** {@code consultarPersonasParaCribado} de {@code identidad} (contrato 2.16.0). Lo leido no se guarda ni se loguea. */
final class PersonasDeIdentidadPorHttp implements PersonasDeIdentidad {

    private static final String RUTA = "/usuarios/cribado/consulta";

    private final PreguntaDelCribado identidad;
    private final boolean configurada;

    PersonasDeIdentidadPorHttp(PreguntaDelCribado identidad, boolean configurada) {
        this.identidad = identidad;
        this.configurada = configurada;
    }

    @Override
    public boolean configurada() {
        return configurada;
    }

    @Override
    public List<Persona> despuesDe(Optional<UUID> ultimo, int limite) {
        int pedidas = Math.min(limite, PreguntaDelCribado.POR_PEDIDO);
        List<Persona> todas = new ArrayList<>();
        Optional<UUID> desde = ultimo;
        while (todas.size() < limite) {
            int faltan = Math.min(pedidas, limite - todas.size());
            Map<String, Object> cuerpo = new HashMap<>();
            cuerpo.put("limite", faltan);
            desde.ifPresent(u -> cuerpo.put("despuesDe", u));
            var pagina = identidad.pedir(RUTA, cuerpo, "personas", PersonasDeIdentidadPorHttp::leer);
            if (pagina.size() > faltan) {
                throw identidad.fueraDeContrato();
            }
            for (var persona : pagina) {
                // Una pagina desordenada saltearia personas: se dan por no contestadas, no por cribadas.
                if (desde.isPresent() && !vaDespues(persona.usuarioId(), desde.get())) {
                    throw identidad.fueraDeContrato();
                }
                desde = Optional.of(persona.usuarioId());
                todas.add(persona);
            }
            if (pagina.size() < faltan) {
                break;
            }
        }
        return todas;
    }

    @Override
    public List<Persona> de(Collection<UUID> usuarioIds) {
        List<Persona> todas = new ArrayList<>();
        for (var tanda : PreguntaDelCribado.enTandas(List.copyOf(usuarioIds))) {
            var leidas =
                    identidad.pedir(RUTA, Map.of("usuarioIds", tanda), "personas", PersonasDeIdentidadPorHttp::leer);
            if (!new HashSet<>(tanda)
                    .containsAll(leidas.stream().map(Persona::usuarioId).toList())) {
                throw identidad.fueraDeContrato();
            }
            todas.addAll(leidas);
        }
        return todas;
    }

    /** El orden de PostgreSQL para uuid: sin signo. {@code UUID.compareTo} de Java no lo es. */
    private static boolean vaDespues(UUID uno, UUID otro) {
        return uno.toString().compareTo(otro.toString()) > 0;
    }

    private static Persona leer(JsonNode n) {
        String nombre = n.path("nombreCompleto").asText("");
        if (nombre.isBlank()) {
            throw new IllegalArgumentException("sin nombre");
        }
        return new Persona(
                UUID.fromString(n.path("usuarioId").asText()),
                nombre,
                n.hasNonNull("fechaNacimiento")
                        ? Optional.of(LocalDate.parse(n.get("fechaNacimiento").asText()))
                        : Optional.empty());
    }
}
