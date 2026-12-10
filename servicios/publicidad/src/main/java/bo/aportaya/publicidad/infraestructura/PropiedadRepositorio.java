package bo.aportaya.publicidad.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * De quien es cada cosa de publicidad (D8-B): el usuario duenio ({@code anunciante.usuario_dueno_id}) del anunciante detras de
 * una cuenta, una campana, un conjunto, una pieza, una impresion o un clic. Solo del esquema propio.
 *
 * <p>Cada consulta devuelve el duenio SOLO si el recurso existe Y su anunciante tiene duenio; vacio en cualquier otro caso
 * (recurso inexistente, anunciante sin duenio): quien decide con esto deniega, para que «no existe» y «es de otro» sean
 * indistinguibles desde afuera (regla 90.1.3, sin enumerar ids).
 */
@Component
public class PropiedadRepositorio {

    private static final String DE_LA_CUENTA =
            "FROM publicidad.cuenta_publicitaria c " + "JOIN publicidad.anunciante a ON a.id = c.anunciante_id ";
    private static final String DE_LA_CAMPANA = "FROM publicidad.campana_publicitaria k "
            + "JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id "
            + "JOIN publicidad.anunciante a ON a.id = c.anunciante_id ";
    private static final String DEL_CONJUNTO = "FROM publicidad.conjunto_anuncios j "
            + "JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id "
            + "JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id "
            + "JOIN publicidad.anunciante a ON a.id = c.anunciante_id ";
    private static final String DE_LA_IMPRESION = "FROM publicidad.impresion_anuncio i "
            + "JOIN publicidad.anuncio n ON n.id = i.anuncio_id "
            + "JOIN publicidad.conjunto_anuncios j ON j.id = n.conjunto_anuncios_id "
            + "JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id "
            + "JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id "
            + "JOIN publicidad.anunciante a ON a.id = c.anunciante_id ";

    public Optional<UUID> duenoDelAnunciante(DSLContext dsl, UUID anuncianteId) {
        return uno(dsl, "SELECT a.usuario_dueno_id FROM publicidad.anunciante a WHERE a.id = ?", anuncianteId);
    }

    public Optional<UUID> duenoDeLaCuenta(DSLContext dsl, UUID cuentaId) {
        return uno(dsl, "SELECT a.usuario_dueno_id " + DE_LA_CUENTA + "WHERE c.id = ?", cuentaId);
    }

    public Optional<UUID> duenoDeLaCampana(DSLContext dsl, UUID campanaId) {
        return uno(dsl, "SELECT a.usuario_dueno_id " + DE_LA_CAMPANA + "WHERE k.id = ?", campanaId);
    }

    public Optional<UUID> duenoDelConjunto(DSLContext dsl, UUID conjuntoId) {
        return uno(dsl, "SELECT a.usuario_dueno_id " + DEL_CONJUNTO + "WHERE j.id = ?", conjuntoId);
    }

    public Optional<UUID> duenoDeLaPieza(DSLContext dsl, UUID piezaId) {
        return uno(
                dsl,
                "SELECT a.usuario_dueno_id FROM publicidad.pieza_creativa p "
                        + "JOIN publicidad.anunciante a ON a.id = p.anunciante_id WHERE p.id = ?",
                piezaId);
    }

    public Optional<UUID> duenoDeLaImpresion(DSLContext dsl, UUID impresionId) {
        return uno(dsl, "SELECT a.usuario_dueno_id " + DE_LA_IMPRESION + "WHERE i.id = ?", impresionId);
    }

    public Optional<UUID> duenoDelClic(DSLContext dsl, UUID clicId) {
        return uno(
                dsl,
                "SELECT a.usuario_dueno_id FROM publicidad.clic_anuncio x "
                        + "JOIN publicidad.impresion_anuncio i ON i.id = x.impresion_id "
                        + "JOIN publicidad.anuncio n ON n.id = i.anuncio_id "
                        + "JOIN publicidad.conjunto_anuncios j ON j.id = n.conjunto_anuncios_id "
                        + "JOIN publicidad.campana_publicitaria k ON k.id = j.campana_publicitaria_id "
                        + "JOIN publicidad.cuenta_publicitaria c ON c.id = k.cuenta_publicitaria_id "
                        + "JOIN publicidad.anunciante a ON a.id = c.anunciante_id WHERE x.id = ?",
                clicId);
    }

    private static Optional<UUID> uno(DSLContext dsl, String sql, UUID id) {
        return dsl.resultQuery(sql, id).fetchOptional(f -> f.get(0, UUID.class));
    }
}
