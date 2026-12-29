package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.dominio.Freno;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El freno de cumplimiento, para quien mueve la plata del negocio (R-PUB-35, E7): {@code publicidad.socio_frenado} cuando pasa
 * a estar frenado y {@code publicidad.socio_liberado} cuando no le queda ninguna coincidencia confirmada, por el outbox y en la
 * misma transaccion del cambio. Sin el motivo ni a quien se controlo (deber de reserva).
 */
@Component
public class FrenoDelNegocio {

    private final Outbox outbox;

    public FrenoDelNegocio(Outbox outbox) {
        this.outbox = outbox;
    }

    /** Corre el cambio con el negocio tomado, para que dos coincidencias a la vez no avisen con la misma version. */
    public int avisando(DSLContext dsl, UUID socioId, UUID correlacion, IntSupplier cambio) {
        dsl.fetch("SELECT 1 FROM publicidad.socio_comercial WHERE id = ?::uuid FOR NO KEY UPDATE", socioId);
        boolean antes = estado(dsl, socioId).map(Freno::frenado).orElse(false);
        int n = cambio.getAsInt();
        estado(dsl, socioId)
                .filter(ahora -> ahora.frenado() != antes)
                .ifPresent(ahora -> outbox.emitir(
                        dsl,
                        new EventoDominio(
                                ahora.frenado() ? "publicidad.socio_frenado" : "publicidad.socio_liberado",
                                "socio_comercial",
                                socioId,
                                Map.of("socioId", socioId.toString(), "version", ahora.version()),
                                correlacion)));
        return n;
    }

    /** Vacio: ese negocio no existe. */
    public Optional<Freno> estado(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional(
                        """
                        SELECT publicidad.negocio_frenado(s.id) AS frenado,
                               (SELECT count(*) + count(c.liberado_en) FROM publicidad.cribado_de_socio c
                                 WHERE c.socio_comercial_id = s.id AND c.resultado = 'CONFIRMADA')
                               + (SELECT count(*) + count(m.aclarada_en) FROM publicidad.coincidencia_por_aclarar m
                                   WHERE m.socio_comercial_id = s.id) AS version
                          FROM publicidad.socio_comercial s WHERE s.id = ?::uuid
                        """,
                        socioId)
                .map(f -> new Freno(f.get("frenado", Boolean.class), f.get("version", Long.class)));
    }
}
