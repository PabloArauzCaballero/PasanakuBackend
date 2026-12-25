package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.puertos.AdministracionDelGrupo;
import bo.aportaya.garantia.infraestructura.DisolucionRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H1.S2.M3 (BOLA, regla 90.1.3) · el permiso {@code GRUPO_ADMINISTRAR} dice que el rol puede administrar ALGUN grupo; el
 * reemplazo y la disolucion son de UN grupo, y solo lo administra quien {@code grupos} confirma. El rol correcto sobre el
 * grupo ajeno sigue siendo acceso indebido.
 *
 * <p>Un grupo ajeno y un recurso inexistente responden IGUAL (404, {@link NoEsDelGrupo}): no se cuenta si existe (D4).
 * {@code grupos} sin responder es 503 reintentable (falla cerrado, igual que identidad en D26). El backoffice y los
 * trabajos del sistema no son «de un grupo» y no se preguntan. La pregunta a {@code grupos} va FUERA de toda transaccion:
 * la lectura del grupo del recurso es otra, corta y de solo lectura.
 */
@Service
public class AdministradorDelGrupo {

    private static final String ROL_BACKOFFICE = "BACKOFFICE";
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final AdministracionDelGrupo grupos;
    private final GrupoDeLosRecursos recursos;

    public AdministradorDelGrupo(AdministracionDelGrupo grupos, GrupoDeLosRecursos recursos) {
        this.grupos = grupos;
        this.recursos = recursos;
    }

    /** Disolucion: el grupo viene en la ruta. */
    public void exigirDelGrupo(UUID grupoId, int casoDeUso, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        if (!administra(grupoId, casoDeUso)) {
            throw new NoEsDelGrupo(casoDeUso);
        }
    }

    /** Reemplazo: el grupo sale del propio reemplazo. */
    public void exigirDelReemplazo(UUID reemplazoId, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        exigirDeOptional(recursos.grupoDelReemplazo(reemplazoId, ctx), 66);
    }

    /** Propuesta de reemplazo (F1.L2.M01): el grupo sale del propio expediente de incumplimiento. */
    public void exigirDelExpediente(UUID expedienteId, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        exigirDeOptional(recursos.grupoDelExpediente(expedienteId, ctx), 66);
    }

    /** Cierre de disolucion: el grupo sale de la propia disolucion. */
    public void exigirDeLaDisolucion(UUID disolucionId, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        exigirDeOptional(recursos.grupoDeLaDisolucion(disolucionId, ctx), 67);
    }

    private void exigirDeOptional(Optional<UUID> grupo, int casoDeUso) {
        if (grupo.isEmpty() || !administra(grupo.get(), casoDeUso)) {
            throw new NoEsDelGrupo(casoDeUso);
        }
    }

    private boolean administra(UUID grupoId, int casoDeUso) {
        return grupos.administra(grupoId)
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(casoDeUso, 6),
                        "No pudimos confirmar quien administra el grupo en este momento. Intenta de nuevo.",
                        REINTENTAR_EN_SEGUNDOS));
    }

    private static boolean omitida(ContextoSesion ctx) {
        return ctx.esSistema() || ROL_BACKOFFICE.equals(ctx.rol());
    }

    /** AP-CU66-05 / AP-CU67-05 · 404: el grupo no es de quien llama, o el recurso no existe. No se distingue. */
    public static class NoEsDelGrupo extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoEsDelGrupo(int casoDeUso) {
            super(CodigoError.de(casoDeUso, 5), "Ese recurso no existe.");
        }
    }

    /** Lectura corta y de solo lectura del grupo de cada recurso: la pregunta a grupos va despues, sin transaccion. */
    @Service
    public static class GrupoDeLosRecursos {

        private final Datos datos;
        private final GestionRepositorio gestion;
        private final DisolucionRepositorio disoluciones;

        public GrupoDeLosRecursos(Datos datos, GestionRepositorio gestion, DisolucionRepositorio disoluciones) {
            this.datos = datos;
            this.gestion = gestion;
            this.disoluciones = disoluciones;
        }

        @Transactional(readOnly = true)
        public Optional<UUID> grupoDelReemplazo(UUID reemplazoId, ContextoSesion ctx) {
            return datos.conContexto(ctx, dsl -> gestion.grupoDelReemplazo(dsl, reemplazoId));
        }

        /** Como sistema: el expediente es de otra persona. Solo sale el id del grupo, y despues se valida contra grupos. */
        @Transactional(readOnly = true)
        public Optional<UUID> grupoDelExpediente(UUID expedienteId, ContextoSesion ctx) {
            return datos.conContexto(ctx.comoSistema(), dsl -> gestion.grupoDelExpediente(dsl, expedienteId));
        }

        @Transactional(readOnly = true)
        public Optional<UUID> grupoDeLaDisolucion(UUID disolucionId, ContextoSesion ctx) {
            return datos.conContexto(ctx, dsl -> disoluciones.grupoDeLaDisolucion(dsl, disolucionId));
        }
    }
}
