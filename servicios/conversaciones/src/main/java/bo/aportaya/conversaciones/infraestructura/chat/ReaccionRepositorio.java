package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.REACCION_CHAT;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Las reacciones (CU-154): una por persona y mensaje, por la unicidad de la base (R-CHT-03). */
@Repository
public class ReaccionRepositorio {

    /** Cuantas de cada reaccion tiene un mensaje y si una es de quien pregunta. */
    public record Conteo(String reaccion, int cantidad, boolean mia) {}

    /** Pone o reemplaza la reaccion de la persona. Devuelve la anterior (vacia si no habia). */
    public Optional<String> poner(DSLContext dsl, UUID mensaje, UUID usuario, String reaccion, OffsetDateTime ahora) {
        var anterior = dsl.select(REACCION_CHAT.REACCION)
                .from(REACCION_CHAT)
                .where(REACCION_CHAT.MENSAJE_CHAT_ID.eq(mensaje).and(REACCION_CHAT.USUARIO_ID.eq(usuario)))
                .forUpdate()
                .fetchOptional(REACCION_CHAT.REACCION);
        dsl.insertInto(REACCION_CHAT)
                .set(REACCION_CHAT.ID, UUID.randomUUID())
                .set(REACCION_CHAT.MENSAJE_CHAT_ID, mensaje)
                .set(REACCION_CHAT.USUARIO_ID, usuario)
                .set(REACCION_CHAT.REACCION, reaccion)
                .set(REACCION_CHAT.CREADA_EN, ahora)
                .onConflict(REACCION_CHAT.MENSAJE_CHAT_ID, REACCION_CHAT.USUARIO_ID)
                .doUpdate()
                .set(REACCION_CHAT.REACCION, reaccion)
                .set(REACCION_CHAT.CREADA_EN, ahora)
                .execute();
        return anterior;
    }

    /** Quita la de la persona; {@code false} si no habia (CU-154 3a: sin evento). */
    public boolean quitar(DSLContext dsl, UUID mensaje, UUID usuario) {
        return dsl.deleteFrom(REACCION_CHAT)
                        .where(REACCION_CHAT.MENSAJE_CHAT_ID.eq(mensaje).and(REACCION_CHAT.USUARIO_ID.eq(usuario)))
                        .execute()
                == 1;
    }

    /** Conteos por mensaje, en el orden del contrato. */
    public Map<UUID, List<Conteo>> deMensajes(DSLContext dsl, Collection<UUID> mensajes, UUID usuario) {
        Map<UUID, Map<String, int[]>> acumulado = new LinkedHashMap<>();
        Map<UUID, String> mias = new LinkedHashMap<>();
        if (mensajes.isEmpty()) {
            return Map.of();
        }
        for (var r : dsl.selectFrom(REACCION_CHAT)
                .where(REACCION_CHAT.MENSAJE_CHAT_ID.in(mensajes))
                .fetch()) {
            acumulado.computeIfAbsent(r.getMensajeChatId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(r.getReaccion(), k -> new int[1])[0]++;
            if (r.getUsuarioId().equals(usuario)) {
                mias.put(r.getMensajeChatId(), r.getReaccion());
            }
        }
        Map<UUID, List<Conteo>> salida = new LinkedHashMap<>();
        acumulado.forEach((m, porTipo) -> salida.put(
                m,
                ORDEN.stream()
                        .filter(porTipo::containsKey)
                        .map(t -> new Conteo(t, porTipo.get(t)[0], t.equals(mias.get(m))))
                        .toList()));
        return salida;
    }

    private static final List<String> ORDEN =
            List.of("ME_GUSTA", "ME_ENCANTA", "ME_DIVIERTE", "ME_SORPRENDE", "ME_ENTRISTECE", "GRACIAS");
}
