package bo.aportaya.publicidad.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * De quien es cada cosa de publicidad (D8-B): el usuario duenio ({@code anunciante.usuario_dueno_id}) del anunciante
 * detras de una cuenta, una campana, un conjunto, una pieza, una impresion o un clic. Solo del esquema propio.
 *
 * <p>Cada consulta devuelve el duenio SOLO si el recurso existe Y su anunciante tiene duenio; vacio en cualquier otro
 * caso: quien decide con esto deniega, para que «no existe» y «es de otro» sean indistinguibles desde afuera
 * (regla 90.1.3, sin enumerar ids). Las consultas son literales completos con parametro: nada concatenado.
 */
@Component
public class PropiedadRepositorio {

    private static final String ANUNCIANTE =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.anunciante a
             WHERE a.id = ?""";

    private static final String CUENTA =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.cuenta_publicitaria c
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
             WHERE c.id = ?""";

    private static final String CAMPANA =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.campana_publicitaria k
              JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
             WHERE k.id = ?""";

    private static final String CONJUNTO =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.conjunto_anuncios j
              JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id
              JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
             WHERE j.id = ?""";

    private static final String PIEZA =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.pieza_creativa p
              JOIN publicidad.anunciante a ON a.id = p.anunciante_id
             WHERE p.id = ?""";

    private static final String IMPRESION =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.impresion_anuncio i
              JOIN publicidad.anuncio n ON n.id = i.anuncio_id
              JOIN publicidad.conjunto_anuncios j ON j.id = n.conjunto_anuncios_id
              JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id
              JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
             WHERE i.id = ?""";

    private static final String CLIC =
            """
            SELECT a.usuario_dueno_id
              FROM publicidad.clic_anuncio x
              JOIN publicidad.impresion_anuncio i ON i.id = x.impresion_id
              JOIN publicidad.anuncio n ON n.id = i.anuncio_id
              JOIN publicidad.conjunto_anuncios j ON j.id = n.conjunto_anuncios_id
              JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id
              JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
             WHERE x.id = ?""";

    public Optional<UUID> duenoDelAnunciante(DSLContext dsl, UUID anuncianteId) {
        return uno(dsl, ANUNCIANTE, anuncianteId);
    }

    public Optional<UUID> duenoDeLaCuenta(DSLContext dsl, UUID id) {
        return uno(dsl, CUENTA, id);
    }

    public Optional<UUID> duenoDeLaCampana(DSLContext dsl, UUID id) {
        return uno(dsl, CAMPANA, id);
    }

    public Optional<UUID> duenoDelConjunto(DSLContext dsl, UUID id) {
        return uno(dsl, CONJUNTO, id);
    }

    public Optional<UUID> duenoDeLaPieza(DSLContext dsl, UUID id) {
        return uno(dsl, PIEZA, id);
    }

    public Optional<UUID> duenoDeLaImpresion(DSLContext dsl, UUID id) {
        return uno(dsl, IMPRESION, id);
    }

    public Optional<UUID> duenoDelClic(DSLContext dsl, UUID id) {
        return uno(dsl, CLIC, id);
    }

    private static Optional<UUID> uno(DSLContext dsl, String sql, UUID id) {
        return dsl.resultQuery(sql, id).fetchOptional(f -> f.get(0, UUID.class));
    }
}
