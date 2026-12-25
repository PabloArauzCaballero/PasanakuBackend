package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.PaginaDeConversaciones;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaConversacion;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ContenidoDeMensaje;
import bo.aportaya.conversaciones.dominio.chat.ConversacionDelChat;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace;
import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace.SocioVisible;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.EventosDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-151 · Iniciar (o recuperar) la conversacion con un socio, listar las propias y ver una.
 *
 * <p>Orden (regla 98.3.5): primero se verifica al socio en publicidad, FUERA de toda transaccion (no se retiene una
 * conexion mientras otro servicio responde); si publicidad no responde, 503 AP-CU151-03 y nada se escribe (falla
 * cerrado). Despues, una transaccion: {@code INSERT ... ON CONFLICT DO NOTHING} sobre (cliente, socio) y relectura, la
 * fila del participante, el evento {@code conversacion_iniciada} y, si viene de un producto, el mensaje SISTEMA de
 * contexto una sola vez por producto (su idCliente se deriva del par conversacion+producto: el UNIQUE lo garantiza).
 */
@Service
public class CU151IniciarConversacion {

    static final String FILTRO_MIAS = "mias";
    /** Brecha L1-B1: el puerto congelado no da el titulo del producto, asi que el contexto no lo nombra. */
    static final String TEXTO_DE_CONTEXTO = "Consulta sobre un producto del catalogo";

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final SociosDelMarketplace socios;
    private final ConversacionRepositorio conversaciones;
    private final ParticipanteRepositorio participantes;
    private final MensajeRepositorio mensajes;
    private final FeedDeLaConversacion feed;
    private final EventosDelChat eventos;
    private final LimiteDeEnvio limite;
    private final ArmadoDeVistas vistas;

    public CU151IniciarConversacion(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            SociosDelMarketplace socios,
            ConversacionRepositorio conversaciones,
            ParticipanteRepositorio participantes,
            MensajeRepositorio mensajes,
            FeedDeLaConversacion feed,
            EventosDelChat eventos,
            LimiteDeEnvio limite,
            ArmadoDeVistas vistas) {
        this.tx = tx;
        this.acceso = acceso;
        this.socios = socios;
        this.conversaciones = conversaciones;
        this.participantes = participantes;
        this.mensajes = mensajes;
        this.feed = feed;
        this.eventos = eventos;
        this.limite = limite;
        this.vistas = vistas;
    }

    public VistaConversacion iniciar(UUID socioId, UUID publicacionId, ContextoSesion ctx) {
        UUID cliente = ctx.usuarioId();
        if (acceso.esMiembro(socioId, cliente)) {
            throw ErroresDelChat.aSiMismo();
        }
        SocioVisible socio = verificar(socioId, publicacionId);
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            boolean creada =
                    conversaciones.crearSiNoExiste(dsl, cliente, socioId, publicacionId, socio.nombrePublico(), ahora);
            ConversacionDelChat c = conversaciones.delPar(dsl, cliente, socioId).orElseThrow();
            participantes.asegurar(dsl, c.id(), cliente, Lado.CLIENTE, ahora);
            if (creada) {
                eventos.conversacionIniciada(
                        dsl, c.id(), cliente, socioId, publicacionId, TransaccionDelChat.correlacion(ctx));
            }
            if (publicacionId != null) {
                UUID idContexto = UUID.nameUUIDFromBytes(
                        ("contexto:" + c.id() + ":" + publicacionId).getBytes(StandardCharsets.UTF_8));
                // R0 H-3: el contexto es un mensaje mas. Con la conversacion bloqueada no se agrega (ni evento ni
                // fan-out), y cuenta en el limite de envio de la persona: si no, cada producto era un mensaje libre.
                if (mensajes.porAutorYIdCliente(dsl, cliente, idContexto).isEmpty()) {
                    var bajoCandado = conversaciones.bloquear(dsl, c.id()).orElseThrow();
                    if (!bajoCandado.bloqueada()) {
                        limite.exigirMensaje(dsl, cliente, ahora);
                        feed.mensajeNuevo(
                                dsl,
                                new Participacion(bajoCandado, Lado.CLIENTE),
                                cliente,
                                idContexto,
                                new ContenidoDeMensaje("SISTEMA", TEXTO_DE_CONTEXTO, null, null, null, null),
                                Map.of("publicacionId", publicacionId.toString()),
                                ahora,
                                TransaccionDelChat.correlacion(ctx));
                    }
                }
            }
            var p = new Participacion(conversaciones.ver(dsl, c.id()).orElseThrow(), Lado.CLIENTE);
            return vistas.conversacion(dsl, p, cliente, socio.logoUrl(), ahora, creada);
        });
    }

    public PaginaDeConversaciones listarMias(int limite, String cursor, ContextoSesion ctx) {
        Cursor desde = Cursor.leer(cursor, FILTRO_MIAS);
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var filas = conversaciones.delCliente(
                    dsl,
                    ctx.usuarioId(),
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            List<VistaConversacion> elementos = pagina.stream()
                    .map(c -> vistas.conversacion(
                            dsl, new Participacion(c, Lado.CLIENTE), ctx.usuarioId(), null, ahora, false))
                    .toList();
            String proximo = filas.size() > limite ? siguiente(pagina.getLast(), FILTRO_MIAS) : null;
            return new PaginaDeConversaciones(elementos, proximo);
        });
    }

    public VistaConversacion ver(UUID conversacionId, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigir(dsl, ctx.usuarioId(), conversacionId);
            participantes.asegurar(dsl, conversacionId, ctx.usuarioId(), p.lado(), tx.ahora());
            return vistas.conversacion(dsl, p, ctx.usuarioId(), null, tx.ahora(), false);
        });
    }

    static String siguiente(ConversacionDelChat ultima, String filtro) {
        var instante = ultima.ultimoMensajeEn() != null ? ultima.ultimoMensajeEn() : ultima.creadaEn();
        return new Cursor(instante, ultima.id()).emitir(filtro);
    }

    private SocioVisible verificar(UUID socioId, UUID publicacionId) {
        try {
            SocioVisible socio = socios.socioActivo(socioId).orElseThrow(ErroresDelChat::noEncontrado);
            if (publicacionId != null && !socios.publicacionDelSocio(publicacionId, socioId)) {
                throw ErroresDelChat.publicacionDeOtroSocio();
            }
            return socio;
        } catch (DependenciaNoDisponible caida) {
            throw ErroresDelChat.socioNoVerificable();
        }
    }
}
