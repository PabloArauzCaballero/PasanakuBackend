package bo.aportaya.organizador.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que {@code publicidad} necesita de un organizador y antes leia de esta base (H4.S5.M3, regla 98.1.1): si esta
 * HABILITADO (CU-110: un organizador suspendido no compra visibilidad) y quien es su usuario titular (CU-112, R-PUB-05:
 * nadie modera su propia pieza). Nada mas (respuesta minima, regla 96.5.3).
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_PUBLICIDAD} (o el propio backend) lo pide: la ruta lo exige con
 * {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU90-20). La politica de fila de
 * {@code organizador} solo deja ver la fila a su titular: se lee con el rol de sistema, ya autorizado arriba.
 */
@Service
public class ConsultarEstadoDeOrganizador {

    public static final String SERVICIO_PUBLICIDAD = "SERVICIO_PUBLICIDAD";

    private final Datos datos;

    public ConsultarEstadoDeOrganizador(Datos datos) {
        this.datos = datos;
    }

    /** Vacio si el organizador no existe: la ruta responde 404 y quien pregunta deniega. */
    @Transactional(readOnly = true)
    public Optional<Estado> ejecutar(UUID organizadorId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_PUBLICIDAD.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(90, 20), "Esta lectura solo la hace el servicio " + SERVICIO_PUBLICIDAD + ".");
        }
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> dsl.select(
                                DSL.field("id", UUID.class),
                                DSL.field("usuario_id", UUID.class),
                                DSL.field("estado", String.class))
                        .from(DSL.table(DSL.name("organizador", "organizador")))
                        .where(DSL.field("id", UUID.class).eq(organizadorId))
                        .fetchOptional(f -> new Estado(
                                f.get("id", UUID.class),
                                f.get("usuario_id", UUID.class),
                                f.get("estado", String.class)))));
    }

    public record Estado(UUID organizadorId, UUID usuarioId, String estado) {}
}
