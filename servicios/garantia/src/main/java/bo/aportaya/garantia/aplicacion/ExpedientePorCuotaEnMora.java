package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.EsperaDelAviso;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio.AvisoDeMora;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * R19-02 · el debido proceso de P-16 arranca solo. Pregunta a aportes cuanto se debe y a grupos de quien es, siempre FUERA de
 * una transaccion, y despues delega cada paso en {@link AperturaAutomaticaDelExpediente}.
 *
 * <p>Nada se pierde por no poder resolverse ahora: el aviso ya esta guardado y {@link #retomar} lo vuelve a intentar.
 * Habilitado solo con {@code aportaya.garantia.expediente-automatico.habilitado=true}.
 */
@Service
@ConditionalOnProperty(name = "aportaya.garantia.expediente-automatico.habilitado", havingValue = "true")
public class ExpedientePorCuotaEnMora {

    private static final Logger LOG = LoggerFactory.getLogger(ExpedientePorCuotaEnMora.class);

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

    /** Llego el aviso: se guarda y se intenta en el momento. Releer uno ya resuelto no vuelve a preguntar. */
    public Resultado procesar(CuotaEnMora e) {
        var recibido = apertura.recibir(e);
        var abierto = recibido.aviso().filter(AvisoDeMora::abierto);
        if (abierto.isPresent()) {
            return intentar(abierto.get());
        }
        return recibido.nuevo() ? Resultado.YA_EXISTIA : Resultado.DUPLICADO;
    }

    /** Los que toca retomar, de a tandas. Uno que falla no frena a los demas. Devuelve cuantos se intentaron. */
    public int retomar(int tanda) {
        int intentados = 0;
        List<AvisoDeMora> tomados;
        do {
            tomados = apertura.tomar(tanda);
            tomados.forEach(this::intentar);
            intentados += tomados.size();
        } while (tomados.size() == tanda);
        return intentados;
    }

    private Resultado intentar(AvisoDeMora a) {
        try {
            return AvisosDeMoraRepositorio.PENDIENTE.equals(a.estado()) ? abrirYConfirmar(a) : confirmar(a);
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "aviso de mora {}: no se pudo resolver ({}), se retoma",
                    a.id(),
                    fallo.getClass().getSimpleName());
            return esperar(a, EsperaDelAviso.FALLO);
        }
    }

    /**
     * El aviso puede tener dias: se pregunta cuanto se debe HOY. A quien ya pago no se le abre un expediente, y el importe y los
     * dias son los de hoy. Despues de abrir se pregunta otra vez, por si en el medio se pago, se anulo o se le corrio la fecha.
     */
    private Resultado abrirYConfirmar(AvisoDeMora a) {
        var hoy = obligaciones.de(a.obligacionId());
        if (hoy.inexistente()) {
            return apertura.cerrar(a);
        }
        if (hoy.lectura().isEmpty()) {
            return esperar(a, EsperaDelAviso.SIN_RESPUESTA);
        }
        var deuda = hoy.lectura().get();
        if (deuda.saldoPendiente().esCero()) {
            return apertura.cerrar(a);
        }
        if (!deuda.terminoLaGracia(reloj.hoy())) {
            return esperarLaGracia(a, deuda);
        }
        if (deuda.pagoEnProceso()) {
            return esperar(a, EsperaDelAviso.PAGO_EN_CURSO);
        }
        var usuario = titulares.usuarioDe(a.participanteId());
        if (usuario.isEmpty()) {
            return esperar(a, EsperaDelAviso.SIN_TITULAR);
        }
        var resultado = apertura.abrir(a, deuda, usuario.get());
        return resultado == Resultado.ABIERTO ? confirmar(a) : resultado;
    }

    /** Mientras no se confirme, el expediente no se muestra ni se avisa (R-GAR-24). */
    private Resultado confirmar(AvisoDeMora a) {
        var hoy = obligaciones.de(a.obligacionId());
        if (hoy.inexistente()) {
            return apertura.anular(a.id(), a.correlationId(), MotivoDeAnulacion.YA_NO_SE_DEBIA);
        }
        if (hoy.lectura().isEmpty()) {
            return esperar(a, EsperaDelAviso.SIN_RESPUESTA);
        }
        var deuda = hoy.lectura().get();
        if (deuda.saldoPendiente().esCero()) {
            return apertura.anular(a.id(), a.correlationId(), MotivoDeAnulacion.YA_NO_SE_DEBIA);
        }
        if (!deuda.terminoLaGracia(reloj.hoy())) {
            var anulado = apertura.anular(a.id(), a.correlationId(), MotivoDeAnulacion.REPROGRAMADA);
            esperarLaGracia(a, deuda);
            return anulado;
        }
        if (deuda.pagoEnProceso()) {
            return esperar(a, EsperaDelAviso.PAGO_EN_CURSO);
        }
        return apertura.confirmar(a.id(), a.correlationId());
    }

    private Resultado esperar(AvisoDeMora a, EsperaDelAviso espera) {
        return apertura.esperar(a.obligacionId(), a.correlationId(), espera, null);
    }

    private Resultado esperarLaGracia(AvisoDeMora a, ObligacionesEnMora.Lectura deuda) {
        return apertura.esperar(
                a.obligacionId(),
                a.correlationId(),
                EsperaDelAviso.GRACIA,
                deuda.finDeGracia().plusDays(1));
    }
}
