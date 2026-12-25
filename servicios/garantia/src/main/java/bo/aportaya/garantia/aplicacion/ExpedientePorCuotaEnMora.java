package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Avance;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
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
     * de abrir se pregunta otra vez, por si el pago entro en el medio.
     */
    public Resultado procesar(CuotaEnMora e) {
        var avance = apertura.avanceDe(e);
        if (avance == Avance.TERMINADO) {
            // Releer un aviso viejo no vuelve a preguntar: anularia el expediente de quien pago TARDE, que si estuvo en
            // mora.
            return Resultado.DUPLICADO;
        }
        if (avance == Avance.NUEVO) {
            var deuda = enMoraHoy(e);
            if (deuda.isEmpty()) {
                return Resultado.YA_NO_SE_DEBE;
            }
            var usuario = titulares
                    .usuarioDe(e.participanteId())
                    .orElseThrow(() -> new TitularNoResuelto(e.participanteId().toString()));
            var resultado = apertura.abrir(e.alDia(deuda.get().saldoPendiente(), reloj.hoy()), usuario);
            if (resultado != Resultado.ABIERTO) {
                return resultado;
            }
        }
        return enMoraHoy(e).isPresent() ? apertura.confirmar(e) : apertura.anular(e);
    }

    /** Vacio: pagada, condonada, inexistente, o con saldo pero reprogramada (sin dias de mora). */
    private Optional<Lectura> enMoraHoy(CuotaEnMora e) {
        var hoy = obligaciones.de(e.obligacionId());
        if (hoy.inexistente()) {
            return Optional.empty();
        }
        var deuda = hoy.lectura()
                .orElseThrow(() -> new DeudaSinConfirmar(e.obligacionId().toString()));
        return deuda.saldoPendiente().esCero() || deuda.diasMora() <= 0 ? Optional.empty() : Optional.of(deuda);
    }

    /** Aportes no contesto: se reintenta. Que no conteste nunca se lee como «no debe» ni como «debe». */
    public static final class DeudaSinConfirmar extends IllegalStateException {
        public DeudaSinConfirmar(String obligacionId) {
            super("Aportes no confirmo la deuda de la obligacion " + obligacionId
                    + ": el expediente queda para el reintento.");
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
