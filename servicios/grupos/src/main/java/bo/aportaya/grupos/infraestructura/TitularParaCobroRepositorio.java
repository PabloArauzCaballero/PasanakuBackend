package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import bo.aportaya.grupos.dominio.TitularParaCobro;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** De quien es HOY una participacion y si un periodo de su grupo admite el pago: lo que {@code aportes} pregunta para cobrar sola una cuota. */
public final class TitularParaCobroRepositorio {

    private TitularParaCobroRepositorio() {}

    /**
     * Vacio si no existe, si el periodo es de otro grupo o si la persona no firmo o ya no participa. El periodo sigue la regla de
     * {@link ConsultasRepositorio#periodoAdmitePago}: solo el CANCELADO no admite el pago. Ademas, un grupo CANCELADO no se cobra solo
     * aunque su periodo haya quedado abierto; a mano sigue igual.
     */
    public static Optional<TitularParaCobro> de(DSLContext dsl, UUID participanteId, UUID periodoId) {
        return dsl.fetchOptional(
                        """
                        SELECT pa.usuario_id, pe.estado <> 'CANCELADO' AND g.estado <> 'CANCELADO' AS abierto, g.nombre, pe.numero
                          FROM grupos.participante pa
                          JOIN grupos.periodo pe ON pe.grupo_id = pa.grupo_id
                          JOIN grupos.grupo g ON g.id = pa.grupo_id
                         WHERE pa.id = ? AND pe.id = ? AND pa.estado = ANY (?)
                        """,
                        participanteId,
                        periodoId,
                        EstadoDeParticipante.COBRABLES.stream().map(Enum::name).toArray(String[]::new))
                .map(f -> new TitularParaCobro(
                        f.get("usuario_id", UUID.class),
                        f.get("abierto", Boolean.class),
                        f.get("nombre", String.class),
                        f.get("numero", Integer.class)));
    }
}
