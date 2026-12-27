package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Actual;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import bo.aportaya.notificaciones.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * E6 · Encender, apagar o cambiar la prioridad de un proveedor de mensajería: una persona lo propone con su motivo, OTRA
 * lo aprueba, y las dos confirman con su segundo factor (NIST SP 800-53 r5, AC-3(2)). Al aprobar se aplica, en la misma
 * transacción; si el proveedor cambió desde que se propuso, no se aplica nada.
 */
@Service
public class GobernarProveedores {

    /** El acto que firma {@code identidad}. Recurso: la huella del pedido al proponer, el cambio al aprobar. */
    public static final String ACTO = "CAMBIAR_PROVEEDOR_DE_MENSAJERIA";

    private final Datos datos;
    private final CambioDeProveedorRepositorio repo;
    private final EvidenciaDeStepUp evidencias;
    private final AdaptadoresConectados adaptadores;
    private final Reloj reloj;

    public GobernarProveedores(
            Datos datos,
            CambioDeProveedorRepositorio repo,
            EvidenciaDeStepUp evidencias,
            AdaptadoresConectados adaptadores,
            Reloj reloj) {
        this.datos = datos;
        this.repo = repo;
        this.evidencias = evidencias;
        this.adaptadores = adaptadores;
        this.reloj = reloj;
    }

    /** {@code prioridad}: solo con {@link Accion#PRIORIDAD}, y obligatoria ahí. */
    public record Pedido(UUID proveedorId, Accion accion, Integer prioridad, String motivo, String evidenciaMfa) {}

    @Transactional
    public Cambio proponer(Pedido pedido, UUID clave, ContextoSesion ctx) {
        if ((pedido.accion() == Accion.PRIORIDAD) != (pedido.prioridad() != null)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(83, 10), "La prioridad va cuando se pide cambiar la prioridad, y solo ahí.");
        }
        return datos.conContexto(ctx, dsl -> {
            // Primero el bloqueo: dos envíos simultáneos con la misma clave se ordenan y el segundo ve al primero.
            Actual p = repo.bloquear(dsl, pedido.proveedorId()).orElseThrow(ProveedorNoEncontrado::new);
            var repetido = repo.porClave(dsl, clave);
            if (repetido.isPresent()) {
                return elMismo(cambio(dsl, repetido.get()), pedido, ctx);
            }
            if (!GobiernoDeProveedor.admite(p, pedido.accion())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(83, 10), "Ese proveedor no se enciende ni se apaga desde el backoffice.");
            }
            if (GobiernoDeProveedor.yaEstaAsi(p, pedido.accion(), pedido.prioridad())) {
                throw new ConflictoDeEstado(
                        CodigoError.de(83, 11), "El proveedor ya está así: no hay nada que cambiar.");
            }
            exigirConexionReal(p, pedido.accion());
            var evidencia = exigir(
                    ctx,
                    pedido.evidenciaMfa(),
                    GobiernoDeProveedor.recursoDelPedido(p.id(), pedido.accion(), pedido.prioridad()));
            OffsetDateTime ahora = ahora();
            UUID id = repo.proponer(
                            dsl,
                            p,
                            pedido.accion(),
                            pedido.prioridad(),
                            pedido.motivo().strip(),
                            ctx.usuarioId(),
                            ahora,
                            clave)
                    .orElseThrow(() -> new ConflictoDeEstado(
                            CodigoError.de(83, 12), "Ese proveedor ya tiene un cambio esperando revisión."));
            consumir(dsl, evidencia, ctx, id, "PROPONER", ahora);
            return cambio(dsl, id);
        });
    }

    @Transactional
    public Cambio aprobar(UUID cambioId, String evidenciaMfa, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            Cambio c = pendienteDeOtro(dsl, cambioId, ctx);
            exigirConexionReal(repo.bloquear(dsl, c.proveedorId()).orElseThrow(ProveedorNoEncontrado::new), c.accion());
            var evidencia = exigir(ctx, evidenciaMfa, cambioId);
            OffsetDateTime ahora = ahora();
            if (repo.resolver(dsl, cambioId, Estado.APLICADO, ctx.usuarioId(), ahora, null) == 0) {
                throw yaResuelto();
            }
            consumir(dsl, evidencia, ctx, cambioId, "APROBAR", ahora);
            if (repo.aplicar(dsl, c) == 0) {
                throw new ConflictoDeEstado(
                        CodigoError.de(83, 15),
                        "El proveedor cambió desde que se propuso esto. Rechazá el pedido y proponé uno nuevo.");
            }
            return cambio(dsl, cambioId);
        });
    }

    /** Rechazar no cambia nada en el envío de mensajes: pide motivo, no segundo factor. */
    @Transactional
    public Cambio rechazar(UUID cambioId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            pendienteDeOtro(dsl, cambioId, ctx);
            if (repo.resolver(dsl, cambioId, Estado.RECHAZADO, ctx.usuarioId(), ahora(), motivo.strip()) == 0) {
                throw yaResuelto();
            }
            return cambio(dsl, cambioId);
        });
    }

    @Transactional(readOnly = true)
    public List<Cambio> ultimos(int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repo.ultimos(dsl, limite));
    }

    /** La clave repetida devuelve lo ya registrado solo si el pedido es el mismo y de la misma persona. */
    private static Cambio elMismo(Cambio c, Pedido pedido, ContextoSesion ctx) {
        boolean igual = c.proveedorId().equals(pedido.proveedorId())
                && c.accion() == pedido.accion()
                && Objects.equals(c.prioridadNueva(), pedido.prioridad())
                && c.motivo().equals(pedido.motivo().strip())
                && c.propuestoPor().equals(ctx.usuarioId());
        if (!igual) {
            throw new ConflictoDeEstado(CodigoError.de(83, 18), "Esa clave ya se usó para otro pedido.");
        }
        return c;
    }

    private void exigirConexionReal(Actual p, Accion accion) {
        if (accion == Accion.ENCENDER && !adaptadores.sePuedeEncender(p.codigo(), p.canales())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(83, 17),
                    "Ese proveedor no tiene una conexión real en este entorno: los mensajes figurarían enviados sin salir.");
        }
    }

    private Cambio cambio(DSLContext dsl, UUID id) {
        return repo.porId(dsl, id).orElseThrow(ProveedorNoEncontrado::new);
    }

    /** Se lee para contestar con el motivo correcto; la garantía es el UPDATE condicional que sigue y el CHECK. */
    private Cambio pendienteDeOtro(DSLContext dsl, UUID id, ContextoSesion ctx) {
        Cambio c = cambio(dsl, id);
        if (c.estado() != Estado.PENDIENTE) {
            throw yaResuelto();
        }
        if (ctx.usuarioId().equals(c.propuestoPor())) {
            throw new ConflictoDeEstado(CodigoError.de(83, 13), "Quien propuso el cambio no puede resolverlo.");
        }
        return c;
    }

    private EvidenciaDeStepUp.Valida exigir(ContextoSesion ctx, String evidencia, UUID recurso) {
        return evidencias
                .validar(ctx.usuarioId(), evidencia, ACTO, recurso)
                .orElseThrow(GobernarProveedores::sinFactor);
    }

    private void consumir(
            DSLContext dsl,
            EvidenciaDeStepUp.Valida e,
            ContextoSesion ctx,
            UUID cambioId,
            String acto,
            OffsetDateTime ahora) {
        if (!repo.consumirEvidencia(dsl, e.jti(), ctx.usuarioId(), cambioId, acto, ahora, e.venceEn())) {
            throw sinFactor();
        }
    }

    private static ErrorDeNegocio sinFactor() {
        return new ErrorDeNegocio(
                CodigoError.de(83, 16),
                "Confirmá con tu segundo factor. Si ya lo usaste o venció, pedí un código nuevo.");
    }

    private static ConflictoDeEstado yaResuelto() {
        return new ConflictoDeEstado(CodigoError.de(83, 14), "Ese cambio ya se resolvió.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
    }
}
