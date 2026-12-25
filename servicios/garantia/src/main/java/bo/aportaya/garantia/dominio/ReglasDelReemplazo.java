package bo.aportaya.garantia.dominio;

import bo.aportaya.garantia.dominio.puertos.CandidatosDelGrupo.Candidato;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;

/** Quien puede intervenir en un reemplazo y quien puede entrar (CU-66, regla 91.4). La base lo repite: R-GAR-40 y R-GAR-41. */
public final class ReglasDelReemplazo {

    private ReglasDelReemplazo() {}

    /** Quien entra es otra persona que quien sale, de ese grupo y al dia. */
    public static void exigirElegible(Candidato c, UUID grupoId, UUID participanteSaliente, UUID usuarioSaliente) {
        if (c.participanteId().equals(participanteSaliente) || c.usuarioId().equals(usuarioSaliente)) {
            throw new ErrorDeNegocio(CodigoError.de(66, 3), "El entrante no puede ser el mismo participante que sale.");
        }
        if (!c.vigente() || !grupoId.equals(c.grupoId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 3), "Quien entra tiene que estar en este grupo y al dia. Elegi a otra persona.");
        }
    }

    /** De quien es el lugar que entra. Nulo en uno de antes de guardarlo: no se puede asegurar que nadie decida lo suyo. */
    public static UUID identificado(UUID titularEntrante) {
        if (titularEntrante == null) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 8),
                    "No se sabe quien es la persona que entra: descartalo y proponelo de nuevo.");
        }
        return titularEntrante;
    }

    /** Ni quien sale ni quien entra deciden sobre su propio reemplazo. */
    public static void exigirAjeno(UUID quien, UUID saliente, UUID entrante) {
        if (quien.equals(saliente) || quien.equals(entrante)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 8),
                    "Esto lo tiene que hacer otra persona: ni quien sale ni quien entra intervienen en su reemplazo.");
        }
    }

    /** Sin saber quien intervino antes (de antes de guardarlo) no se puede asegurar que sea otra persona. */
    public static void exigirOtraPersona(UUID quien, UUID... anteriores) {
        for (UUID anterior : anteriores) {
            if (anterior == null || anterior.equals(quien)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(66, 8),
                        "Esto lo tiene que hacer otra persona, que no haya intervenido antes en este reemplazo.");
            }
        }
    }
}
