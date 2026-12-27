package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.web.Interruptores;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * El libro no se apaga en silencio. Con un consumo de dinero apagado la plata se mueve igual y el mayor no se entera: nada falla,
 * nada avisa y la diferencia aparece al cerrar el periodo.
 *
 * <ul>
 *   <li><b>En produccion el proceso NO ARRANCA</b> con un consumo apagado, ni con un mapeo de cuentas logicas sin confirmar: el del
 *       plan MINIMO (2.1.03, 2.1.02 y 1.1.01; H4.S1.M1) es un SUPUESTO, sirve para ejercitar el consumo y no para asentar dinero
 *       real. Alguien declara {@code CUENTAS_LOGICAS_APTO_PRODUCCION=true} cuando contabilidad lo confirma (ambiguedad A5).
 *   <li><b>Fuera de produccion</b> se puede apagar, y se advierte al arrancar.
 *   <li><b>En todos lados</b> la medida {@code aportaya.mayor.consumo_encendido} dice 1 o 0 por consumo: la mira ALR-12.
 * </ul>
 *
 * <p>Un perfil que no se reconoce cuenta como produccion, y el valor se lee igual que los consumidores ({@link Interruptores}). El de
 * socios se informa aca y lo exige {@link GuardiaDeAsientosDeSocios}.
 */
@Component
class GuardiaDeCuentasLogicas {

    static final String MEDIDA = "aportaya.mayor.consumo_encendido";

    private static final Logger BITACORA = LoggerFactory.getLogger(GuardiaDeCuentasLogicas.class);

    GuardiaDeCuentasLogicas(
            @Value("${aportaya.contabilidad.consumo-de-asientos.habilitado:false}") String asientos,
            @Value("${aportaya.contabilidad.consumo-de-aportes.habilitado:true}") String aportes,
            @Value("${aportaya.contabilidad.consumo-de-socios.habilitado:false}") String socios,
            @Value("${aportaya.contabilidad.cuentas-logicas.apto-produccion:false}") boolean aptoProduccion,
            Environment entorno,
            ObjectProvider<MeterRegistry> medidas) {
        boolean produccion = Interruptores.esProduccion(entorno);
        // El orden es fijo para que el mensaje y las medidas no dependan del mapa.
        new TreeMap<>(Map.of(
                        "asientos", new Consumo("CONSUMO_DE_ASIENTOS_HABILITADO", asientos),
                        "aportes", new Consumo("CONSUMO_DE_APORTES_HABILITADO", aportes)))
                .forEach((nombre, consumo) -> {
                    exigir(nombre, consumo, produccion);
                    medir(medidas, nombre, consumo);
                });
        medir(medidas, "socios", new Consumo("CONSUMO_DE_SOCIOS_HABILITADO", socios));
        if (produccion && !aptoProduccion) {
            throw new IllegalStateException("El mapeo de cuentas logicas no esta declarado apto para produccion"
                    + " (CUENTAS_LOGICAS_APTO_PRODUCCION). Contabilidad tiene que confirmar los codigos; con esa confirmacion se"
                    + " declara en true. Apagar el consumo no es una salida: la plata se moveria sin asentarse.");
        }
    }

    private static void medir(ObjectProvider<MeterRegistry> medidas, String nombre, Consumo consumo) {
        medidas.ifAvailable(registro -> Gauge.builder(MEDIDA, () -> consumo.encendido() ? 1 : 0)
                .description("1 si el registro contable automatico de ese consumo esta encendido; 0 si no")
                .tag("consumo", nombre)
                .register(registro));
    }

    private static void exigir(String nombre, Consumo consumo, boolean produccion) {
        if (consumo.encendido()) {
            return;
        }
        String detalle = "El consumo de " + nombre + " esta apagado (" + consumo.variable()
                + "): la plata se mueve y el libro contable no se entera.";
        if (produccion) {
            throw new IllegalStateException(detalle + " En produccion no se arranca asi: ponelo en true.");
        }
        BITACORA.warn("{} Solo sirve para desarrollo.", detalle);
    }

    private record Consumo(String variable, String valor) {
        boolean encendido() {
            return Interruptores.encendido(valor);
        }
    }
}
