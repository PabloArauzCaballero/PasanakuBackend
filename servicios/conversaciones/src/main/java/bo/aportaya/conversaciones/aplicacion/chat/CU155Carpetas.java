package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.PaginaDeConversaciones;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaCarpeta;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.CarpetaDelChat;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.CarpetaRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-155 · la bandeja del socio y sus carpetas. Solo un miembro ACTIVO con rol ADMIN o ATENCION (D14); VENTAS, un
 * extrano o el cliente reciben 404 (el cliente no sabe que existen carpetas). Mover emite CONVERSACION_ACTUALIZADA
 * marcada para el lado del socio ({@code audiencia: SOCIO}): el tiempo real (L2) no se lo reenvia al cliente.
 */
@Service
public class CU155Carpetas {

    static final String SIN_CARPETA = "SIN_CARPETA";

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final CarpetaRepositorio carpetas;
    private final ConversacionRepositorio conversaciones;
    private final FeedDeLaConversacion feed;
    private final ArmadoDeVistas vistas;
    private final int maxCarpetas;

    public CU155Carpetas(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            CarpetaRepositorio carpetas,
            ConversacionRepositorio conversaciones,
            FeedDeLaConversacion feed,
            ArmadoDeVistas vistas,
            @Value("${aportaya.conversaciones.max-carpetas-por-socio}") int maxCarpetas) {
        this.tx = tx;
        this.acceso = acceso;
        this.carpetas = carpetas;
        this.conversaciones = conversaciones;
        this.feed = feed;
        this.vistas = vistas;
        this.maxCarpetas = maxCarpetas;
    }

    public PaginaDeConversaciones bandeja(
            UUID socioId, String carpeta, boolean soloNoLeidas, int limite, String cursor, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        acceso.exigirQueAtiende(actor, socioId);
        boolean sinCarpeta = SIN_CARPETA.equals(carpeta);
        Optional<UUID> enCarpeta = sinCarpeta || carpeta == null ? Optional.empty() : Optional.of(uuid(carpeta));
        String filtro = "bandeja:" + socioId + ":" + carpeta + ":" + soloNoLeidas;
        Cursor desde = Cursor.leer(cursor, filtro);
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var filas = conversaciones.delSocio(
                    dsl,
                    socioId,
                    enCarpeta,
                    sinCarpeta,
                    soloNoLeidas ? actor : null,
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            var elementos = pagina.stream()
                    .map(c -> vistas.conversacion(dsl, new Participacion(c, Lado.SOCIO), actor, null, ahora, false))
                    .toList();
            String proximo =
                    filas.size() > limite ? CU151IniciarConversacion.siguiente(pagina.getLast(), filtro) : null;
            return new PaginaDeConversaciones(elementos, proximo);
        });
    }

    public List<VistaCarpeta> carpetas(UUID socioId, ContextoSesion ctx) {
        acceso.exigirQueAtiende(ctx.usuarioId(), socioId);
        return tx.ejecutar(ctx, dsl -> carpetas.activasConNoLeidas(dsl, socioId, ctx.usuarioId()).stream()
                .map(CU155Carpetas::vista)
                .toList());
    }

    public VistaCarpeta crear(UUID socioId, String nombre, int orden, ContextoSesion ctx) {
        acceso.exigirQueAtiende(ctx.usuarioId(), socioId);
        String limpio = nombreValido(nombre);
        return tx.ejecutar(ctx, dsl -> {
            if (carpetas.activas(dsl, socioId) >= maxCarpetas) {
                throw ErroresDelChat.limiteDeCarpetas();
            }
            UUID id = carpetas.crear(dsl, socioId, limpio, orden, ctx.usuarioId(), tx.ahora())
                    .orElseThrow(ErroresDelChat::carpetaDuplicada);
            return new VistaCarpeta(id, limpio, orden, 0);
        });
    }

    public VistaCarpeta editar(UUID socioId, UUID carpetaId, String nombre, Integer orden, ContextoSesion ctx) {
        acceso.exigirQueAtiende(ctx.usuarioId(), socioId);
        String limpio = nombre == null ? null : nombreValido(nombre);
        return tx.ejecutar(ctx, dsl -> {
            CarpetaDelChat c = carpetas.ver(dsl, socioId, carpetaId).orElseThrow(ErroresDelChat::noEncontrado);
            if (!c.activa()) {
                throw ErroresDelChat.carpetaNoDisponible();
            }
            if (limpio != null && carpetas.nombreOcupado(dsl, socioId, limpio, carpetaId)) {
                throw ErroresDelChat.carpetaDuplicada();
            }
            if (!carpetas.editar(dsl, socioId, carpetaId, limpio, orden)) {
                throw ErroresDelChat.carpetaNoDisponible();
            }
            return carpetas.activasConNoLeidas(dsl, socioId, ctx.usuarioId()).stream()
                    .filter(x -> x.id().equals(carpetaId))
                    .findFirst()
                    .map(CU155Carpetas::vista)
                    .orElseThrow();
        });
    }

    /** Desactiva (o ya lo estaba); sus conversaciones quedan sin carpeta. */
    public void borrar(UUID socioId, UUID carpetaId, ContextoSesion ctx) {
        acceso.exigirQueAtiende(ctx.usuarioId(), socioId);
        tx.ejecutar(ctx, dsl -> {
            carpetas.ver(dsl, socioId, carpetaId).orElseThrow(ErroresDelChat::noEncontrado);
            if (carpetas.desactivar(dsl, socioId, carpetaId)) {
                conversaciones.vaciarCarpeta(dsl, carpetaId);
            }
            return null;
        });
    }

    /** Pone la conversacion en una carpeta activa de SU socio, o la saca ({@code carpetaId} nulo). */
    public void mover(UUID conversacionId, UUID carpetaId, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            if (p.lado() != Lado.SOCIO) {
                throw ErroresDelChat.noEncontrado();
            }
            if (carpetaId != null) {
                carpetas.ver(dsl, p.conversacion().socioId(), carpetaId)
                        .filter(CarpetaDelChat::activa)
                        .orElseThrow(ErroresDelChat::carpetaNoDisponible);
            }
            if (conversaciones.moverACarpeta(dsl, conversacionId, carpetaId)) {
                feed.cambio(
                        dsl,
                        p.conversacion(),
                        "CONVERSACION_ACTUALIZADA",
                        null,
                        Map.of("carpetaId", carpetaId == null ? "" : carpetaId.toString(), "audiencia", "SOCIO"),
                        tx.ahora(),
                        TransaccionDelChat.correlacion(ctx));
            }
            return null;
        });
    }

    private static VistaCarpeta vista(CarpetaDelChat c) {
        return new VistaCarpeta(c.id(), c.nombre(), c.orden(), c.noLeidas());
    }

    private static UUID uuid(String valor) {
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException e) {
            throw new ErroresDelChat.ConsultaInvalida("El filtro de carpeta no es valido.");
        }
    }

    /** R0 H-6: {@code "   "} cumple el {@code minLength} del contrato, pero quedaba guardada como carpeta sin nombre. */
    private static String nombreValido(String nombre) {
        String limpio = nombre.strip();
        if (limpio.isEmpty()) {
            throw new ErroresDelChat.EntradaInvalida("nombre", "El nombre no puede quedar en blanco.");
        }
        return limpio;
    }
}
