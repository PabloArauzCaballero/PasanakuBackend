package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.puertos.SegundoFactorDeAnulacion;
import bo.aportaya.garantia.infraestructura.AnulacionRepositorio;
import bo.aportaya.garantia.infraestructura.AnulacionRepositorio.Propuesta;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-25 · anular a mano un expediente, con dos personas (R-GAR-32): una propone con motivo y otra confirma. Proponer no
 * cambia el estado ni publica nada. Confirmar cierra a favor de la persona en una sola transaccion: ANULADO_POR_ERROR,
 * restriccion levantada y {@code garantia.atraso_desestimado}, igual que un descargo aceptado.
 *
 * <p>Confirmar exige ademas el segundo factor de quien confirma, atado a ese expediente y su importe; proponer y
 * rechazar no.
 *
 * <p>Todo corre con el candado del expediente, el mismo de resolver, apelar y restringir. No se anula lo que ya termino
 * ni (supuesto a confirmar por el dueno) aquello por lo que ya se movio dinero.
 */
@Service
public class AnulacionDeExpedientes {

    public enum Impedimento {
        ES_TU_EXPEDIENTE,
        EXPEDIENTE_TERMINADO,
        DINERO_YA_MOVIDO
    }

    public record Vigente(UUID propuestaId, String motivo, OffsetDateTime propuestaEn, boolean esMia) {}

    /** {@code impedimento} y {@code propuesta} van en {@code null} cuando no hay. */
    public record Estado(UUID expedienteId, boolean anulado, Impedimento impedimento, Vigente propuesta) {}

    public record Item(
            UUID expedienteId,
            String codigoExpediente,
            String tipo,
            String severidad,
            Dinero montoInvolucrado,
            String motivo,
            OffsetDateTime propuestaEn,
            boolean esMia) {}

    public record Pagina(List<Item> items, long total) {}

    private static final String TIPO_DE_DATO = "HISTORIAL_PAGOS";

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final Reloj reloj;
    private final ResueltoAFavor aFavor;
    private final SegundoFactorDeAnulacion segundoFactor;
    private final AnulacionRepositorio anulaciones = new AnulacionRepositorio();
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();

    public AnulacionDeExpedientes(
            Datos datos,
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            SegundoFactorDeAnulacion segundoFactor) {
        this.segundoFactor = segundoFactor;
        this.datos = datos;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.reloj = reloj;
        this.aFavor = new ResueltoAFavor(outbox);
    }

    /** Con rastro a nombre de la persona (D9): el motivo habla de ella. */
    @Transactional
    public Estado consultar(UUID expedienteId, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            var e = expedientes.ver(dsl, expedienteId).orElseThrow(ConsultarExpediente.ExpedienteNoEncontrado::new);
            RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    e.usuarioId(),
                    TIPO_DE_DATO,
                    "CU-25: anulacion de un expediente (INCUMPLIMIENTO_RESOLVER)",
                    ipOrigen,
                    ahora);
            return Datos.comoSistema(dsl, () -> estado(dsl, e, ctx, ahora));
        });
    }

    @Transactional
    public Pagina pendientes(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            var leidas = anulaciones.pendientes(dsl, ctx.usuarioId(), limite, (pagina - 1) * limite);
            leidas.stream()
                    .map(p -> p.usuarioId())
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            TIPO_DE_DATO,
                            "CU-25: cola de anulaciones propuestas (INCUMPLIMIENTO_RESOLVER)",
                            ipOrigen,
                            ahora));
            var items = leidas.stream()
                    .map(p -> new Item(
                            p.expedienteId(),
                            p.codigoExpediente(),
                            p.tipo(),
                            p.severidad(),
                            p.montoInvolucrado(),
                            p.motivo(),
                            p.propuestaEn(),
                            p.propuestaPor().equals(ctx.usuarioId())))
                    .toList();
            return new Pagina(items, anulaciones.contarPendientes(dsl, ctx.usuarioId()));
        });
    }

    /** Repetir el mismo pedido de la misma persona devuelve el que hay. */
    @Transactional
    public Estado proponer(UUID expedienteId, String motivo, ContextoSesion ctx) {
        String texto = motivo.strip();
        return conElExpediente(expedienteId, ctx, (dsl, e, ahora) -> {
            var previa = anulaciones.pendienteDe(dsl, e.id());
            if (previa.isPresent()) {
                var p = previa.get();
                if (!p.propuestaPor().equals(ctx.usuarioId()) || !p.motivo().equals(texto)) {
                    throw new ConflictoDeEstado(
                            CodigoError.de(25, 27), "Ese expediente ya tiene una anulacion propuesta sin decidir.");
                }
                return;
            }
            exigirAnulable(dsl, e, ahora);
            anulaciones.proponer(dsl, e.id(), texto, ctx.usuarioId(), ahora);
        });
    }

    /** Otra persona confirma lo que vio ({@code propuestaId}). Repetirlo no hace nada mas. */
    @Transactional
    public Estado confirmar(UUID expedienteId, UUID propuestaId, String evidenciaMfa, ContextoSesion ctx) {
        return conElExpediente(expedienteId, ctx, (dsl, e, ahora) -> {
            var p = propuesta(dsl, e, propuestaId);
            if (yaDecidida(p, "CONFIRMADA", ctx)) {
                return;
            }
            if (p.propuestaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 25), "La anulacion la confirma una persona distinta de quien la propuso.");
            }
            exigirAnulable(dsl, e, ahora);
            if (!segundoFactor.confirma(evidenciaMfa, ctx.usuarioId(), e.id(), e.montoInvolucrado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 28), "Confirma la anulacion con tu segundo factor y vuelve a intentar.");
            }
            anulaciones.decidir(dsl, p, true, ctx.usuarioId(), ahora);
            reemplazos.anularAMano(
                    dsl, e, expedientes.estadoCorriente(dsl, e.id()), p.motivo(), ctx.usuarioId(), ahora);
            anulaciones.revocarSanciones(dsl, e.id());
            aFavor.aplicar(dsl, e, ResueltoAFavor.Origen.ANULACION, ctx, ahora);
        });
    }

    /** Descartar la propuesta lo hace una sola persona, tambien quien la propuso. */
    @Transactional
    public Estado rechazar(UUID expedienteId, UUID propuestaId, ContextoSesion ctx) {
        return conElExpediente(expedienteId, ctx, (dsl, e, ahora) -> {
            var p = propuesta(dsl, e, propuestaId);
            if (!yaDecidida(p, "RECHAZADA", ctx)) {
                anulaciones.decidir(dsl, p, false, ctx.usuarioId(), ahora);
            }
        });
    }

    private interface Paso {
        void hacer(DSLContext dsl, Expediente e, OffsetDateTime ahora);
    }

    /**
     * Candado, y la persona del expediente fuera. Despues escribe el servicio como sistema: quien opera ya paso su
     * permiso, y la cobertura y la deuda no pueden quedar ocultas por una politica de fila.
     */
    private Estado conElExpediente(UUID expedienteId, ContextoSesion ctx, Paso paso) {
        return datos.conContexto(ctx, dsl -> {
            var e = expedientes
                    .bloquear(dsl, expedienteId)
                    .orElseThrow(ConsultarExpediente.ExpedienteNoEncontrado::new);
            if (e.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 24), "La persona del expediente no decide sobre su anulacion.");
            }
            // Con el candado tomado: la hora es la de la decision.
            OffsetDateTime ahora = ahora();
            return Datos.comoSistema(dsl, () -> {
                paso.hacer(dsl, e, ahora);
                return estado(dsl, e, ctx, ahora);
            });
        });
    }

    private Propuesta propuesta(DSLContext dsl, Expediente e, UUID propuestaId) {
        return anulaciones.una(dsl, e.id(), propuestaId).orElseThrow(AnulacionDeExpedientes::sinPropuesta);
    }

    /** {@code true}: es la repeticion de la misma decision por la misma persona. Otra decision ya tomada es un 409. */
    private static boolean yaDecidida(Propuesta p, String decision, ContextoSesion ctx) {
        if (p.pendiente()) {
            return false;
        }
        if (decision.equals(p.decision()) && ctx.usuarioId().equals(p.decididaPor())) {
            return true;
        }
        throw sinPropuesta();
    }

    private static ConflictoDeEstado sinPropuesta() {
        return new ConflictoDeEstado(CodigoError.de(25, 26), "Esa propuesta de anulacion no existe o ya se decidio.");
    }

    private void exigirAnulable(DSLContext dsl, Expediente e, OffsetDateTime ahora) {
        if (firmeza.de(dsl, e, ahora) == Situacion.TERMINADO) {
            throw new ConflictoDeEstado(CodigoError.de(25, 22), "Ese expediente ya termino.");
        }
        if (anulaciones.seMovioDinero(dsl, e.id())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 23), "Ya se movio dinero por este expediente: no se puede anular.");
        }
    }

    private Estado estado(DSLContext dsl, Expediente e, ContextoSesion ctx, OffsetDateTime ahora) {
        boolean anulado = EstadoDelExpediente.ANULADO_POR_ERROR.equals(expedientes.estadoCorriente(dsl, e.id()));
        if (e.usuarioId().equals(ctx.usuarioId())) {
            return new Estado(e.id(), anulado, Impedimento.ES_TU_EXPEDIENTE, null);
        }
        Impedimento impedimento = firmeza.de(dsl, e, ahora) == Situacion.TERMINADO
                ? Impedimento.EXPEDIENTE_TERMINADO
                : anulaciones.seMovioDinero(dsl, e.id()) ? Impedimento.DINERO_YA_MOVIDO : null;
        var vigente = anulaciones
                .pendienteDe(dsl, e.id())
                .map(p -> new Vigente(
                        p.id(), p.motivo(), p.propuestaEn(), p.propuestaPor().equals(ctx.usuarioId())))
                .orElse(null);
        return new Estado(e.id(), anulado, impedimento, vigente);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
