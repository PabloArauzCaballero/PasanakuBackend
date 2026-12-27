package bo.aportaya.nucleofinanciero.socios.dominio;

import java.util.UUID;

/**
 * Puerto (condicion 188): si una persona es, o fue en los ultimos doce meses, parte de un negocio con cualquier rol. Lo sabe
 * {@code publicidad}. «No se sabe» nunca se confunde con «ajena»: quien llama no la deja firmar.
 */
public interface VinculosDelNegocio {

    Vinculo entre(UUID socioId, UUID usuarioId);

    enum Vinculo {
        AJENA,
        PARTE,
        NO_SE_SABE
    }
}
