package bo.aportaya.plataforma.mensajeria;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * 166 · el punto de invocacion de {@link ApartadoDeEventos}, SIN exponer nada por HTTP: la misma imagen del servicio,
 * como proceso de una vez, igual que {@link ReprocesoPorArranque}. Termina con 0 si lo hizo y con 3 si no se podia. El
 * procedimiento esta en {@code docs/operacion/alarmas/ALR-54-caso-retenido.md}.
 */
public class ApartadoPorArranque implements ApplicationRunner {

    /** VER no cambia nada; las otras tres, en ese orden, son el recorrido completo. */
    public enum Accion {
        VER,
        PROPONER,
        CONFIRMAR,
        VOLVER
    }

    private static final Logger BITACORA = LoggerFactory.getLogger(ApartadoPorArranque.class);
    private static final int NO_SE_PUDO = 3;

    private final ApartadoDeEventos apartado;
    private final Accion accion;
    private final UUID evento;
    private final String persona;
    private final String motivo;
    private final boolean salir;
    private final ConfigurableApplicationContext contexto;

    public ApartadoPorArranque(
            ApartadoDeEventos apartado,
            Accion accion,
            UUID evento,
            String persona,
            String motivo,
            boolean salir,
            ConfigurableApplicationContext contexto) {
        this.apartado = apartado;
        this.accion = accion;
        this.evento = evento;
        this.persona = persona;
        this.motivo = motivo;
        this.salir = salir;
        this.contexto = contexto;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        int codigo = correr();
        if (salir) {
            System.exit(SpringApplication.exit(contexto, () -> codigo));
        }
    }

    int correr() {
        try {
            contar(
                    switch (accion) {
                        case VER -> apartado.ver(evento);
                        case PROPONER -> apartado.proponer(evento, persona, motivo);
                        case CONFIRMAR -> apartado.confirmar(evento, persona);
                        case VOLVER -> apartado.volver(evento, persona, motivo);
                    });
            return 0;
        } catch (ApartadoDeEventos.NoSePuede e) {
            BITACORA.warn("apartado {}: NO se hizo, {}", accion, e.getMessage());
            return NO_SE_PUDO;
        }
    }

    /** Identificadores, tipos y fechas; nunca el contenido del aviso, ni quien ni por que (eso queda en la tabla). */
    private void contar(ApartadoDeEventos.Situacion s) {
        BITACORA.warn(
                "apartado {}: aviso {} ({}) de {}, estado {}",
                accion,
                s.aviso().id(),
                s.aviso().tipo(),
                s.aviso().ocurridoEn(),
                s.aviso().estado());
        BITACORA.warn(
                "apartado {}: {} aviso(s) posterior(es) del mismo caso sin salir: {}",
                accion,
                s.sueltos().size(),
                switch (accion) {
                    case VER, PROPONER -> "apartarlo los suelta";
                    case CONFIRMAR -> "quedan sueltos, salen sin este";
                    case VOLVER -> "esperan a que salga este";
                });
        s.sueltos()
                .forEach(a -> BITACORA.warn(
                        "apartado {}:   posterior {} ({}) de {}, estado {}",
                        accion,
                        a.id(),
                        a.tipo(),
                        a.ocurridoEn(),
                        a.estado()));
        if (s.yaSalieron() > 0) {
            BITACORA.warn(
                    "apartado {}: {} posterior(es) del mismo caso YA salieron: este aviso, si sale, llega despues",
                    accion,
                    s.yaSalieron());
        }
    }
}
