package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.dominio.TitularDeBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * R-BIL-46 · nadie decide sobre su propia plata: quien tiene una billetera en la operacion, propia, de su negocio o
 * de un grupo donde participa, no la pide ni la autoriza. Que sean dos personas distintas no alcanza: el beneficiario podia ser una de ellas.
 *
 * <p>Para una billetera personal decide aca, y la base lo repite. Para la de un negocio o un grupo exige que quien
 * llama ya lo haya comprobado con su dueno ({@link InteresEnLaBilletera}): uno que falte se rechaza, no se supone ajeno.
 */
enum SinInteres {
    EN_EL_REVERSO(CodigoError.de(14, 8), CodigoError.de(14, 9)),
    EN_EL_BLOQUEO(CodigoError.de(17, 7), CodigoError.de(17, 8)),
    /** Solo ambientes de prueba: contestar por el banco el retiro de un negocio. */
    AL_SIMULAR_UN_RETIRO(CodigoError.de(11, 27), CodigoError.de(11, 28));

    private final CodigoError tieneInteres;
    private final CodigoError noVerificable;

    SinInteres(CodigoError tieneInteres, CodigoError noVerificable) {
        this.tieneInteres = tieneInteres;
        this.noVerificable = noVerificable;
    }

    void exigir(List<TitularDeBilletera> titulares, Ajenos comprobados, Set<UUID> personas) {
        for (TitularDeBilletera t : titulares) {
            if (t.usuarioId() != null && personas.contains(t.usuarioId())) {
                throw loTiene();
            }
            if (!t.visible() || comprobados.falta(t)) {
                throw noSeSabe();
            }
        }
    }

    boolean esPorTenerParte(ErrorDeNegocio e) {
        return e.codigo().equals(tieneInteres);
    }

    ErrorDeNegocio loTiene() {
        return new ErrorDeNegocio(
                tieneInteres,
                "Esta operacion toca una billetera tuya, de tu negocio o de tu grupo: la decide otra persona.");
    }

    ErrorDeNegocio noSeSabe() {
        return new ErrorDeNegocio(
                noVerificable,
                "No se pudo comprobar de quien es una de las billeteras. No se hizo nada: volve a intentar.");
    }
}
