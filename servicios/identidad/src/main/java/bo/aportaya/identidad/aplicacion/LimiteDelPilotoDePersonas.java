package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;
import org.jooq.DSLContext;

/**
 * Tope del piloto (D31, Pablo 2026-12-09): como maximo {@code aportaya.piloto.max-personas} personas con plaza en la
 * plataforma. Se controla en el servidor, al abrir la cuenta: la 100.ª entra y la 101.ª sale como
 * {@code AP-CU01-14 LIMITE_DEL_PILOTO_DE_PERSONAS} (422), antes de escribir nada.
 *
 * <p>Ocupa plaza toda cuenta de participante que no se dio de baja: {@code ACTIVO} y tambien las que esperan su
 * verificacion. Asi las personas con alta APROBADA nunca superan el tope aunque varias aprueben a la vez (supuesto A2
 * del plan, a confirmar con Pablo). El personal interno no ocupa plaza. Un candado global dentro de la transaccion
 * ordena a las altas simultaneas.
 *
 * <p>Pausa (H16.S1.M2): con el maximo en {@code 0} no se abre ninguna cuenta nueva; las existentes, sus sesiones y
 * sus compromisos no se tocan.
 */
final class LimiteDelPilotoDePersonas {

    static final CodigoError CODIGO = CodigoError.de(1, 14);

    private LimiteDelPilotoDePersonas() {}

    static void exigirPlaza(DSLContext dsl, int maximo) {
        int conPlaza = Datos.comoSistema(dsl, () -> {
            dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))", "cu01-piloto-personas");
            return dsl.fetchOne(
                            """
                            SELECT count(*)::int FROM identidad.usuario u
                             WHERE u.estado IN ('ACTIVO', 'PENDIENTE_VERIFICACION', 'INCOMPLETO_KYC',
                                                'SUSPENDIDO', 'BLOQUEADO_SEGURIDAD')
                               AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno ui WHERE ui.usuario_id = u.id)
                            """)
                    .get(0, Integer.class);
        });
        if (conPlaza >= maximo) {
            throw new ErrorDeNegocio(
                    CODIGO,
                    "El piloto esta lleno: por ahora no se abren cuentas nuevas. Intenta mas adelante.",
                    Map.of("maximo", maximo));
        }
    }
}
