package bo.aportaya.publicidad.dominio.anuncios;

import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import java.util.Optional;
import java.util.UUID;

/** Un publico con el nombre que lee la persona y, si se mide, cuanta gente es. */
public record PublicoElegible(
        PublicoDeAnuncio publico, UUID segmentoId, String nombre, Optional<Integer> personasAproximadas) {

    public PublicoElegible(PublicoDeAnuncio publico, UUID segmentoId, String nombre) {
        this(publico, segmentoId, nombre, Optional.empty());
    }

    /**
     * Redondea hacia abajo a dos cifras: 1.287 son 1.200. Es un tamano aproximado, no una promesa.
     *
     * @param desde con menos gente no se dice: describiria a personas, no a un publico
     */
    public PublicoElegible con(int personas, int desde) {
        if (personas < desde) {
            return this;
        }
        int paso = 1;
        while (personas / paso >= 100) {
            paso *= 10;
        }
        return new PublicoElegible(publico, segmentoId, nombre, Optional.of(personas / paso * paso));
    }
}
