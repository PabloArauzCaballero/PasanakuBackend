package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Avance;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * R19-02 · el debido proceso de P-16 arranca solo, y solo con deuda de verdad. El aviso puede llegar dias despues: antes de
 * abrir se le pregunta a {@code aportes} si la cuota se sigue debiendo, y despues de abrir otra vez, por si el pago entro en el
 * medio. Las preguntas remotas van FUERA de la transaccion; la escritura la hace {@link AperturaAutomaticaDelExpediente}.
 *
 * <p>Sin titular, o sin respuesta de {@code aportes}, no se supone nada: se lanza y el broker reintenta. Habilitado solo con
 * {@code aportaya.garantia.expediente-automatico.habilitado=true}.
 */
@Service
@ConditionalOnProperty(name = "aportaya.garantia.expediente-automatico.habilitado", havingValue = "true")
public class ExpedientePorCuotaEnMora {

    private final TitularDelParticipante titulares;
    private final ObligacionesEnMora deudas;
    private final AperturaAutomaticaDelExpediente apertura;

    public ExpedientePorCuotaEnMora(
            TitularDelParticipante titulares, ObligacionesEnMora deudas, AperturaAutomaticaDelExpediente apertura) {
        this.titulares = titulares;
        this.deudas = deudas;
        this.apertura = apertura;
    }

    public Resultado procesar(CuotaEnMora e) {
        var avance = apertura.avanceDe(e.eventoId());
        if (avance == Avance.TERMINADO) {
            // Un aviso viejo releido no se vuelve a mirar: anularia el expediente de quien pago TARDE, que si estuvo en
            // mora.
            return Resultado.DUPLICADO;
        }
        if (avance == Avance.NUEVO) {
            var deuda = deudaDeHoy(e);
            if (deuda.isEmpty()) {
                return apertura.sinDeuda(e);
            }
            var usuario = titulares
                    .usuarioDe(e.participanteId())
                    .orElseThrow(() -> new TitularNoResuelto(e.participanteId().toString()));
            var resultado = apertura.abrir(e, deuda.get(), usuario);
            if (resultado != Resultado.ABIERTO) {
                return resultado;
            }
        }
        // Abierto y por revisar: si el pago entro entre la pregunta y la apertura, el expediente no debio nacer.
        return deudaDeHoy(e).isPresent() ? apertura.confirmar(e) : apertura.anular(e);
    }

    /** Lo que se debe HOY segun su dueno. Vacio: no esta en mora (pagada, condonada, cubierta o reprogramada). */
    private Optional<Lectura> deudaDeHoy(CuotaEnMora e) {
        var respuesta = deudas.de(e.obligacionId());
        var lectura = respuesta
                .lectura()
                .filter(l -> l.participanteId().equals(e.participanteId())
                        && l.grupoId().equals(e.grupoId()))
                .orElseThrow(() -> new DeudaSinConfirmar(e.obligacionId().toString()));
        boolean enMora = !lectura.saldoPendiente().esCero() && lectura.diasMora() > 0;
        return enMora ? Optional.of(lectura) : Optional.empty();
    }

    /** No se sabe de quien es el participante: se reintenta, no se adivina. Lleva el id, nunca datos de la persona. */
    public static final class TitularNoResuelto extends IllegalStateException {
        public TitularNoResuelto(String participanteId) {
            super("No se pudo resolver el titular del participante " + participanteId
                    + ": el expediente queda para el reintento.");
        }
    }

    /** {@code aportes} no contesto, o no reconoce la cuota del aviso: no se supone mora. */
    public static final class DeudaSinConfirmar extends IllegalStateException {
        public DeudaSinConfirmar(String obligacionId) {
            super("No se pudo confirmar la deuda de la obligacion " + obligacionId + ": queda para el reintento.");
        }
    }
}
