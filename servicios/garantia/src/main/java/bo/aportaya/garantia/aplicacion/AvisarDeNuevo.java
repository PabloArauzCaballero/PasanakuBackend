package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
 * {@link ConsultarExpediente#sinAviso} y decide una persona.
 */
@Service
public class AvisarDeNuevo {

    private static final Logger LOG = LoggerFactory.getLogger(AvisarDeNuevo.class);
    private static final UUID DESDE_EL_PRINCIPIO = new UUID(0, 0);
    static final String MARCA_DE_APERTURA = "garantia.aviso-de-apertura.de-nuevo";
    static final String MARCA_DE_RECHAZO = "garantia.aviso-de-rechazo.de-nuevo";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final ExpedientesSinConstancia sinConstancia;
    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final FirmezaDelExpediente firmeza;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int diasDeDescargo;
    private final int diasDeApelacion;
    private final Duration espera;
    private final int tanda;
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
        this.diasDeDescargo = diasDeDescargo;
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
        long quedan = transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> sinConstancia.contarVencidos(dsl, diasDeApelacion, ahora())));
        return new Vuelta(avisados, quedan);
    }

    /** Se vuelve a mirar con el candado: entre la lista y esto pudo responder, apelar o llegar la constancia. */
    private boolean avisar(DSLContext dsl, UUID id, ContextoSesion ctx) {
        Expediente e = expedientes.bloquear(dsl, id).orElseThrow();
        Situacion situacion = firmeza.de(dsl, e, ahora());
        EventoDominio evento;
        String marca;
        if (situacion == Situacion.EN_PLAZO_DE_DESCARGO
                && firmeza.limiteDeDescargo(dsl, id).isEmpty()) {
            marca = MARCA_DE_APERTURA;
            evento = EventosDelExpediente.declaradoDeNuevo(e, diasDeDescargo, ctx);
        } else if (situacion == Situacion.EN_PLAZO_DE_APELACION
                && firmeza.limiteDeApelacion(dsl, id).isEmpty()) {
            marca = MARCA_DE_RECHAZO;
            evento = EventosDelExpediente.descargoResuelto(
                    apelaciones.descargoDe(dsl, id).orElseThrow().id(),
                    e,
                    false,
                    expedientes.estadoCorriente(dsl, id),
                    diasDeApelacion,
                    ctx);
        } else {
            return false;
        }
        if (!marcas.registrar(dsl, id, marca)) {
            return false;
        }
        outbox.emitir(dsl, evento);
        return true;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
