package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Detalle;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Propuesta;
import bo.aportaya.notificaciones.dominio.TextoDePlantilla;
import bo.aportaya.notificaciones.infraestructura.RevisionDePlantillasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-80 · L11 (2026-12-12): plantillas under four-eyes review. Creating or editing a plantilla leaves a PENDIENTE
 * version; ANOTHER operator approves or rejects it. Until approved it never rules (see {@code PlantillaRepositorio}).
 *
 * <p>The texts are business copy, not personal data; still, nothing here is logged.
 */
@Service
public class RevisarPlantillas {

    /** Channels whose templates the provider does not approve: they are born APROBADA before the provider. */
    private static final Set<String> SIN_APROBACION_DEL_PROVEEDOR = Set.of("CORREO", "PUSH", "IN_APP");

    private final Datos datos;
    private final RevisionDePlantillasRepositorio repo;
    private final Reloj reloj;

    public RevisarPlantillas(Datos datos, RevisionDePlantillasRepositorio repo, Reloj reloj) {
        this.datos = datos;
        this.repo = repo;
        this.reloj = reloj;
    }

    public record PlantillaNueva(
            String codigo, String evento, String canal, String descripcion, String categoria, TextoDePlantilla texto) {}

    @Transactional
    public Propuesta proponerPlantilla(PlantillaNueva nueva, UUID clave, ContextoSesion ctx) {
        nueva.texto().validar();
        return datos.conContexto(ctx, dsl -> repo.porClave(dsl, clave).orElseGet(() -> {
            UUID eventoId = repo.eventoPorTipo(dsl, nueva.evento())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(80, 9), "El evento no existe."));
            String estadoAnteElProveedor =
                    SIN_APROBACION_DEL_PROVEEDOR.contains(nueva.canal()) ? "APROBADA" : "BORRADOR";
            UUID plantillaId = repo.insertarPlantilla(
                            dsl,
                            nueva.codigo(),
                            eventoId,
                            nueva.canal(),
                            nueva.descripcion(),
                            nueva.categoria(),
                            estadoAnteElProveedor)
                    .orElseThrow(() ->
                            new ConflictoDeEstado(CodigoError.de(80, 8), "Ya existe una plantilla con ese codigo."));
            return insertar(dsl, plantillaId, nueva.texto(), clave, ctx);
        }));
    }

    @Transactional
    public Propuesta proponerVersion(UUID plantillaId, TextoDePlantilla texto, UUID clave, ContextoSesion ctx) {
        texto.validar();
        return datos.conContexto(ctx, dsl -> repo.porClave(dsl, clave).orElseGet(() -> {
            repo.canalBloqueando(dsl, plantillaId).orElseThrow(PlantillaNoEncontrada::new);
            return insertar(dsl, plantillaId, texto, clave, ctx);
        }));
    }

    @Transactional(readOnly = true)
    public Detalle ver(UUID versionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repo.detalle(dsl, versionId)).orElseThrow(PlantillaNoEncontrada::new);
    }

    @Transactional
    public Detalle aprobar(UUID versionId, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            Detalle antes = pendienteDeOtro(dsl, versionId, ctx);
            if (repo.aprobar(dsl, versionId, ctx.usuarioId(), ahora) == 0) {
                throw yaNoPendiente();
            }
            repo.cerrarAnteriores(dsl, antes.plantillaId(), antes.idioma(), versionId, ahora);
            repo.activarSiEsLaPrimera(dsl, antes.plantillaId(), versionId);
            return repo.detalle(dsl, versionId).orElseThrow(PlantillaNoEncontrada::new);
        });
    }

    @Transactional
    public Detalle rechazar(UUID versionId, String motivo, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            pendienteDeOtro(dsl, versionId, ctx);
            if (repo.rechazar(dsl, versionId, ctx.usuarioId(), motivo.strip(), ahora) == 0) {
                throw yaNoPendiente();
            }
            return repo.detalle(dsl, versionId).orElseThrow(PlantillaNoEncontrada::new);
        });
    }

    /**
     * The reason for a refusal, read first only to answer with the right code. The guarantee is the conditional
     * UPDATE that follows: if the state changes in between, it touches nothing and the answer is AP-CU80-11.
     */
    private Detalle pendienteDeOtro(DSLContext dsl, UUID versionId, ContextoSesion ctx) {
        Detalle d = repo.detalle(dsl, versionId).orElseThrow(PlantillaNoEncontrada::new);
        if (!"PENDIENTE".equals(d.estadoRevision())) {
            throw yaNoPendiente();
        }
        if (ctx.usuarioId().equals(d.propuestaPor())) {
            throw new ConflictoDeEstado(
                    CodigoError.de(80, 10), "Quien propuso la version no puede revisarla: la revisa otro operador.");
        }
        return d;
    }

    private Propuesta insertar(
            DSLContext dsl, UUID plantillaId, TextoDePlantilla texto, UUID clave, ContextoSesion ctx) {
        return repo.insertarVersion(
                        dsl,
                        plantillaId,
                        texto.idioma(),
                        texto.asunto(),
                        texto.cuerpo(),
                        texto.variablesComoJson(),
                        ctx.usuarioId(),
                        clave,
                        ahora())
                // The key was taken between the first read and the INSERT: the other request created it.
                .or(() -> repo.porClave(dsl, clave))
                .orElseThrow(PlantillaNoEncontrada::new);
    }

    private static ConflictoDeEstado yaNoPendiente() {
        return new ConflictoDeEstado(CodigoError.de(80, 11), "La version ya no esta pendiente de revision.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
    }
}
