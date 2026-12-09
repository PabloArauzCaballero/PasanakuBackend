package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.FuenteDeTipoDeCambio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code catalogo.tipo_cambio}, SOLO LECTURA (catalogo compartido; lo carga quien tiene la fuente, con su procedencia).
 * La ultima cotizacion de la fuente configurada con {@code fecha <= hasta}: nunca se escribe ni se completa aca.
 */
@Component
public class TipoDeCambioRepositorio {

    public Optional<TipoDeCambioOficial> ultimo(
            DSLContext dsl, Moneda origen, Moneda destino, LocalDate hasta, String fuente) {
        return dsl.select(
                        DSL.field("tipo_cambio", BigDecimal.class),
                        DSL.field("fecha", LocalDate.class),
                        DSL.field("fuente", String.class))
                .from(DSL.table(DSL.name("catalogo", "tipo_cambio")))
                .where(DSL.field("moneda_origen", String.class).eq(origen.name()))
                .and(DSL.field("moneda_destino", String.class).eq(destino.name()))
                .and(DSL.field("fuente", String.class).eq(fuente))
                .and(DSL.field("fecha", LocalDate.class).le(hasta))
                .orderBy(DSL.field("fecha").desc())
                .limit(1)
                .fetchOptional(f -> new TipoDeCambioOficial(
                        origen,
                        destino,
                        f.get(0, BigDecimal.class),
                        f.get(1, LocalDate.class),
                        f.get(2, String.class)));
    }

    /** Que paso al guardar una cotizacion descargada. */
    public enum Guardado {
        /** Se inserto. */
        NUEVA,
        /** Ya estaba, igual: la segunda corrida del dia no cambia nada. */
        YA_ESTABA,
        /** Ya habia otra para esa fecha y par, distinta (otro valor u otra fuente): no se pisa, se alerta. */
        DIVERGE
    }

    /**
     * Guarda la cotizacion descargada con su URL y la hora de la descarga (D29). Idempotente por la clave natural
     * ({@code uq_tipo_cambio_moneda_destino_fecha_moneda_origen}): el segundo intento no inserta nada. Nunca actualiza:
     * una cotizacion cargada no se corrige (regla 91.1.3).
     */
    public Guardado registrar(DSLContext dsl, TipoDeCambioOficial cotizacion, String url, OffsetDateTime cargadoEn) {
        int insertadas = dsl.execute(
                "insert into catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente,"
                        + " fuente_url, cargado_en) values (gen_random_uuid(), ?, ?, cast(? as date), cast(? as numeric), ?, ?,"
                        + " cast(? as timestamptz))"
                        + " on conflict (moneda_destino, fecha, moneda_origen) do nothing",
                cotizacion.origen().name(),
                cotizacion.destino().name(),
                cotizacion.fecha(),
                cotizacion.tasa(),
                cotizacion.fuente(),
                url,
                cargadoEn);
        if (insertadas == 1) {
            return Guardado.NUEVA;
        }
        var existente = dsl.select(DSL.field("tipo_cambio", BigDecimal.class), DSL.field("fuente", String.class))
                .from(DSL.table(DSL.name("catalogo", "tipo_cambio")))
                .where(DSL.field("moneda_origen", String.class)
                        .eq(cotizacion.origen().name()))
                .and(DSL.field("moneda_destino", String.class)
                        .eq(cotizacion.destino().name()))
                .and(DSL.field("fecha", LocalDate.class).eq(cotizacion.fecha()))
                .fetchOne();
        boolean igual = existente != null
                && existente.value2().equals(cotizacion.fuente())
                && existente.value1().compareTo(cotizacion.tasa()) == 0;
        return igual ? Guardado.YA_ESTABA : Guardado.DIVERGE;
    }

    /** El puerto atado a una transaccion en curso y a la fuente configurada. */
    public FuenteDeTipoDeCambio fuente(DSLContext dsl, String fuente) {
        return (origen, destino, hasta) -> ultimo(dsl, origen, destino, hasta, fuente);
    }
}
