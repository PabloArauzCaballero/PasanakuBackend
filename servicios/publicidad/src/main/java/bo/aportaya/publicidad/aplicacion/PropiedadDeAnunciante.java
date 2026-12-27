package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.infraestructura.PropiedadRepositorio;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import org.jooq.DSLContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D8-B (Pablo, 2026-12-10): el usuario con rol ANUNCIANTE opera SOLO las campanas, piezas y cuentas de SU anunciante.
 * Anunciante B sobre la campana de A es {@code 403}.
 *
 * <p>La regla, una sola: quien tiene el permiso de backoffice {@value #PERMISO_DE_BACKOFFICE} opera como hasta hoy (los
 * permisos de backoffice no cambian); cualquier otro actor —el usuario anunciante— tiene que ser el
 * {@code anunciante.usuario_dueno_id} del recurso. Falla CERRADO: un recurso que no existe, un anunciante sin duenio y un
 * anunciante de otro se contestan igual (403), para que el 403 no enumere ids ajenos (regla 90.1.3). Es defensa en
 * profundidad ademas del {@code @Permiso} de la ruta: la interfaz no es barrera (regla 95.6.1).
 *
 * <p>Se llama desde el controlador ANTES del caso de uso; el duenio de un anunciante no se reasigna en ninguna operacion,
 * asi que leerlo antes no abre una carrera.
 */
@Service
public class PropiedadDeAnunciante {

    /**
     * Los permisos que identifican a backoffice frente al usuario anunciante. {@code PUBLICIDAD_ADMINISTRAR} opera la
     * publicidad de cualquiera, pero no da de alta anunciantes ni socios.
     */
    public static final String PERMISO_DE_BACKOFFICE = "PUBLICIDAD_ANUNCIANTES";

    public static final String PERMISO_DE_ADMINISTRACION = "PUBLICIDAD_ADMINISTRAR";

    private final Datos datos;
    private final PropiedadRepositorio propiedad;

    public PropiedadDeAnunciante(Datos datos, PropiedadRepositorio propiedad) {
        this.datos = datos;
        this.propiedad = propiedad;
    }

    @Transactional(readOnly = true)
    public void exigirAnunciante(UUID anuncianteId, ContextoSesion ctx, Set<String> permisos) {
        exigir(anuncianteId, ctx, permisos, propiedad::duenoDelAnunciante);
    }

    @Transactional(readOnly = true)
    public void exigirCuenta(UUID cuentaId, ContextoSesion ctx, Set<String> permisos) {
        exigir(cuentaId, ctx, permisos, propiedad::duenoDeLaCuenta);
    }

    @Transactional(readOnly = true)
    public void exigirCampana(UUID campanaId, ContextoSesion ctx, Set<String> permisos) {
        exigir(campanaId, ctx, permisos, propiedad::duenoDeLaCampana);
    }

    @Transactional(readOnly = true)
    public void exigirConjunto(UUID conjuntoId, ContextoSesion ctx, Set<String> permisos) {
        exigir(conjuntoId, ctx, permisos, propiedad::duenoDelConjunto);
    }

    @Transactional(readOnly = true)
    public void exigirPieza(UUID piezaId, ContextoSesion ctx, Set<String> permisos) {
        exigir(piezaId, ctx, permisos, propiedad::duenoDeLaPieza);
    }

    @Transactional(readOnly = true)
    public void exigirImpresion(UUID impresionId, ContextoSesion ctx, Set<String> permisos) {
        exigir(impresionId, ctx, permisos, propiedad::duenoDeLaImpresion);
    }

    @Transactional(readOnly = true)
    public void exigirClic(UUID clicId, ContextoSesion ctx, Set<String> permisos) {
        exigir(clicId, ctx, permisos, propiedad::duenoDelClic);
    }

    /**
     * Operaciones que no pertenecen a ningun anunciante (la entrega de un anuncio elige entre TODAS las campanas): el
     * usuario anunciante no las opera; solo backoffice. Sin recurso del cual deducir un duenio, se deniega.
     */
    public void exigirBackoffice(Set<String> permisos) {
        if (!esBackoffice(permisos)) {
            throw new AccessDeniedException("operacion de backoffice");
        }
    }

    /** Si opera la publicidad de cualquiera, y no solo la suya. */
    public static boolean esBackoffice(Set<String> permisos) {
        return permisos.contains(PERMISO_DE_BACKOFFICE) || permisos.contains(PERMISO_DE_ADMINISTRACION);
    }

    private void exigir(
            UUID recursoId,
            ContextoSesion ctx,
            Set<String> permisos,
            BiFunction<DSLContext, UUID, Optional<UUID>> duenoDelRecurso) {
        if (esBackoffice(permisos)) {
            return;
        }
        // La pregunta «de quien es esto» se hace con el contexto de SISTEMA: impresion_anuncio y clic_anuncio tienen
        // una
        // politica de fila por `usuario_id` (el espectador) que le oculta la fila al anunciante, y sin la fila no hay
        // duenio que comparar (medido con svc_publicidad: AutorizacionNegativaTest.conElRolRealDelServicio). Es una
        // lectura que solo devuelve el duenio, jamas la fila, y se compara contra el actor DE LA PETICION.
        var sistema = ContextoSesion.deSistema(UUID.randomUUID(), ctx.traza());
        Optional<UUID> dueno = datos.conContexto(sistema, dsl -> duenoDelRecurso.apply(dsl, recursoId));
        if (dueno.isEmpty() || !dueno.get().equals(ctx.usuarioId())) {
            throw new AccessDeniedException("el recurso no es de este anunciante");
        }
    }
}
