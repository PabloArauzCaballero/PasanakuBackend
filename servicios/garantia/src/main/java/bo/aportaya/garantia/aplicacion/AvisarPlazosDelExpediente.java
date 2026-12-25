package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.ExpedientesPorAvisarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lo que un expediente tiene que avisar porque paso el TIEMPO y no porque alguien hizo algo: que el plazo del descargo se
 * termina y que quedo firme. Una vez cada cosa por expediente y plazo: la marca lleva la fecha limite y va con el evento en la misma
 * transaccion, asi que un plazo que empieza de nuevo se vuelve a avisar.
 *
 * <p>No decide nada: la situacion la da {@link FirmezaDelExpediente}, la misma que usa CU-27 para sancionar. Un expediente
 * que termino a favor de la persona, o que quedo firme por una apelacion rechazada (ese aviso ya salio), se marca sin emitir.
 */
@Service
public class AvisarPlazosDelExpediente {

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisarPlazosDelExpediente.class);

    static final String MARCA_POR_VENCER = "garantia.descargo_por_vencer.emitido";
    static final String MARCA_FIRME = "garantia.expediente_firme.emitido";
    private static final UUID DESDE_EL_PRINCIPIO = new UUID(0, 0);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final ExpedientesPorAvisarRepositorio porAvisar;
    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration anticipacion;
    private final int tanda;
    private final Consumidos marcas = new Consumidos("garantia");

    public AvisarPlazosDelExpediente(
            Datos datos,
            PlatformTransactionManager transacciones,
            ExpedientesPorAvisarRepositorio porAvisar,
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.incumplimiento.avisos-de-plazo.anticipacion}") Duration anticipacion,
            @Value("${aportaya.incumplimiento.avisos-de-plazo.tanda}") int tanda) {
        if (tanda < 1 || anticipacion.isNegative() || anticipacion.isZero()) {
            throw new IllegalStateException("incumplimiento.avisos-de-plazo: tanda y anticipacion mayores que cero");
        }
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.porAvisar = porAvisar;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.outbox = outbox;
        this.reloj = reloj;
        this.anticipacion = anticipacion;
        this.tanda = tanda;
    }

    public record Avisados(int porVencer, int firmes) {}

    public Avisados correr(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return new Avisados(
                recorrer(ctx, MARCA_POR_VENCER, (dsl, e) -> porVencer(dsl, e, ahora, ctx)),
                recorrer(ctx, MARCA_FIRME, (dsl, e) -> firme(dsl, e, ahora, ctx)));
    }

    private boolean porVencer(DSLContext dsl, Expediente e, OffsetDateTime ahora, ContextoSesion ctx) {
        if (firmeza.de(dsl, e, ahora) != Situacion.EN_PLAZO_DE_DESCARGO) {
            // Ya respondio, se cerro o vencio: no hay nada que recordarle.
            marcar(dsl, e, MARCA_POR_VENCER);
            return false;
        }
        // La fecha es la de la constancia. Sin constancia el plazo no corre: no hay nada que recordar todavia.
        var limite = firmeza.limiteDeDescargo(dsl, e.id()).filter(l -> !l.isAfter(ahora.plus(anticipacion)));
        if (limite.isEmpty() || !marcar(dsl, e, MARCA_POR_VENCER)) {
            return false;
        }
        outbox.emitir(dsl, EventosDelExpediente.porVencer(e, limite.get(), ctx));
        return true;
    }

    private boolean firme(DSLContext dsl, Expediente e, OffsetDateTime ahora, ContextoSesion ctx) {
        Situacion situacion = firmeza.de(dsl, e, ahora);
        if (situacion != Situacion.FIRME && situacion != Situacion.TERMINADO) {
            return false;
        }
        if (!marcar(dsl, e, MARCA_FIRME)
                || situacion == Situacion.TERMINADO
                || firmeza.hechosDe(dsl, e).estadoDeLaApelacion() != null) {
            return false;
        }
        var limite = firmeza.limiteDeApelacion(dsl, e.id())
                .or(() -> firmeza.limiteDeDescargo(dsl, e.id()))
                .orElseThrow(); // firme sin apelacion es siempre un plazo cumplido
        outbox.emitir(dsl, EventosDelExpediente.firme(e, limite, ctx));
        return true;
    }

    private boolean marcar(DSLContext dsl, Expediente e, String marca) {
        return marcas.registrar(dsl, e.id(), porAvisar.marcaDe(dsl, e.id(), marca));
    }

    /** Una transaccion por expediente: uno que falla no deja sin aviso a los demas y se vuelve a intentar a la hora siguiente. */
    private int recorrer(ContextoSesion ctx, String marca, BiPredicate<DSLContext, Expediente> paso) {
        int avisados = 0;
        UUID ultimo = DESDE_EL_PRINCIPIO;
        List<UUID> pagina;
        do {
            UUID desde = ultimo;
            pagina = transaccion.execute(
                    t -> datos.conContexto(ctx, dsl -> porAvisar.sinMarca(dsl, marca, desde, tanda)));
            for (UUID id : pagina) {
                ultimo = id;
                try {
                    boolean aviso = transaccion.execute(t -> datos.conContexto(ctx, dsl -> expedientes
                            .ver(dsl, id)
                            .filter(e -> paso.test(dsl, e))
                            .isPresent()));
                    avisados += aviso ? 1 : 0;
                } catch (RuntimeException fallo) {
                    BITACORA.error("expediente {}: no se pudo revisar su plazo", id, fallo);
                }
            }
        } while (pagina.size() == tanda);
        return avisados;
    }
}
