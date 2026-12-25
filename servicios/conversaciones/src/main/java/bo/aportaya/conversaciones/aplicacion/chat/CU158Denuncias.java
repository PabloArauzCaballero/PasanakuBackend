package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.Vistas.PaginaDeDenuncias;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaDenuncia;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaDenunciaParaModerar;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.DenunciaDelChat;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.DenunciaRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.EventosDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-158 · Denunciar un mensaje recibido y moderarlo. Denunciar deja la denuncia ABIERTA, el mensaje EN_REVISION (no
 * se purga ni se borra mientras tanto, D16) y el evento {@code mensaje_denunciado} sin el detalle. El moderador (permiso
 * {@code CONVERSACIONES_MODERAR}, en la ruta) ve el mensaje con dos antes y dos despues, sin contacto, y cada lectura
 * deja rastro (regla 90.2.7). PROCEDENTE retira el mensaje y emite MENSAJE_RETIRADO; IMPROCEDENTE lo devuelve a
 * VISIBLE si no queda otra denuncia abierta.
 *
 * <p>Brecha L1-B3: {@code denuncia_mensaje} no tiene columna para el motivo de la resolucion; se exige (contrato) pero
 * no se persiste. Cambio pedido: {@code motivo_resolucion VARCHAR(500)} en el modelo 17.
 */
@Service
public class CU158Denuncias {

    static final int CONTEXTO = 2;

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final MensajeRepositorio mensajes;
    private final DenunciaRepositorio denuncias;
    private final ConversacionRepositorio conversaciones;
    private final FeedDeLaConversacion feed;
    private final EventosDelChat eventos;
    private final RastroDeLecturas rastro;
    private final ArmadoDeVistas vistas;

    public CU158Denuncias(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            MensajeRepositorio mensajes,
            DenunciaRepositorio denuncias,
            ConversacionRepositorio conversaciones,
            FeedDeLaConversacion feed,
            EventosDelChat eventos,
            RastroDeLecturas rastro,
            ArmadoDeVistas vistas) {
        this.tx = tx;
        this.acceso = acceso;
        this.mensajes = mensajes;
        this.denuncias = denuncias;
        this.conversaciones = conversaciones;
        this.feed = feed;
        this.eventos = eventos;
        this.rastro = rastro;
        this.vistas = vistas;
    }

    public VistaDenuncia denunciar(
            UUID conversacionId, UUID mensajeId, String motivo, String detalle, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            var m = mensajes.ver(dsl, conversacionId, mensajeId).orElseThrow(ErroresDelChat::noEncontrado);
            if (m.autorId().equals(actor) && !"SISTEMA".equals(m.tipo())) {
                throw ErroresDelChat.noSeDenunciaElPropio();
            }
            // CU-158: denuncia quien RECIBIO el mensaje. Un miembro del socio no denuncia al colega de su lado (R0
            // H-4).
            if (m.lado() == p.lado() && !"SISTEMA".equals(m.tipo())) {
                throw ErroresDelChat.noSeDenunciaElDeTuLado();
            }
            var ahora = tx.ahora();
            UUID id = denuncias
                    .crear(dsl, mensajeId, actor, motivo, detalle, ahora)
                    .orElseThrow(ErroresDelChat::yaDenunciado);
            mensajes.moderar(dsl, mensajeId, "VISIBLE", "EN_REVISION");
            eventos.mensajeDenunciado(dsl, id, mensajeId, conversacionId, motivo, TransaccionDelChat.correlacion(ctx));
            return vista(denuncias.ver(dsl, id).orElseThrow());
        });
    }

    public PaginaDeDenuncias listar(String estado, int limite, String cursor, String ip, ContextoSesion ctx) {
        if (!List.of("ABIERTA", "PROCEDENTE", "IMPROCEDENTE").contains(estado)) {
            throw new ErroresDelChat.ConsultaInvalida("Ese estado de denuncia no existe.");
        }
        String filtro = "denuncias:" + estado;
        Cursor desde = Cursor.leer(cursor, filtro);
        return tx.ejecutar(ctx, dsl -> {
            var filas = denuncias.pagina(
                    dsl,
                    estado,
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            List<VistaDenunciaParaModerar> elementos = new ArrayList<>();
            for (DenunciaDelChat d : pagina) {
                var m = mensajes.ver(dsl, d.conversacionId(), d.mensajeId()).orElseThrow();
                var alrededor = mensajes.alrededor(dsl, d.conversacionId(), m.secuencia(), CONTEXTO);
                var mensaje =
                        vistas.paraModerar(dsl, ctx.usuarioId(), List.of(m)).getFirst();
                elementos.add(new VistaDenunciaParaModerar(
                        vista(d), d.detalle(), mensaje, vistas.paraModerar(dsl, ctx.usuarioId(), alrededor)));
                rastro.registrar(
                        dsl,
                        ctx.usuarioId(),
                        m.autorId(),
                        "moderacion denuncia " + d.id(),
                        1 + alrededor.size(),
                        ip,
                        tx.ahora());
            }
            String proximo = filas.size() > limite
                    ? new Cursor(pagina.getLast().creadaEn(), pagina.getLast().id()).emitir(filtro)
                    : null;
            return new PaginaDeDenuncias(elementos, proximo);
        });
    }

    public VistaDenuncia resolver(UUID denunciaId, String decision, String motivo, ContextoSesion ctx) {
        if (motivo == null || motivo.isBlank()) {
            throw new ErroresDelChat.ConsultaInvalida("La resolucion exige un motivo.");
        }
        return tx.ejecutar(ctx, dsl -> {
            DenunciaDelChat d = denuncias.ver(dsl, denunciaId).orElseThrow(ErroresDelChat::noEncontrado);
            var conversacion = conversaciones.bloquear(dsl, d.conversacionId()).orElseThrow();
            var ahora = tx.ahora();
            if (!denuncias.resolver(dsl, denunciaId, decision, ctx.usuarioId(), ahora)) {
                throw ErroresDelChat.denunciaYaResuelta();
            }
            if ("PROCEDENTE".equals(decision)) {
                if (mensajes.moderar(dsl, d.mensajeId(), "EN_REVISION", "RETIRADO")
                        || mensajes.moderar(dsl, d.mensajeId(), "VISIBLE", "RETIRADO")) {
                    feed.cambio(
                            dsl,
                            conversacion,
                            "MENSAJE_RETIRADO",
                            d.mensajeId(),
                            Map.of("denunciaId", denunciaId.toString()),
                            ahora,
                            TransaccionDelChat.correlacion(ctx));
                }
            } else if (!denuncias.hayAbiertas(dsl, d.mensajeId())) {
                mensajes.moderar(dsl, d.mensajeId(), "EN_REVISION", "VISIBLE");
            }
            return vista(denuncias.ver(dsl, denunciaId).orElseThrow());
        });
    }

    private static VistaDenuncia vista(DenunciaDelChat d) {
        return new VistaDenuncia(d.id(), d.mensajeId(), d.motivo(), d.estado(), d.creadaEn(), d.resueltaEn());
    }
}
