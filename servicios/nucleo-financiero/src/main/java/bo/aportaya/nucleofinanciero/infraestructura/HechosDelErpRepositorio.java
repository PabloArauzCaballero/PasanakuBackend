package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code hecho_contable_recibido}: lo que el ERP aviso, tal como llego (R-CTB-23). Solo se agrega. */
@Component
public class HechosDelErpRepositorio {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Un aviso de que el hecho de ese documento se anulo. */
    public record Anulacion(HechoDelErp.Tipo tipo, UUID origenId, UUID anulacionId, LocalDate fecha) {}

    public record Recibido<T>(T aviso, UUID correlacionId) {}

    /** Un documento con algo sin asentar; {@code recibidoEn} e {@code id} ubican la pagina siguiente. */
    public record EnEspera(OrigenAsiento origen, UUID origenId, OffsetDateTime recibidoEn, UUID id) {}

    /** {@code false} si ese documento ya tenia su hecho. */
    public boolean guardar(DSLContext dsl, HechoDelErp h, UUID eventoId, UUID correlacionId) {
        return dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.hecho_contable_recibido
                            (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, documento_tipo, documento_id,
                             cuenta_gasto_id, centro_costo_id, evento_id, correlacion_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS uuid), CAST(? AS uuid), CAST(? AS uuid), ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                        h.tipo().name(),
                        h.tipo().origen().name(),
                        h.origenId(),
                        h.fecha(),
                        h.total().moneda().name(),
                        JSONB.valueOf(conceptos(h)),
                        h.documentoTipo().orElse(null),
                        h.documentoId().orElse(null),
                        h.cuentaGastoId().orElse(null),
                        h.centroCostoId().orElse(null),
                        eventoId,
                        correlacionId)
                == 1;
    }

    public boolean guardar(DSLContext dsl, Anulacion a, UUID eventoId, UUID correlacionId) {
        return dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.hecho_contable_recibido
                            (hecho, origen_tipo, origen_id, anulacion_id, fecha, evento_id, correlacion_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                        a.tipo().name(),
                        a.tipo().origen().name(),
                        a.origenId(),
                        a.anulacionId(),
                        a.fecha(),
                        eventoId,
                        correlacionId)
                == 1;
    }

    public Optional<Recibido<HechoDelErp>> hecho(DSLContext dsl, OrigenAsiento origen, UUID origenId) {
        return dsl.resultQuery(
                        """
                        SELECT * FROM nucleo_financiero.hecho_contable_recibido
                         WHERE origen_tipo = ? AND origen_id = ? AND anulacion_id IS NULL
                        """,
                        origen.name(),
                        origenId)
                .fetchOptional(f -> new Recibido<>(
                        new HechoDelErp(
                                HechoDelErp.Tipo.valueOf(f.get("hecho", String.class)),
                                origenId,
                                f.get("fecha", LocalDate.class),
                                conceptos(f),
                                Optional.ofNullable(f.get("documento_tipo", String.class)),
                                Optional.ofNullable(f.get("documento_id", UUID.class)),
                                Optional.ofNullable(f.get("cuenta_gasto_id", UUID.class)),
                                Optional.ofNullable(f.get("centro_costo_id", UUID.class))),
                        f.get("correlacion_id", UUID.class)));
    }

    public Optional<Recibido<Anulacion>> anulacion(DSLContext dsl, OrigenAsiento origen, UUID origenId) {
        return dsl.resultQuery(
                        """
                        SELECT * FROM nucleo_financiero.hecho_contable_recibido
                         WHERE origen_tipo = ? AND origen_id = ? AND anulacion_id IS NOT NULL
                        """,
                        origen.name(),
                        origenId)
                .fetchOptional(f -> new Recibido<>(
                        new Anulacion(
                                HechoDelErp.Tipo.valueOf(f.get("hecho", String.class)),
                                origenId,
                                f.get("anulacion_id", UUID.class),
                                f.get("fecha", LocalDate.class)),
                        f.get("correlacion_id", UUID.class)));
    }

    /** En espera es no tener en el libro su asiento, o su contra-asiento si es una anulacion. */
    public List<EnEspera> enEspera(DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDelId, int tope) {
        return dsl.resultQuery(
                        """
                        SELECT h.origen_tipo, h.origen_id, h.recibido_en, h.id
                          FROM nucleo_financiero.hecho_contable_recibido h
                         WHERE (h.recibido_en, h.id) > (CAST(? AS timestamptz), CAST(? AS uuid))
                           AND NOT EXISTS (
                               SELECT 1 FROM nucleo_financiero.asiento_contable a
                                WHERE a.origen_tipo = h.origen_tipo AND a.origen_id = h.origen_id
                                  AND (a.asiento_reversa_id IS NOT NULL) = (h.anulacion_id IS NOT NULL))
                         ORDER BY h.recibido_en, h.id LIMIT ?
                        """,
                        despuesDe,
                        despuesDelId,
                        tope)
                .fetch(f -> new EnEspera(
                        OrigenAsiento.valueOf(f.get("origen_tipo", String.class)),
                        f.get("origen_id", UUID.class),
                        f.get("recibido_en", OffsetDateTime.class),
                        f.get("id", UUID.class)));
    }

    private static String conceptos(HechoDelErp h) {
        var texto = new TreeMap<String, String>();
        h.conceptos().forEach((c, monto) -> texto.put(c, monto.monto().toPlainString()));
        try {
            return JSON.writeValueAsString(texto);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    private static Map<String, Dinero> conceptos(Record fila) {
        Moneda moneda = Moneda.valueOf(fila.get("moneda", String.class));
        var conceptos = new HashMap<String, Dinero>();
        try {
            JSON.readValue(fila.get("conceptos", String.class), new TypeReference<Map<String, String>>() {})
                    .forEach((c, monto) -> conceptos.put(c, Dinero.de(monto, moneda)));
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("Un hecho guardado no se puede leer", ilegible);
        }
        return conceptos;
    }
}
