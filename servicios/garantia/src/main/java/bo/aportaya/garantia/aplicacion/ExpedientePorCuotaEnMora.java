package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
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
    private final AperturaAutomaticaDelExpediente apertura;

    public ExpedientePorCuotaEnMora(TitularDelParticipante titulares, AperturaAutomaticaDelExpediente apertura) {
        this.titulares = titulares;
        this.apertura = apertura;
    }

    public Resultado procesar(CuotaEnMora e) {
        var usuario = titulares
                .usuarioDe(e.participanteId())
                .orElseThrow(() -> new TitularNoResuelto(e.participanteId().toString()));
        return apertura.abrir(e, usuario);
    }

    /** No se sabe de quien es el participante: se reintenta, no se adivina. Lleva el id, nunca datos de la persona. */
    public static final class TitularNoResuelto extends IllegalStateException {
        public TitularNoResuelto(String participanteId) {
            super("No se pudo resolver el titular del participante " + participanteId
                    + ": el expediente queda para el reintento.");
        }
    }
}
