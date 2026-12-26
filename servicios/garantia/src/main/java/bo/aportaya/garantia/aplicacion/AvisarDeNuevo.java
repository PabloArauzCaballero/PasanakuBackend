package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.PrimerDiaSinAviso;
import bo.aportaya.garantia.infraestructura.AccesosDePersonas;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Un expediente sin constancia de su aviso no corre plazo ni queda firme (R-GAR-21): si el mensaje se perdio, o el expediente
 * es anterior a la regla, quedaria abierto para siempre y la persona sin enterarse. Se vuelve a publicar el hecho UNA vez por
 * expediente y aviso: la marca y el evento van en la misma transaccion. El plazo corre entero desde la constancia nueva.
 *
 * <p>Los que con la cuenta anterior ya habrian quedado firmes no se vuelven a abrir solos ni se ejecutan: los lista
 * {@link ConsultarExpediente#sinAviso} y decide una persona ({@link #aPedido}).
 */
@Service
public class AvisarDeNuevo {

    private static final Logger LOG = LoggerFactory.getLogger(AvisarDeNuevo.class);
    private static final UUID DESDE_EL_PRINCIPIO = new UUID(0, 0);
    static final String MARCA_DE_APERTURA = "garantia.aviso-de-apertura.de-nuevo";
    static final String MARCA_DE_APELACION = "garantia.aviso-de-apelacion.de-nuevo";
    static final String MARCA_DE_RECHAZO = "garantia.aviso-de-rechazo.de-nuevo";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final ExpedientesSinConstancia sinConstancia;
    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final FirmezaDelExpediente firmeza;
    private final Outbox outbox;
    private final Reloj reloj;
    private final CalendarioHabil calendario;
    private final DiasParaResponder diasParaResponder;
    private final int diasDeApelacion;
    private final Duration espera;
    private final int tanda;
    private final AccesosDePersonas accesos = new AccesosDePersonas();
    private final Consumidos marcas = new Consumidos("garantia");

    public AvisarDeNuevo(
            Datos datos,
            TransactionTemplate transaccion,
            ExpedientesSinConstancia sinConstancia,
            ExpedienteRepositorio expedientes,
            ApelacionRepositorio apelaciones,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            CalendarioHabil calendario,
            @Value("${aportaya.incumplimiento.dias-habiles-de-descargo}") int diasDeDescargo,
            @Value("${aportaya.incumplimiento.dias-habiles-de-apelacion}") int diasDeApelacion,
            @Value("${aportaya.incumplimiento.avisar-de-nuevo.espera}") Duration espera,
            @Value("${aportaya.incumplimiento.avisar-de-nuevo.tanda}") int tanda) {
        if (tanda < 1 || espera.isNegative()) {
            throw new IllegalStateException("incumplimiento.avisar-de-nuevo: tanda desde 1 y espera no negativa");
        }
        this.datos = datos;
        this.transaccion = transaccion;
        this.sinConstancia = sinConstancia;
        this.expedientes = expedientes;
        this.apelaciones = apelaciones;
        this.firmeza = firmeza;
        this.outbox = outbox;
        this.reloj = reloj;
        this.calendario = calendario;
        this.diasParaResponder = new DiasParaResponder(calendario, diasDeDescargo, diasDeApelacion);
        this.diasDeApelacion = diasDeApelacion;
        this.espera = espera;
        this.tanda = tanda;
    }

    public record Vuelta(int avisados, long paraRevisar) {}

    /** Una transaccion por expediente: uno que falla no frena a los demas y lo retoma la vuelta siguiente. */
    public Vuelta correr(ContextoSesion ctx) {
        int avisados = 0;
        UUID ultimo = DESDE_EL_PRINCIPIO;
        List<UUID> pagina;
        do {
            UUID desde = ultimo;
            pagina = transaccion.execute(t -> datos.conContexto(
                    ctx,
                    dsl -> sinConstancia.porAvisarDeNuevo(
                            dsl, diasDeApelacion, ahora(), ahora().minus(espera), desde, tanda)));
            for (UUID id : pagina) {
                ultimo = id;
                try {
                    avisados += transaccion.execute(t -> datos.conContexto(ctx, dsl -> avisar(dsl, id, ctx))) ? 1 : 0;
                } catch (RuntimeException fallo) {
                    LOG.warn(
                            "expediente {}: no se pudo volver a avisar ({})",
                            id,
                            fallo.getClass().getSimpleName());
                }
            }
        } while (pagina.size() == tanda);
        long quedan = transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> sinConstancia.contarParaRevisar(
                        dsl, diasDeApelacion, ahora(), PrimerDiaSinAviso.abiertosAntesDe(ahora(), calendario))));
        return new Vuelta(avisados, quedan);
    }

    /** Se vuelve a mirar con el candado: entre la lista y esto pudo responder, apelar o llegar la constancia. */
    private boolean avisar(DSLContext dsl, UUID id, ContextoSesion ctx) {
        Expediente e = expedientes.bloquear(dsl, id).orElseThrow();
        Pendiente p = pendiente(dsl, e, ctx).orElse(null);
        if (p == null || !marcas.registrar(dsl, id, p.marca())) {
            return false;
        }
        outbox.emitir(dsl, p.evento());
        return true;
    }

    /** Una vez por vuelta de la persona a su cuenta. {@code false}: a ese expediente no le falta ningun aviso. */
    boolean alRecuperarElAcceso(DSLContext dsl, Expediente e, OffsetDateTime recuperadoEn, ContextoSesion ctx) {
        Pendiente p = pendiente(dsl, e, ctx).orElse(null);
        if (p == null || !marcas.registrar(dsl, e.id(), "garantia.acceso-recuperado." + recuperadoEn.toInstant())) {
            return false;
        }
        outbox.emitir(dsl, EventosDelExpediente.porAccesoRecuperado(p.evento(), recuperadoEn));
        return true;
    }

    private record Pendiente(String marca, EventoDominio evento) {}

    /** El aviso que le falta a ese expediente, si le falta alguno. */
    private Optional<Pendiente> pendiente(DSLContext dsl, Expediente e, ContextoSesion ctx) {
        UUID id = e.id();
        // R-GAR-24: sin confirmar que la cuota se debe no se le avisa a nadie, por ningun camino.
        if (AvisosDeMoraRepositorio.sinConfirmar(dsl, id)) {
            return Optional.empty();
        }
        Situacion situacion = firmeza.de(dsl, e, ahora());
        if (situacion == Situacion.EN_PLAZO_DE_DESCARGO
                && firmeza.limiteDeDescargo(dsl, id).isEmpty()) {
            return Optional.of(new Pendiente(
                    MARCA_DE_APERTURA,
                    EventosDelExpediente.declarado(e, diasParaResponder.de(dsl, id, Tipo.DESCARGO_HABILITADO), ctx)));
        }
        if (situacion == Situacion.EN_PLAZO_DE_APELACION
                && firmeza.limiteDeApelacion(dsl, id).isEmpty()) {
            return Optional.of(new Pendiente(
                    MARCA_DE_RECHAZO,
                    EventosDelExpediente.descargoResuelto(
                            apelaciones.descargoDe(dsl, id).orElseThrow().id(),
                            e,
                            false,
                            expedientes.estadoCorriente(dsl, id),
                            diasParaResponder.de(dsl, id, Tipo.DESCARGO_RESUELTO),
                            ctx)));
        }
        if (firmeza.rechazoPorAvisar(dsl, id)) {
            return Optional.of(new Pendiente(
                    MARCA_DE_APELACION,
                    EventosDelExpediente.apelacionResuelta(
                            apelaciones.apelacionDe(dsl, id).orElseThrow().id(),
                            e,
                            false,
                            expedientes.estadoCorriente(dsl, id),
                            ctx)));
        }
        return Optional.empty();
    }

    /**
     * Lo pide una persona de Riesgos para uno de los que no tienen constancia: el plazo corre entero desde la constancia
     * nueva. Una vez por dia y expediente, y queda en el historial quien lo pidio. {@code false}: hoy ya se habia pedido.
     */
    public boolean aPedido(UUID expedienteId, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            Expediente e = expedientes
                    .bloquear(dsl, expedienteId)
                    .orElseThrow(ConsultarExpediente.ExpedienteNoEncontrado::new);
            // Quien pide el aviso no es el imputado: no se fija a si mismo un plazo nuevo.
            if (e.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(25, 5), "No lo puede pedir la persona del expediente.");
            }
            if (accesos.frenado(dsl, expedienteId).isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 15),
                        "El plazo de ese expediente esta frenado: a la persona se le avisa cuando recupere su cuenta.");
            }
            if (AvisosDeMoraRepositorio.sinConfirmar(dsl, expedienteId)) {
                throw new ConflictoDeEstado(
                        CodigoError.de(25, 19),
                        "Todavia no se confirmo que esa cuota se deba: el aviso sale solo cuando se confirme.");
            }
            Pendiente p = pendiente(dsl, e, ctx)
                    .orElseThrow(() ->
                            new ErrorDeNegocio(CodigoError.de(25, 14), "A ese expediente no le falta ningun aviso."));
            if (!marcas.registrar(dsl, expedienteId, "garantia.aviso-a-pedido." + reloj.hoy())) {
                return false;
            }
            String estado = expedientes.estadoCorriente(dsl, expedienteId);
            expedientes.registrarTransicion(
                    dsl,
                    expedienteId,
                    estado,
                    estado,
                    "Se pidio avisar de nuevo a la persona",
                    null,
                    ctx.usuarioId(),
                    false,
                    ahora());
            outbox.emitir(dsl, p.evento());
            return true;
        }));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
