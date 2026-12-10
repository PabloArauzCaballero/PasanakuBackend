package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;
import org.jooq.DSLContext;

/**
 * Tope del piloto (D31, Pablo 2026-12-09): como maximo {@code aportaya.piloto.max-grupos-vivos} grupos vivos a la vez
 * en toda la plataforma. Se controla en el servidor, al crear el grupo: el 10.º entra y el 11.º sale como
 * {@code AP-CU20-09 LIMITE_DEL_PILOTO_DE_GRUPOS} (422).
 *
 * <p>«Vivo» es todo grupo que no cerro su ciclo (no FINALIZADO, CANCELADO ni DISUELTO_ANTICIPADAMENTE), igual que el
 * tope por organizador de CU-20; supuesto A1 del plan, a confirmar con Pablo. Un candado global dentro de la
 * transaccion ordena a las altas simultaneas: sin el, dos altas cuentan 9 y pasan las dos.
 *
 * <p>Pausa (H16.S1.M2): con el maximo en {@code 0} no entra ningun grupo nuevo y los existentes, sus cuotas y sus
 * compromisos no se tocan: este control mira el alta y el inicio de un grupo (nada de lo ya en marcha).
 */
final class LimiteDelPilotoDeGrupos {

    static final CodigoError CODIGO = CodigoError.de(20, 9);

    private LimiteDelPilotoDeGrupos() {}

    /**
     * H16.S1.M2 · con el maximo en {@code 0} el piloto esta en pausa: tampoco se INICIA un grupo ya conformado (iniciar
     * genera sus cuotas). Mismo codigo {@code AP-CU20-09}: el cliente ya sabe mostrarlo como «el piloto no admite mas».
     */
    static void exigirNoPausado(int maximo) {
        if (maximo == 0) {
            throw new ErrorDeNegocio(
                    CODIGO,
                    "El piloto esta en pausa: tu grupo conserva su lugar y se inicia cuando se reanude.",
                    Map.of("maximo", 0, "accion", "INICIAR"));
        }
    }

    static void exigirCupo(DSLContext dsl, int maximo) {
        int vivos = Datos.comoSistema(dsl, () -> {
            dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))", "cu20-piloto-grupos");
            return dsl.fetchOne(
                            """
                            SELECT count(*)::int FROM grupos.grupo
                             WHERE estado NOT IN ('FINALIZADO', 'CANCELADO', 'DISUELTO_ANTICIPADAMENTE')
                            """)
                    .get(0, Integer.class);
        });
        if (vivos >= maximo) {
            throw new ErrorDeNegocio(
                    CODIGO,
                    "El piloto esta lleno: no se crean mas grupos hasta que termine alguno. Intenta mas adelante.",
                    Map.of("maximo", maximo));
        }
    }
}
