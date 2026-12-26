package bo.aportaya.plataforma.pruebas.arquitectura;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Todo camino que llega a {@code Datos} (fijar quien pregunta y leer o escribir) pasa antes por una transaccion abierta.
 *
 * <p>Sin transaccion {@code Datos} se niega y la ruta falla SIEMPRE, para todos. Paso con el telefono y la reputacion
 * del integrante de un grupo: el caso de uso llamaba a un repositorio que fijaba el contexto, nadie abria la
 * transaccion, y las pruebas no lo veian porque la abrian ellas. La regla de texto {@code ConContextoSinTransaccion}
 * mira solo el metodo que nombra {@code conContexto}; esta sigue las llamadas, de quien toca {@code Datos} hacia quien
 * lo llama, hasta quien abre la transaccion o hasta la entrada del servicio (una ruta, un consumidor, un trabajo).
 *
 * <p>La abre {@code @Transactional} <b>llamado desde otra clase</b> (el proxy de Spring no ve una llamada interna) o un
 * bloque ({@link LlamadasDelServicio}). No ve: un metodo que nadie llama, ni un bloque ajeno a la transaccion escrito en
 * el mismo metodo que la abre.
 */
public final class TransaccionAbierta {

    /** Para un {@code @ArchTest} del servicio. */
    public static final ArchRule EN_TODO_CAMINO_A_LOS_DATOS = classes().should(new Condicion());

    private TransaccionAbierta() {}

    /** Entrada del servicio que llega a los datos sin transaccion → el camino, de ella hacia {@code Datos}. */
    static Map<JavaCodeUnit, String> caminosSinTransaccion(Collection<JavaClass> clases) {
        var llamadas = new LlamadasDelServicio(clases);
        Map<JavaCodeUnit, String> camino = new HashMap<>();
        Map<JavaCodeUnit, String> entradas = new LinkedHashMap<>();
        Deque<JavaCodeUnit> pendientes = new ArrayDeque<>();
        for (JavaClass clase : clases) {
            for (JavaCodeUnit unidad : clase.getCodeUnits()) {
                if (llamadas.tocaLosDatosSinAbrir(unidad)) {
                    camino.put(unidad, nombre(unidad));
                    pendientes.add(unidad);
                }
            }
        }
        while (!pendientes.isEmpty()) {
            JavaCodeUnit unidad = pendientes.poll();
            boolean laAbreSiVieneDeAfuera = LlamadasDelServicio.esTransaccional(unidad);
            if (!laAbreSiVieneDeAfuera && esEntrada(unidad)) {
                entradas.put(unidad, camino.get(unidad));
            }
            for (var llamada : llamadas.a(unidad)) {
                boolean interna = llamada.desde().getOwner().equals(unidad.getOwner());
                if (llamada.yaAbierta() || (laAbreSiVieneDeAfuera && !interna)) {
                    continue;
                }
                String desdeAntes = nombre(llamada.desde()) + " → " + camino.get(unidad);
                if (camino.putIfAbsent(llamada.desde(), desdeAntes) == null) {
                    pendientes.add(llamada.desde());
                }
            }
        }
        return entradas;
    }

    /** A quien llama algo que no es el servicio: una ruta, lo anotado (Kafka, un horario) o lo que pide una interfaz. */
    private static boolean esEntrada(JavaCodeUnit unidad) {
        JavaClass clase = unidad.getOwner();
        String[] parametros =
                unidad.getRawParameterTypes().stream().map(JavaClass::getName).toArray(String[]::new);
        boolean anotada = unidad.getAnnotations().stream()
                .anyMatch(a -> a.getRawType().getPackageName().startsWith("org.springframework"));
        boolean laPideOtro = clase.getAllRawInterfaces().stream()
                .filter(i -> !i.getPackageName().startsWith("bo.aportaya")
                        || i.getPackageName().contains(".generado"))
                .anyMatch(i -> i.tryGetMethod(unidad.getName(), parametros).isPresent());
        return clase.getPackageName().contains(".web") || anotada || laPideOtro;
    }

    private static String nombre(JavaCodeUnit unidad) {
        return unidad.getOwner().getSimpleName() + "." + unidad.getName();
    }

    /** Mira el servicio entero de una vez: el camino cruza clases. Solo produccion: una prueba abre la que necesita. */
    private static final class Condicion extends ArchCondition<JavaClass> {
        private Map<JavaCodeUnit, String> caminos = Map.of();

        Condicion() {
            super("abrir la transaccion antes de llegar a los datos");
        }

        @Override
        public void init(Collection<JavaClass> todas) {
            caminos = caminosSinTransaccion(
                    todas.stream().filter(Condicion::esDeProduccion).toList());
        }

        @Override
        public void check(JavaClass clase, ConditionEvents hallazgos) {
            caminos.forEach((unidad, camino) -> {
                if (unidad.getOwner().equals(clase)) {
                    hallazgos.add(SimpleConditionEvent.violated(
                            unidad,
                            camino + " → Datos: nadie abre la transaccion y falla para todos, en "
                                    + unidad.getSourceCodeLocation()));
                }
            });
        }

        private static boolean esDeProduccion(JavaClass clase) {
            return clase.getSource()
                    .map(fuente -> !fuente.getUri().toString().contains("/classes/java/test/"))
                    .orElse(false);
        }
    }
}
