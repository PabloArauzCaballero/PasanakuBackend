package bo.aportaya.garantia.dominio.puertos;

import java.util.UUID;

/**
 * Si un reclamo en curso de una persona impide restringirla por su deuda (H13.S1.M6, regla 91.4).
 *
 * <p>La pregunta la contesta {@code cumplimiento} con un si o un no (pacto {@code garantia-cumplimiento-reclamo-que-frena}):
 * garantia no ve cuales son los reclamos. Un reclamo en revision NO equivale a una sancion firme ni a una deuda ejecutable:
 * restringir mientras el caso no se resuelve es castigar a alguien que esta discutiendo ese cobro.
 *
 * <p><b>Regla del consumidor:</b> todo lo que no sea una respuesta entendible del servicio FRENA. "No se pudo saber
 * si hay un reclamo" jamas se lee como "no hay reclamo", ni
 * tampoco como "lo hay" (condicion 182): se frena diciendo lo que paso, para que quien opera reintente.
 */
public interface EfectoDeReclamos {

    enum Decision {
        /** Cumplimiento dijo que ningun reclamo lo impide. */
        PROCEDE,
        /** Cumplimiento dijo que hay un reclamo que lo impide. */
        FRENA,
        /** No contesto algo entendible: frena igual, pero nadie afirma que haya un reclamo. */
        NO_SE_SUPO
    }

    Decision sobreLaDeudaDe(UUID usuarioId);
}
