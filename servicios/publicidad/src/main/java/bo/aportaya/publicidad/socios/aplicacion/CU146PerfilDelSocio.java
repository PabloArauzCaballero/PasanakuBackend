package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio.Cambios;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-146 · Editar el perfil del socio. Cualquier rol del socio lo ve; solo el ADMIN lo edita (403 AP-CU145-03), y solo
 * la lista blanca de {@link Cambios}. Los campos legales ({@link PerfilDelSocio#PROTEGIDOS}) no estan en la entrada: el
 * borde los reconoce ANTES de la validacion generica y responde 422 AP-CU146-01 con el campo ({@code ErroresDeSocios}).
 * R-PUB-12: el estado del socio no se toca desde aca (solo lo activa un expediente aprobado). Brecha L1-B10: no hay
 * columna para {@code categoriaPrincipal}; se muestra derivada de los productos y editarla responde 400 con el campo.
 */
@Service
public class CU146PerfilDelSocio {

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;

    public CU146PerfilDelSocio(TransaccionDeSocios tx, RolesDelSocio roles) {
        this.tx = tx;
        this.roles = roles;
    }

    public PerfilDelSocio ver(UUID socioId, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.PERFIL_VER, "AP-CU145-03");
            return leer(dsl, socioId);
        });
    }

    public PerfilDelSocio editar(UUID socioId, Cambios c, ContextoSesion ctx) {
        if (c.categoriaPrincipal() != null) {
            throw new ErrorDeSocio(
                    400,
                    "AP-VAL-01",
                    "La categoria principal todavia no se puede elegir: se toma de tus productos.",
                    Map.of("campo", "categoriaPrincipal"));
        }
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, false, PermisoDelSocio.PERFIL_EDITAR, "AP-CU145-03");
            int editado = dsl.execute(
                    """
                    UPDATE publicidad.socio_comercial
                       SET logo_url = coalesce(?, logo_url), descripcion = coalesce(?, descripcion),
                           rubro = coalesce(?, rubro), email_contacto = coalesce(?, email_contacto),
                           telefono_contacto = coalesce(?, telefono_contacto)
                     WHERE id = ?::uuid AND estado IN ('POSTULADO', 'ACTIVO')
                    """,
                    c.logoUrl(),
                    c.descripcion(),
                    c.rubro(),
                    c.emailContacto(),
                    c.telefonoContacto(),
                    socioId);
            if (editado != 1) {
                throw ErrorDeSocio.noOperable(); // SUSPENDIDO o DADO_DE_BAJA: el perfil no se edita (R0-641 #3)
            }
            return leer(dsl, socioId);
        });
    }

    private static PerfilDelSocio leer(DSLContext dsl, UUID socioId) {
        var r = Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT s.id, s.razon_social, s.numero_documento, s.matricula_seprec, s.domicilio_legal,
                               s.representante_legal_id IS NOT NULL AS con_representante, s.logo_url, s.descripcion,
                               s.rubro, s.email_contacto, s.telefono_contacto, s.estado,
                               (SELECT c.codigo FROM publicidad.publicacion_comercial p
                                  JOIN publicidad.categoria_comercial c ON c.id = p.categoria_id
                                 WHERE p.socio_comercial_id = s.id AND p.estado <> 'RETIRADA'
                                 GROUP BY c.codigo ORDER BY count(*) DESC, c.codigo LIMIT 1) AS categoria
                          FROM publicidad.socio_comercial s WHERE s.id = ?::uuid
                        """,
                        socioId))
                .orElseThrow(ErrorDeSocio::noEncontrado);
        return new PerfilDelSocio(
                r.get("id", UUID.class),
                r.get("razon_social", String.class),
                r.get("numero_documento", String.class),
                r.get("matricula_seprec", String.class),
                r.get("domicilio_legal", String.class),
                Boolean.TRUE.equals(r.get("con_representante", Boolean.class)),
                r.get("logo_url", String.class),
                r.get("descripcion", String.class),
                r.get("rubro", String.class),
                r.get("categoria", String.class),
                r.get("email_contacto", String.class),
                r.get("telefono_contacto", String.class),
                r.get("estado", String.class));
    }
}
