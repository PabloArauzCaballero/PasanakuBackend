package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.GrupoDeErrores;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-190 · Lee los errores agrupados y cambia su estado con el que vio la persona como precondicion (96.3.2). */
@Component
public class GruposDeErroresRepositorio {

    private static final String COLUMNAS =
            """
            g.id, g.superficie, g.tipo, g.codigo, g.pantalla, g.estado, g.veces, g.ultima_version, g.primera_vez_en,
            g.ultima_vez_en, g.resuelto_en, g.muestra,
            (select count(distinct s.sesion_id) from auditoria.sesion_error_cliente s
              where s.grupo_error_cliente_id = g.id) as sesiones
            """;

    public GrupoDeErrores.Pagina listar(
            DSLContext dsl, Optional<String> estado, Optional<String> superficie, int pagina, int limite) {
        String e = estado.orElse(null);
        String s = superficie.orElse(null);
        List<GrupoDeErrores> items = dsl
                .fetch(
                        "select " + COLUMNAS
                                + """
                                  from auditoria.grupo_error_cliente g
                                 where (?::text is null or g.estado = ?::text)
                                   and (?::text is null or g.superficie = ?::text)
                                 order by g.ultima_vez_en desc, g.id
                                 limit ? offset ?
                                """,
                        e,
                        e,
                        s,
                        s,
                        limite,
                        (long) (pagina - 1) * limite)
                .stream()
                .map(GruposDeErroresRepositorio::aGrupo)
                .toList();
        long total = dsl.fetchOne(
                        """
                        select count(*) as n from auditoria.grupo_error_cliente
                         where (?::text is null or estado = ?::text) and (?::text is null or superficie = ?::text)
                        """,
                        e,
                        e,
                        s,
                        s)
                .get("n", Long.class);
        return new GrupoDeErrores.Pagina(items, total);
    }

    public Optional<GrupoDeErrores.Ficha> ficha(DSLContext dsl, UUID id, int versiones, int trazas) {
        return dsl.fetchOptional("select " + COLUMNAS + " from auditoria.grupo_error_cliente g where g.id = ?", id)
                .map(r -> new GrupoDeErrores.Ficha(
                        aGrupo(r),
                        r.get("muestra", String.class).lines().toList(),
                        dsl
                                .fetch(
                                        """
                                        select version_app, sum(veces)::bigint as veces, count(*) as sesiones,
                                               max(ultima_vez_en) as ultima
                                          from auditoria.sesion_error_cliente
                                         where grupo_error_cliente_id = ?
                                         group by version_app
                                         order by ultima desc, version_app
                                         limit ?
                                        """,
                                        id,
                                        versiones)
                                .stream()
                                .map(v -> new GrupoDeErrores.EnVersion(
                                        v.get("version_app", String.class),
                                        v.get("veces", Long.class),
                                        v.get("sesiones", Long.class),
                                        v.get("ultima", OffsetDateTime.class)))
                                .toList(),
                        dsl.fetch(
                                        """
                                        select correlacion from auditoria.sesion_error_cliente
                                         where grupo_error_cliente_id = ? and correlacion is not null
                                         order by ultima_vez_en desc, id
                                         limit ?
                                        """,
                                        id,
                                        trazas)
                                .getValues("correlacion", String.class)));
    }

    public Optional<String> estado(DSLContext dsl, UUID id) {
        return dsl.fetchOptional("select estado from auditoria.grupo_error_cliente where id = ?", id)
                .map(r -> r.get("estado", String.class));
    }

    /** Falso si el error ya no estaba en {@code desde}: otra persona lo movio, o reaparecio mientras tanto. */
    public boolean cambiarEstado(DSLContext dsl, UUID id, String desde, String hacia, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        update auditoria.grupo_error_cliente
                           set estado = ?, version = version + 1,
                               resuelto_en = case when ? = 'RESUELTO' then ?::timestamptz end
                         where id = ? and estado = ?
                        """,
                        hacia,
                        hacia,
                        ahora,
                        id,
                        desde)
                == 1;
    }

    private static GrupoDeErrores aGrupo(Record r) {
        return new GrupoDeErrores(
                r.get("id", UUID.class),
                r.get("superficie", String.class),
                r.get("tipo", String.class),
                Optional.ofNullable(r.get("codigo", String.class)),
                r.get("pantalla", String.class),
                r.get("estado", String.class),
                r.get("veces", Long.class),
                r.get("sesiones", Long.class),
                r.get("ultima_version", String.class),
                r.get("primera_vez_en", OffsetDateTime.class),
                r.get("ultima_vez_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelto_en", OffsetDateTime.class)));
    }
}
