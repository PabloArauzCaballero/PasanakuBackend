package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-189 · Escribe {@code auditoria.grupo_error_cliente} y {@code auditoria.sesion_error_cliente}. Contar es una sola
 * sentencia: dos errores iguales a la vez suman dos, sin ventana entre leer y escribir (regla 96.3.2).
 */
@Component
public class ErroresDeClienteRepositorio {

    /** Cuantas versiones se recuerdan por grupo; pasado el tope sale la mas vieja. */
    private static final int VERSIONES = 50;

    /**
     * Suma al grupo si ya existe. Un grupo resuelto pasa a REAPARECIO en la misma sentencia, pero solo si lo manda una
     * version que no lo habia mandado: quien todavia no actualizo sigue viendo el error viejo, y eso no es que volvio.
     * Las versiones vistas van en el grupo y no salen del detalle por sesion, que deja de anotar al llenarse y se borra a
     * los 90 dias: de ahi salian reapariciones falsas en los errores mas comunes.
     */
    public Optional<UUID> sumar(DSLContext dsl, String huella, ErrorDeCliente e, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        update auditoria.grupo_error_cliente
                           set veces = veces + ?,
                               ultima_vez_en = greatest(ultima_vez_en, ?::timestamptz),
                               ultima_version = ?,
                               versiones_vistas = case
                                   when vuelve.conocida then vuelve.vistas
                                   when jsonb_array_length(vuelve.vistas) >= ? then vuelve.vistas - 0
                                   else vuelve.vistas end
                                   || case when vuelve.conocida then '[]'::jsonb else to_jsonb(?::text) end,
                               muestra = case when ? = '' then muestra else ? end,
                               version = version + case when vuelve.si then 1 else 0 end,
                               resuelto_en = case when vuelve.si then null else resuelto_en end,
                               estado = case when vuelve.si then 'REAPARECIO' else estado end
                          from (select g.id as de, v.vistas, jsonb_exists(v.vistas, ?) as conocida,
                                       g.estado = 'RESUELTO' and not jsonb_exists(v.vistas, ?) as si
                                  from auditoria.grupo_error_cliente g
                                 cross join lateral (select coalesce(g.versiones_vistas,
                                                            jsonb_build_array(g.ultima_version)) as vistas) v
                                 where g.huella = ? for update of g) vuelve
                         where id = vuelve.de
                        returning id
                        """,
                        e.veces(),
                        ahora,
                        e.version(),
                        VERSIONES,
                        e.version(),
                        e.muestra(),
                        e.muestra(),
                        e.version(),
                        e.version(),
                        huella)
                .map(r -> r.get("id", UUID.class));
    }

    /** Vacio si otra peticion lo creo en el medio: quien llama vuelve a sumar. */
    public Optional<UUID> crear(DSLContext dsl, String huella, ErrorDeCliente e, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        insert into auditoria.grupo_error_cliente
                               (huella, superficie, tipo, codigo, pantalla, muestra, estado, veces, primera_vez_en,
                                ultima_vez_en, ultima_version, versiones_vistas)
                        values (?, ?, ?, ?, ?, ?, 'NUEVO', ?, ?::timestamptz, ?::timestamptz, ?,
                                jsonb_build_array(?::text))
                        on conflict (huella) do nothing
                        returning id
                        """,
                        huella,
                        e.superficie(),
                        e.tipo(),
                        e.codigo().orElse(null),
                        e.pantalla(),
                        e.muestra(),
                        e.veces(),
                        ahora,
                        ahora,
                        e.version(),
                        e.version())
                .map(r -> r.get("id", UUID.class));
    }

    /** Grupos nacidos desde {@code desde}: con esto se frena a quien inventa errores distintos para llenar la tabla. */
    public int gruposNuevosDesde(DSLContext dsl, OffsetDateTime desde, int tope) {
        return dsl.fetchOne(
                        """
                        select count(*)::int as n
                          from (select 1 from auditoria.grupo_error_cliente
                                 where ultima_vez_en >= ?::timestamptz and primera_vez_en >= ?::timestamptz
                                 limit ?) nuevos
                        """,
                        desde,
                        desde,
                        tope)
                .get("n", Integer.class);
    }

    /** Suma a la sesion; una sesion nueva solo entra si el grupo todavia no llego a {@code tope} filas. */
    public void sumarSesion(DSLContext dsl, UUID grupo, ErrorDeCliente e, OffsetDateTime ahora, int tope) {
        dsl.execute(
                """
                insert into auditoria.sesion_error_cliente
                       (grupo_error_cliente_id, sesion_id, version_app, plataforma, correlacion, veces, ultima_vez_en)
                select ?::uuid, ?::uuid, ?, ?, ?, ?, ?::timestamptz
                 where (select count(*) from (select 1 from auditoria.sesion_error_cliente
                                               where grupo_error_cliente_id = ?::uuid limit ?) s) < ?
                    or exists (select 1 from auditoria.sesion_error_cliente
                                where grupo_error_cliente_id = ?::uuid and sesion_id = ?::uuid and version_app = ?)
                on conflict (sesion_id, version_app, grupo_error_cliente_id) do update
                   set veces = sesion_error_cliente.veces + excluded.veces,
                       ultima_vez_en = greatest(sesion_error_cliente.ultima_vez_en, excluded.ultima_vez_en),
                       correlacion = coalesce(excluded.correlacion, sesion_error_cliente.correlacion)
                """,
                grupo,
                e.sesionId(),
                e.version(),
                e.plataforma(),
                e.correlacion().orElse(null),
                (long) e.veces(),
                ahora,
                grupo,
                tope,
                tope,
                grupo,
                e.sesionId(),
                e.version());
    }

    /** Vence el detalle por sesion. De a lotes, para no dejar una transaccion larga sobre una tabla que se escribe. */
    public int olvidarSesiones(DSLContext dsl, OffsetDateTime anterioresA, int lote) {
        return dsl.execute(
                """
                delete from auditoria.sesion_error_cliente
                 where id in (select id from auditoria.sesion_error_cliente
                               where ultima_vez_en < ?::timestamptz order by ultima_vez_en limit ?)
                """,
                anterioresA,
                lote);
    }
}
