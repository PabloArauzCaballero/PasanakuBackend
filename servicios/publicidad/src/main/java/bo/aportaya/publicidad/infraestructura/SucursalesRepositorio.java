package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.HorarioDeAtencion;
import bo.aportaya.publicidad.dominio.HorarioDeAtencion.Tramo;
import bo.aportaya.publicidad.dominio.Sucursal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code sucursal_socio} (CU-168, R-PUB-17). El nombre unico por negocio lo decide la base. */
@Component
public class SucursalesRepositorio {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String COLUMNAS =
            """
            SELECT id, socio_comercial_id, nombre, direccion, ciudad, referencia, latitud, longitud, horario::text AS horario,
                   estado
              FROM publicidad.sucursal_socio
            """;

    /** Todas las del negocio, por nombre e id. Sin paginar: el alta no deja pasar de su maximo (CU-168). */
    public List<Sucursal> delSocio(DSLContext dsl, UUID socioId, boolean soloActivas, int tope) {
        return dsl.fetch(
                        COLUMNAS
                                + """
                                 WHERE socio_comercial_id = ?::uuid AND (NOT ? OR estado = 'ACTIVA')
                                 ORDER BY publicidad.normalizar_busqueda(nombre), id LIMIT ?
                                """,
                        socioId,
                        soloActivas,
                        tope)
                .map(SucursalesRepositorio::sucursal);
    }

    public Optional<Sucursal> una(DSLContext dsl, UUID socioId, UUID sucursalId) {
        return Optional.ofNullable(dsl.fetchOne(
                        COLUMNAS + " WHERE id = ?::uuid AND socio_comercial_id = ?::uuid", sucursalId, socioId))
                .map(SucursalesRepositorio::sucursal);
    }

    public Map<UUID, Sucursal> porIds(DSLContext dsl, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return dsl.fetch(COLUMNAS + " WHERE id = ANY (?::uuid[])", (Object) ids.toArray(UUID[]::new)).stream()
                .map(SucursalesRepositorio::sucursal)
                .collect(Collectors.toMap(Sucursal::id, s -> s));
    }

    /** Serializa las altas de un negocio: el tope se cuenta con el candado puesto. Devuelve el estado del negocio. */
    public Optional<String> bloquearSocio(DSLContext dsl, UUID socioId) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid FOR UPDATE", socioId))
                .map(f -> f.get(0, String.class));
    }

    public int cuantas(DSLContext dsl, UUID socioId) {
        return dsl.fetchOne(
                        "SELECT count(*) FROM publicidad.sucursal_socio WHERE socio_comercial_id = ?::uuid", socioId)
                .get(0, Integer.class);
    }

    public void crear(DSLContext dsl, UUID id, UUID socioId, Sucursal.Datos d, String clave, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.sucursal_socio
                    (id, socio_comercial_id, nombre, direccion, ciudad, referencia, latitud, longitud, horario, estado,
                     clave_idempotencia, creada_en, actualizada_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?::jsonb, 'ACTIVA', ?, ?::timestamptz, ?::timestamptz)
                """,
                id,
                socioId,
                d.nombre(),
                d.direccion(),
                d.ciudad(),
                d.referencia(),
                d.latitud(),
                d.longitud(),
                json(d.horario()),
                clave,
                ahora,
                ahora);
    }

    public int editar(DSLContext dsl, UUID socioId, UUID id, Sucursal.Datos d, boolean activa, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.sucursal_socio
                   SET nombre = ?, direccion = ?, ciudad = ?, referencia = ?, latitud = ?, longitud = ?,
                       horario = ?::jsonb, estado = ?, actualizada_en = ?::timestamptz
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid
                """,
                d.nombre(),
                d.direccion(),
                d.ciudad(),
                d.referencia(),
                d.latitud(),
                d.longitud(),
                json(d.horario()),
                activa ? "ACTIVA" : "INACTIVA",
                ahora,
                id,
                socioId);
    }

    private static String json(HorarioDeAtencion horario) {
        try {
            return JSON.writeValueAsString(horario.tramos().stream()
                    .map(t -> Map.of("dia", t.dia(), "abre", t.abre(), "cierra", t.cierra()))
                    .toList());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("horario no serializable", e);
        }
    }

    private static HorarioDeAtencion horario(String json) {
        try {
            return new HorarioDeAtencion(JSON.readValue(json, new TypeReference<List<Tramo>>() {}));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("horario guardado ilegible", e);
        }
    }

    private static Sucursal sucursal(Record f) {
        return new Sucursal(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("nombre", String.class),
                f.get("direccion", String.class),
                f.get("ciudad", String.class),
                f.get("referencia", String.class),
                f.get("latitud", BigDecimal.class),
                f.get("longitud", BigDecimal.class),
                horario(f.get("horario", String.class)),
                "ACTIVA".equals(f.get("estado", String.class)));
    }
}
