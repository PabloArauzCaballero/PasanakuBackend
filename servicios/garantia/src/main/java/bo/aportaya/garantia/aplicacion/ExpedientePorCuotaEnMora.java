package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Avance;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * R19-02 · el debido proceso de P-16 arranca solo. Pregunta el titular del participante ANTES de abrir la transaccion de
 * la escritura (una llamada remota no va dentro de una transaccion) y despues delega en
 * {@link AperturaAutomaticaDelExpediente}.
 *
 * <p>Sin titular no se escribe ni se marca nada: se lanza {@link TitularNoResuelto} y el broker reintenta. Habilitado
 * solo con {@code aportaya.garantia.expediente-automatico.habilitado=true}: el adaptador real de
 * {@link TitularDelParticipante} depende de una operacion que {@code grupos} todavia no expone.
 */
@Service
@ConditionalOnProperty(name = "aportaya.garantia.expediente-automatico.habilitado", havingValue = "true")
public class ExpedientePorCuotaEnMora {

    private final TitularDelParticipante titulares;
    private final ObligacionesEnMora obligaciones;
    private final AperturaAutomaticaDelExpediente apertura;
    private final Reloj reloj;

    public ExpedientePorCuotaEnMora(
            TitularDelParticipante titulares,
            ObligacionesEnMora obligaciones,
            AperturaAutomaticaDelExpediente apertura,
            Reloj reloj) {
        this.titulares = titulares;
        this.obligaciones = obligaciones;
        this.apertura = apertura;
        this.reloj = reloj;
    }

    /**
     * El aviso puede tener dias: garantia estuvo apagada, o escucha por primera vez y lee la historia. Por eso se pregunta
     * cuanto se debe HOY: a quien ya pago no se le abre un expediente, y el importe y los dias de mora son los de hoy. Despues
     * de abrir se pregunta otra vez, por si en el medio se pago, se anulo o se le corrio la fecha.
     */
    public Resultado procesar(CuotaEnMora e) {
        var avance = apertura.avanceDe(e);
        if (avance == Avance.TERMINADO) {
            // Releer un aviso viejo no vuelve a preguntar: anularia el expediente de quien pago TARDE, que si estuvo en
            // mora.
            return Resultado.DUPLICADO;
        }
        if (avance == Avance.NUEVO) {
            var lectura = leer(e);
            if (lectura.isEmpty() || lectura.get().saldoPendiente().esCero()) {
                return Resultado.YA_NO_SE_DEBE;
            }
            var deuda = lectura.get();
            if (!deuda.terminoLaGracia(reloj.hoy())) {
                throw new GraciaEnCurso(e.obligacionId().toString());
            }
            var usuario = titulares
                    .usuarioDe(e.participanteId())
                    .orElseThrow(() -> new TitularNoResuelto(e.participanteId().toString()));
            var resultado = apertura.abrir(e.alDia(deuda.saldoPendiente(), reloj.hoy()), usuario);
            if (resultado != Resultado.ABIERTO) {
                return resultado;
            }
        }
        var despues = leer(e);
        if (despues.filter(d -> d.estaEnMora(reloj.hoy())).isPresent()) {
            return apertura.confirmar(e);
        }
        boolean seDebe = despues.filter(d -> !d.saldoPendiente().esCero()).isPresent();
        return apertura.anular(e, seDebe ? MotivoDeAnulacion.REPROGRAMADA : MotivoDeAnulacion.YA_NO_SE_DEBIA);
    }

    /** Lo que aportes dice hoy de la cuota; vacio si no existe. */
    private Optional<Lectura> leer(CuotaEnMora e) {
        var hoy = obligaciones.de(e.obligacionId());
        if (hoy.inexistente()) {
            return Optional.empty();
        }
        var lectura = hoy.lectura()
                .orElseThrow(() -> new DeudaSinConfirmar(e.obligacionId().toString()));
        if (lectura.estaEnMora(reloj.hoy()) && lectura.pagoEnProceso()) {
            throw new PagoSinConfirmar(e.obligacionId().toString());
        }
        return Optional.of(lectura);
    }

    /** Aportes no contesto: se reintenta. Que no conteste nunca se lee como «no debe» ni como «debe». */
    public static final class DeudaSinConfirmar extends IllegalStateException {
        public DeudaSinConfirmar(String obligacionId) {
            super("Aportes no confirmo la deuda de la obligacion " + obligacionId
                    + ": el expediente queda para el reintento.");
        }
    }

    /** La persona ya pago y falta el debito: se reintenta. Si el pago falla, la cuota se debe y recien ahi se le avisa. */
    public static final class PagoSinConfirmar extends IllegalStateException {
        public PagoSinConfirmar(String obligacionId) {
            super("La obligacion " + obligacionId
                    + " tiene un pago confirmandose: el expediente queda para el reintento.");
        }
    }

    /**
     * El aviso llego y, segun aportes, la cuota todavia se puede pagar. No se señala a nadie y tampoco se descarta el
     * aviso, que no se repite: se reintenta, por si los relojes de los dos servicios difieren alrededor de medianoche.
     */
    public static final class GraciaEnCurso extends IllegalStateException {
        public GraciaEnCurso(String obligacionId) {
            super("La gracia de la obligacion " + obligacionId + " no termino: el expediente queda para el reintento.");
        }
    }

    /** No se sabe de quien es el participante: se reintenta, no se adivina. Lleva el id, nunca datos de la persona. */
    public static final class TitularNoResuelto extends IllegalStateException {
        public TitularNoResuelto(String participanteId) {
            super("No se pudo resolver el titular del participante " + participanteId
                    + ": el expediente queda para el reintento.");
        }
    }
}
