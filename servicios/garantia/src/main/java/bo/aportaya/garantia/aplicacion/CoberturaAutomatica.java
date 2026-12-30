package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientosDeLaCobertura;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F3.S3.M2 + M3 · al vencer el plazo de gracia el fondo del grupo cubre la cuota impaga, sin que nadie lo apruebe, y el
 * moroso queda debiendole al fondo (subrogacion).
 *
 * <p>Idempotente por obligacion: la base lo sostiene ({@code uq_cobertura_incumplimiento_obligacion_id} y la clave del
 * movimiento del fondo). El saldo se verifica con el fondo BLOQUEADO dentro de la transaccion: dos coberturas
 * simultaneas se serializan en el candado y la segunda ve el saldo ya descontado. Sin saldo suficiente NO se cubre
 * (ni parcialmente: supuesto S2, a confirmar con Pablo): la cobertura queda {@code RECHAZADA} con el motivo
 * {@code FONDO_SIN_SALDO}, y un reintento posterior la aplica si el fondo ya alcanza.
 *
 * <p>Cubre solo con el expediente abierto. La decision se toma con el candado del expediente, el mismo de la anulacion, y
 * antes que el del fondo: anular y cubrir a la vez se ponen en fila.
 *
 * <p>Los asientos se PROPONEN en el evento (invariante 12); el mayor los registra. Sin organizador, sin aprobacion.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CoberturaAutomatica {

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f1");

    public enum Resultado {
        CUBIERTA,
        SIN_SALDO,
        YA_CUBIERTA,
        GRACIA_NO_VENCIDA,
        EXPEDIENTE_TERMINADO
    }

    /** Lo que se sabe de la cuota impaga; las cifras de la persona no viajan, solo identificadores. */
    public record CuotaImpaga(
            UUID grupoId,
            UUID registroId,
            UUID obligacionId,
            UUID periodoId,
            UUID participanteId,
            UUID usuarioId,
            Dinero monto,
            LocalDate finDeGracia,
            UUID correlationId) {}

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final CoberturaRepositorio coberturas;
    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int diasParaExigirLaDeuda;
    private final int aniosDePrescripcion;

    public CoberturaAutomatica(
            Datos datos,
            FondoRepositorio fondos,
            CoberturaRepositorio coberturas,
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            // Plazos legales: obligatorios y sin valor por defecto (regla 97.5.4); los fija Cumplimiento.
            @Value("${aportaya.garantia.deuda.dias-para-exigir}") int diasParaExigirLaDeuda,
            @Value("${aportaya.garantia.deuda.anios-de-prescripcion}") int aniosDePrescripcion) {
        this.datos = datos;
        this.fondos = fondos;
        this.coberturas = coberturas;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.outbox = outbox;
        this.reloj = reloj;
        this.diasParaExigirLaDeuda = diasParaExigirLaDeuda;
        this.aniosDePrescripcion = aniosDePrescripcion;
    }

    @Transactional
    public Resultado cubrir(CuotaImpaga c) {
        if (c.monto().esNegativo() || c.monto().esCero()) {
            throw new ErrorDeDominio("Una cobertura es por un importe mayor que cero.");
        }
        if (!reloj.hoy().isAfter(c.finDeGracia())) {
            return Resultado.GRACIA_NO_VENCIDA;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(c.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            UUID fondoId = fondos.delGrupo(dsl, c.grupoId())
                    .orElseThrow(() -> new IllegalStateException(
                            "El grupo " + c.grupoId() + " no tiene fondo de garantia: la cobertura queda pendiente."))
                    .id();
            // Primero el expediente y despues el fondo: el mismo orden siempre.
            var expediente = expedientes
                    .bloquear(dsl, c.registroId())
                    .orElseThrow(() -> new IllegalStateException(
                            "No existe el expediente " + c.registroId() + ": la cobertura queda pendiente."));
            // El candado serializa a todo el que quiera gastar este saldo. Lo que se lee de aca para abajo es verdad.
            var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
            if (fondo.moneda() != c.monto().moneda()) {
                throw new ErrorDeDominio("La cuota es en " + c.monto().moneda() + " y el fondo en " + fondo.moneda()
                        + ": no se cubre sin tipo de cambio (regla 91.1.2).");
            }
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var previa = coberturas.deLaObligacion(dsl, c.obligacionId());
            boolean reintentoPorSaldo = previa.isPresent()
                    && "RECHAZADA".equals(previa.get().estado())
                    && CoberturaRepositorio.SIN_SALDO.equals(previa.get().motivoRechazo());
            if (previa.isPresent() && !reintentoPorSaldo) {
                return Resultado.YA_CUBIERTA;
            }
            if (firmeza.de(dsl, expediente, ahora) == Situacion.TERMINADO) {
                return Resultado.EXPEDIENTE_TERMINADO;
            }

            if (fondo.saldoDisponible().esMenorQue(c.monto())) {
                if (previa.isEmpty()) {
                    coberturas.insertar(
                            dsl,
                            fondoId,
                            c.registroId(),
                            c.obligacionId(),
                            c.periodoId(),
                            c.monto(),
                            Dinero.cero(c.monto().moneda()),
                            "RECHAZADA",
                            CoberturaRepositorio.SIN_SALDO,
                            ahora);
                    // El motivo es visible: la entrega que espera esta cuota lo muestra (CA de H3.S3.M2).
                    outbox.emitir(
                            dsl,
                            new EventoDominio(
                                    "garantia.cobertura_sin_saldo",
                                    "cobertura_incumplimiento",
                                    c.obligacionId(),
                                    Map.of(
                                            "grupoId", c.grupoId().toString(),
                                            "obligacionId", c.obligacionId().toString(),
                                            "motivo", CoberturaRepositorio.SIN_SALDO),
                                    c.correlationId()));
                }
                return Resultado.SIN_SALDO;
            }

            // El movimiento va PRIMERO: su clave es la obligacion; si ya estaba, el saldo no se toca.
            Dinero saldoDespues = fondo.saldoDisponible().menos(c.monto());
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondoId,
                    "COBERTURA_APLICADA",
                    c.monto(),
                    saldoDespues,
                    "OBLIGACION",
                    c.obligacionId(),
                    "Cobertura automatica de la cuota impaga",
                    null,
                    "COBERTURA_APLICADA|OBLIGACION|" + c.obligacionId(),
                    ahora);
            if (movimiento.isEmpty()) {
                return Resultado.YA_CUBIERTA;
            }
            if (!fondos.moverSaldo(dsl, fondoId, c.monto().negado(), c.monto(), fondo.version())) {
                throw new IllegalStateException("El fondo " + fondoId + " cambio de version bajo candado.");
            }
            UUID coberturaId;
            if (reintentoPorSaldo) {
                coberturaId = previa.get().id();
                coberturas.aplicarLaRechazadaPorSaldo(dsl, coberturaId, c.registroId(), c.monto(), ahora);
            } else {
                coberturaId = coberturas
                        .insertar(
                                dsl,
                                fondoId,
                                c.registroId(),
                                c.obligacionId(),
                                c.periodoId(),
                                c.monto(),
                                c.monto(),
                                "APLICADA",
                                null,
                                ahora)
                        .orElseThrow(() -> new IllegalStateException(
                                "La obligacion " + c.obligacionId() + " ya tenia cobertura bajo el candado."));
            }

            // M3 · subrogacion: el fondo pago, ahora el fondo es el acreedor del moroso.
            LocalDate hoy = reloj.hoy();
            UUID deudaId = coberturas.crearDeudaSubrogada(
                    dsl,
                    c.usuarioId(),
                    c.participanteId(),
                    c.grupoId(),
                    c.registroId(),
                    coberturaId,
                    c.monto(),
                    hoy.plusDays(diasParaExigirLaDeuda),
                    hoy.plusYears(aniosDePrescripcion));
            coberturas.registrarSubrogacion(dsl, coberturaId, deudaId, c.monto(), ahora);

            var asientos = new AsientosDeLaCobertura(c.monto());
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.cobertura_aplicada",
                            "cobertura_incumplimiento",
                            coberturaId,
                            Map.of(
                                    "grupoId", c.grupoId().toString(),
                                    "obligacionId", c.obligacionId().toString(),
                                    "deudaId", deudaId.toString(),
                                    "monto", c.monto().toString(),
                                    "moneda", c.monto().moneda().name(),
                                    "asientos",
                                            Map.of(
                                                    "cobertura", asientos.cobertura(),
                                                    "nacimientoDeLaDeuda", asientos.nacimientoDeLaDeuda()),
                                    // D24 · F1.L5: lo que el mayor registra, UN asiento por hecho (D FONDO/H POZO y
                                    // D CXC/H FONDO juntos: cuadra solo). `asientos` queda por compatibilidad.
                                    "asiento", asientos.comoCarga(coberturaId)),
                            c.correlationId()));
            return Resultado.CUBIERTA;
        });
    }
}
