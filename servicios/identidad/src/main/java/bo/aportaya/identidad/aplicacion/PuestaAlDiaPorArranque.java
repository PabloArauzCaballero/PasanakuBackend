package bo.aportaya.identidad.aplicacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * El punto de invocacion de {@link PuestaAlDiaDeAprobadas}, SIN exponer nada por HTTP: la misma imagen como proceso de una
 * vez, como el reproceso de la cola muerta. Con {@code CONTAR} no escribe nada; con {@code APLICAR} activa. El
 * procedimiento esta en {@code docs/operacion/alarmas}, en la ficha de aprobadas sin activar.
 */
@Component
@ConditionalOnProperty(name = "aportaya.identidad.puestaaldia.modo")
public class PuestaAlDiaPorArranque implements ApplicationRunner {

    private static final Logger BITACORA = LoggerFactory.getLogger(PuestaAlDiaPorArranque.class);

    public enum Modo {
        CONTAR,
        APLICAR
    }

    private final PuestaAlDiaDeAprobadas puestaAlDia;
    private final Modo modo;
    private final boolean salir;
    private final ConfigurableApplicationContext contexto;

    public PuestaAlDiaPorArranque(
            PuestaAlDiaDeAprobadas puestaAlDia,
            @Value("${aportaya.identidad.puestaaldia.modo}") Modo modo,
            @Value("${aportaya.identidad.puestaaldia.salir:true}") boolean salir,
            ConfigurableApplicationContext contexto) {
        this.puestaAlDia = puestaAlDia;
        this.modo = modo;
        this.salir = salir;
        this.contexto = contexto;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        var resumen = puestaAlDia.ejecutar(modo == Modo.APLICAR);
        BITACORA.warn(
                "puesta al dia de aprobadas ({}): {} cuenta(s) en revision, {} confirmada(s) por kyc, {} activada(s)",
                modo,
                resumen.enRevision(),
                resumen.confirmadas(),
                resumen.activadas());
        if (salir) {
            System.exit(SpringApplication.exit(contexto, () -> 0));
        }
    }
}
