package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.SolvenciaDelFondo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * F3.S3.M7 · metrica de solvencia del fondo por grupo, con alerta. El saldo sale del mayor (puerto), el umbral del
 * parametro {@code umbral-de-solvencia} (obligatorio, sin valor por defecto; lo fija Pablo, D32). Solo existe con el
 * modelo A encendido. La unidad {@code MONTO} es la unica soportada: un umbral en {@code PORCENTAJE} necesita saber
 * «de que» (DECISION_REQUIRED, Pablo) y se rechaza en vez de adivinarlo.
 *
 * <p>La alerta es un renglon WARN con ids y sin importes de personas (regla 90.2.1); el fondo es del grupo, no de una
 * persona. Un saldo no verificable no se reporta como solvente.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class EvaluarSolvenciaDelFondo {

    private static final Logger LOG = LoggerFactory.getLogger(EvaluarSolvenciaDelFondo.class);

    private final SaldoDelFondoEnElMayor mayor;
    private final ParametrosDelModeloA parametros;

    public EvaluarSolvenciaDelFondo(SaldoDelFondoEnElMayor mayor, ParametrosDelModeloA parametros) {
        this.mayor = mayor;
        this.parametros = parametros;
    }

    public SolvenciaDelFondo evaluar(UUID grupoId) {
        var medida = parametros.umbralDeSolvencia();
        if (!"MONTO".equals(medida.unidad())) {
            throw new IllegalStateException(
                    "umbral-de-solvencia solo se evalua en unidad MONTO; PORCENTAJE es DECISION_REQUIRED (de que base).");
        }
        Moneda moneda = Moneda.valueOf(medida.moneda());
        Dinero umbral = Dinero.de(medida.valor(), moneda);
        var resultado = SolvenciaDelFondo.evaluar(mayor.saldoDelFondo(grupoId, moneda), umbral);
        switch (resultado.estado()) {
            case EN_ALERTA -> LOG.warn("F3.S3.M7 · ALERTA de solvencia del fondo: grupo={} bajo el umbral", grupoId);
            case NO_VERIFICABLE -> LOG.warn("F3.S3.M7 · solvencia del fondo no verificable: grupo={}", grupoId);
            default -> LOG.debug("F3.S3.M7 · fondo solvente: grupo={}", grupoId);
        }
        return resultado;
    }
}
