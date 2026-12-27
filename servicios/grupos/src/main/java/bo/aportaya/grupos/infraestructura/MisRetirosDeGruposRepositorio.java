package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.MiRetiroDeGrupo;
import bo.aportaya.grupos.dominio.MiRetiroDeGrupo.Estado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-65 · los retiros de una persona, con el estado de su devolucion. */
@Component
public class MisRetirosDeGruposRepositorio {

    /** Siempre filtrado por la persona: quien se fue ya no es integrante y no puede leer nada mas del grupo. */
    public List<MiRetiroDeGrupo> de(DSLContext dsl, UUID usuarioId, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT s.id, g.id AS grupo_id, g.nombre, s.solicitado_en, s.posicion, s.liquidacion_calculada,
                               g.moneda, g.estado AS estado_del_grupo,
                               (SELECT max(pe.fecha_entrega_prevista) FROM grupos.periodo pe WHERE pe.grupo_id = g.id) AS desde
                          FROM grupos.solicitud_retiro s
                          JOIN grupos.participante p ON p.id = s.participante_id
                          JOIN grupos.grupo g ON g.id = p.grupo_id
                         WHERE p.usuario_id = ? AND s.estado <> 'RECHAZADA'
                           AND (?::uuid IS NULL OR (s.solicitado_en, s.id) <
                                (SELECT u.solicitado_en, u.id FROM grupos.solicitud_retiro u WHERE u.id = ?))
                         ORDER BY s.solicitado_en DESC, s.id DESC LIMIT ?
                        """,
                        usuarioId,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(MisRetirosDeGruposRepositorio::retiro);
    }

    private static MiRetiroDeGrupo retiro(Record f) {
        BigDecimal monto = f.get("liquidacion_calculada", BigDecimal.class);
        boolean aFavor = "ACREEDORA".equals(f.get("posicion", String.class)) && monto.signum() > 0;
        Estado estado = !aFavor
                ? Estado.SIN_DEVOLUCION
                : "FINALIZADO".equals(f.get("estado_del_grupo", String.class))
                        ? Estado.EN_REPARTO
                        : Estado.ESPERA_AL_CIERRE;
        return new MiRetiroDeGrupo(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("nombre", String.class),
                f.get("solicitado_en", OffsetDateTime.class),
                estado,
                aFavor
                        ? Optional.of(Dinero.de(
                                monto,
                                Moneda.valueOf(f.get("moneda", String.class).trim())))
                        : Optional.empty(),
                estado == Estado.ESPERA_AL_CIERRE
                        ? Optional.ofNullable(f.get("desde", LocalDate.class))
                        : Optional.empty());
    }
}
