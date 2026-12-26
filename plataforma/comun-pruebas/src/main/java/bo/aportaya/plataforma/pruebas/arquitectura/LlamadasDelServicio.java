package bo.aportaya.plataforma.pruebas.arquitectura;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaCodeUnitAccess;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quien llama a quien en un servicio, y cual de esas llamadas ocurre con la transaccion ya abierta.
 *
 * <p>Abre la transaccion {@code TransactionTemplate}, y tambien el metodo propio que recibe un bloque y lo corre dentro
 * de una ({@code TransaccionAparte.en}, {@code Transaccionar.en}, {@code enLectura}): se reconocen por como estan
 * escritos, no por una lista de nombres.
 */
final class LlamadasDelServicio {

    private static final String DATOS = "bo.aportaya.plataforma.datos.Datos";
    private static final Set<String> CON_LA_SESION_PUESTA = Set.of("conContexto", "comoSistema");
    private static final String PLANTILLA = "org.springframework.transaction.support.Transaction";
    private static final String TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional";

    /** Una llamada recibida: desde donde, y si quien llama ya tiene la transaccion abierta en ese punto. */
    record Llamada(JavaCodeUnit desde, boolean yaAbierta) {}

    private final Set<String> abren = new HashSet<>();
    private final Map<JavaCodeUnit, List<Llamada>> recibidas = new HashMap<>();

    LlamadasDelServicio(Collection<JavaClass> clases) {
        abren.add("bo.aportaya.plataforma.datos.TransaccionAparte.en");
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (JavaClass clase : clases) {
                for (JavaCodeUnit unidad : clase.getCodeUnits()) {
                    if (correSuBloqueEnTransaccion(unidad)) {
                        cambio |= abren.add(clave(unidad.getOwner(), unidad.getName()));
                    }
                }
            }
        }
        clases.forEach(clase -> clase.getCodeUnits().forEach(this::anotar));
    }

    List<Llamada> a(JavaCodeUnit unidad) {
        return recibidas.getOrDefault(unidad, List.of());
    }

    /** Fija la sesion sobre {@code Datos} sin haber abierto la transaccion ahi mismo. */
    boolean tocaLosDatosSinAbrir(JavaCodeUnit unidad) {
        return unidad.getMethodCallsFromSelf().stream().anyMatch(l -> esDeDatos(l) && !enBloqueDe(l, this::laAbre));
    }

    static boolean esTransaccional(JavaCodeUnit unidad) {
        return !unidad.getModifiers().contains(JavaModifier.PRIVATE)
                && (unidad.isAnnotatedWith(TRANSACTIONAL) || unidad.getOwner().isAnnotatedWith(TRANSACTIONAL));
    }

    private void anotar(JavaCodeUnit desde) {
        Set<JavaCodeUnitAccess<?>> accesos = new HashSet<>(desde.getCallsFromSelf());
        accesos.addAll(desde.getCodeUnitReferencesFromSelf());
        for (JavaCodeUnitAccess<?> acceso : accesos) {
            // Dentro del bloque de `conContexto` la transaccion ya se exigio: lo que se revisa es el `conContexto`.
            var llamada = new Llamada(desde, enBloqueDe(acceso, l -> laAbre(l) || esDeDatos(l)));
            for (JavaCodeUnit destino : destinos(acceso)) {
                if (!destino.equals(desde)) {
                    recibidas.computeIfAbsent(destino, d -> new ArrayList<>()).add(llamada);
                }
            }
        }
    }

    /** El metodo nombrado y, si es de una interfaz o de una clase base, el de quien la implementa. */
    private static Set<JavaCodeUnit> destinos(JavaCodeUnitAccess<?> acceso) {
        Set<JavaCodeUnit> destinos = new HashSet<>();
        acceso.getTarget().resolveMember().ifPresent(destinos::add);
        String[] parametros = acceso.getTarget().getRawParameterTypes().stream()
                .map(JavaClass::getName)
                .toArray(String[]::new);
        for (JavaClass hija : acceso.getTargetOwner().getAllSubclasses()) {
            hija.tryGetMethod(acceso.getTarget().getName(), parametros).ifPresent(destinos::add);
        }
        return destinos;
    }

    /** Recibe un bloque, abre la transaccion y no lo corre afuera de ella. */
    private boolean correSuBloqueEnTransaccion(JavaCodeUnit unidad) {
        Set<String> bloques = new HashSet<>();
        for (JavaClass parametro : unidad.getRawParameterTypes()) {
            if (parametro.getPackageName().equals("java.util.function")) {
                bloques.add(parametro.getName());
            }
        }
        if (bloques.isEmpty()) {
            return false;
        }
        boolean loCorreAfuera = unidad.getMethodCallsFromSelf().stream()
                .anyMatch(l -> bloques.contains(l.getTargetOwner().getName()) && !l.isDeclaredInLambda());
        boolean abre = unidad.getMethodCallsFromSelf().stream().anyMatch(this::laAbre);
        return esTransaccional(unidad) || (abre && !loCorreAfuera);
    }

    private boolean laAbre(JavaMethodCall llamada) {
        JavaClass quien = llamada.getTargetOwner();
        return (quien.getName().startsWith(PLANTILLA) && llamada.getName().startsWith("execute"))
                || abren.contains(clave(quien, llamada.getName()));
    }

    private static boolean esDeDatos(JavaMethodCall llamada) {
        return llamada.getTargetOwner().getName().equals(DATOS) && CON_LA_SESION_PUESTA.contains(llamada.getName());
    }

    /** Escrita dentro de un bloque, en un metodo que le entrega un bloque a {@code quien}. */
    private static boolean enBloqueDe(
            JavaCodeUnitAccess<?> acceso, java.util.function.Predicate<JavaMethodCall> quien) {
        return acceso.isDeclaredInLambda()
                && acceso.getOrigin().getMethodCallsFromSelf().stream().anyMatch(quien);
    }

    private static String clave(JavaClass clase, String metodo) {
        return clase.getName() + "." + metodo;
    }
}
