package bo.aportaya.garantia.infraestructura;

import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * El modelo A no se enciende a medias. Sus reglas estan escritas, pero nadie las llama y nadie escucha lo que piden: encendido
 * asi, calcularia devoluciones que no llegan a ninguna persona. Mientras falte algo, {@code garantia} NO ARRANCA con
 * {@code MODELO_A_HABILITADO=true}, en ningun entorno.
 *
 * <p>La lista completa, con lo que no es codigo (la opinion de Cumplimiento y los parametros), esta en {@value #GUIA_PARA_ENCENDER}.
 * {@code ModeloACompletoContratoTest} la compara con el codigo: al agregar una pieza hay que sacarla de aca, y la guarda se
 * borra cuando no quede ninguna.
 *
 * <p>Corre antes de crear los servicios: si no, Spring fallaria primero por un bean ausente, sin nombrar el resto.
 */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
class GuardiaDelModeloA implements BeanFactoryPostProcessor {

    static final String GUIA_PARA_ENCENDER = "docs/operacion/modelo-a-como-encender.md";

    /** Puertos sin ninguna implementacion. */
    static final List<String> PUERTOS_SIN_ADAPTADOR = List.of("NivelDelParticipante");

    /** Casos de uso que ningun consumidor, tarea ni operacion llama. */
    static final List<String> REGLAS_QUE_NADIE_LLAMA = List.of();

    /** Lo que esas reglas publican y ningun servicio consume. */
    static final List<String> EVENTOS_SIN_OYENTE = List.of();

    /** Lo que falta en otros servicios y no se ve leyendo {@code garantia}: sin esto la plata se cobraria mal. */
    static final List<String> PIEZAS_EN_OTROS_SERVICIOS =
            List.of("grupos no expone los destinatarios de los avisos del fondo");

    /** Con el interruptor prendido, autorizar el reparto correria el cierre viejo, que reparte mal y no cuadra. */
    static final List<String> LLAMAN_AL_CIERRE_VIEJO = List.of();

    /** Estados del dinero del que el modelo no sabe salir: un grupo que cae ahi no cierra nunca. */
    static final List<String> FLUJOS_SIN_SALIDA = List.of("no hay reparto de recargos cuando quedan deudas vivas");

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory fabrica) {
        throw new IllegalStateException(
                "El modelo A esta encendido (MODELO_A_HABILITADO) y le faltan piezas. Puertos sin adaptador: "
                        + String.join(", ", PUERTOS_SIN_ADAPTADOR) + ". Reglas que nadie llama: "
                        + String.join(", ", REGLAS_QUE_NADIE_LLAMA) + ". Eventos sin oyente: "
                        + String.join(", ", EVENTOS_SIN_OYENTE) + ". En otros servicios: "
                        + String.join(", ", PIEZAS_EN_OTROS_SERVICIOS) + ". Todavia llaman al cierre viejo: "
                        + String.join(", ", LLAMAN_AL_CIERRE_VIEJO) + ". Flujos sin salida: "
                        + String.join(", ", FLUJOS_SIN_SALIDA) + ". Ponelo en false. Todo lo que falta: "
                        + GUIA_PARA_ENCENDER);
    }

    static Stream<String> faltantes() {
        return Stream.of(
                        PUERTOS_SIN_ADAPTADOR,
                        REGLAS_QUE_NADIE_LLAMA,
                        EVENTOS_SIN_OYENTE,
                        PIEZAS_EN_OTROS_SERVICIOS,
                        LLAMAN_AL_CIERRE_VIEJO,
                        FLUJOS_SIN_SALIDA)
                .flatMap(List::stream);
    }
}
