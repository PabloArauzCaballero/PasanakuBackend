package bo.aportaya.organizador.aplicacion;

import bo.aportaya.organizador.dominio.puertos.AdministracionDelGrupo;
import bo.aportaya.organizador.infraestructura.AutomatizacionRepositorio;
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
 * H1.S1.M2 (BOLA, regla 90.1.3) · el permiso {@code ORGANIZADOR} dice que el rol puede operar ALGUN grupo; programar,
 * aprobar o anotar la ejecucion de una tarea es de UN grupo, y solo lo hace quien {@code grupos} confirma que lo administra.
 * El rol correcto sobre el grupo ajeno sigue siendo acceso indebido.
 *
 * <p>Un grupo ajeno y una tarea inexistente responden IGUAL (404, {@link NoEsDelGrupo}): no se cuenta si existe (D4).
 * {@code grupos} sin responder es 503 reintentable (falla cerrado). El backoffice y los trabajos del sistema no son «de un
 * grupo» y no se preguntan. La pregunta a {@code grupos} va FUERA de toda transaccion: la lectura del grupo de la tarea
 * es otra, corta y de solo lectura ({@link GrupoDeLasTareas}).
 */
@Service
public class AdministradorDelGrupo {

    private static final String ROL_BACKOFFICE = "BACKOFFICE";
    private static final int CASO_DE_USO = 96;
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final AdministracionDelGrupo grupos;
    private final GrupoDeLasTareas tareas;

    public AdministradorDelGrupo(AdministracionDelGrupo grupos, GrupoDeLasTareas tareas) {
        this.grupos = grupos;
        this.tareas = tareas;
    }

    /** Programar: el grupo viene en el cuerpo. */
    public void exigirDelGrupo(UUID grupoId, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        if (!administra(grupoId)) {
            throw new NoEsDelGrupo();
        }
    }

    /** Aprobar y anotar ejecucion: el grupo sale de la propia tarea. */
    public void exigirDeLaTarea(UUID tareaId, ContextoSesion ctx) {
        if (omitida(ctx)) {
            return;
        }
        Optional<UUID> grupo = tareas.grupoDe(tareaId, ctx);
        if (grupo.isEmpty() || !administra(grupo.get())) {
            throw new NoEsDelGrupo();
        }
    }

    private boolean administra(UUID grupoId) {
        return grupos.administra(grupoId)
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(CASO_DE_USO, 8),
                        "No pudimos confirmar quien administra el grupo en este momento. Intenta de nuevo.",
                        REINTENTAR_EN_SEGUNDOS));
    }

    private static boolean omitida(ContextoSesion ctx) {
        return ctx.esSistema() || ROL_BACKOFFICE.equals(ctx.rol());
    }

    /** AP-CU96-07 · 404: el grupo no es de quien llama, o la tarea no existe. No se distingue. */
    public static class NoEsDelGrupo extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoEsDelGrupo() {
            super(CodigoError.de(CASO_DE_USO, 7), "Ese recurso no existe.");
        }
    }

    /** Lectura corta y de solo lectura del grupo de cada tarea: la pregunta a grupos va despues, sin transaccion. */
    @Service
    public static class GrupoDeLasTareas {

        private final Datos datos;
        private final AutomatizacionRepositorio automatizaciones;

        public GrupoDeLasTareas(Datos datos, AutomatizacionRepositorio automatizaciones) {
            this.datos = datos;
            this.automatizaciones = automatizaciones;
        }

        @Transactional(readOnly = true)
        public Optional<UUID> grupoDe(UUID tareaId, ContextoSesion ctx) {
            return datos.conContexto(ctx, dsl -> automatizaciones.grupoDeLaTarea(dsl, tareaId));
        }
    }
}
