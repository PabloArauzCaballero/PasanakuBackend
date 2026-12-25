package bo.aportaya.plataforma.web.idempotencia;

import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Una operacion declarada retomable que no es una ruta del servicio no protege nada: el proceso no arranca y la nombra. */
public final class OperacionesRetomablesExisten implements SmartInitializingSingleton {

    private final Set<String> declaradas;
    private final ObjectProvider<RequestMappingHandlerMapping> rutas;

    public OperacionesRetomablesExisten(Set<String> declaradas, ObjectProvider<RequestMappingHandlerMapping> rutas) {
        this.declaradas = Set.copyOf(declaradas);
        this.rutas = rutas;
    }

    @Override
    public void afterSingletonsInstantiated() {
        var faltan = new TreeSet<>(declaradas);
        rutas.forEach(m -> m.getHandlerMethods()
                .keySet()
                .forEach(info -> info.getMethodsCondition().getMethods().forEach(metodo -> info.getPatternValues()
                        .forEach(patron -> faltan.remove(FiltroDeIdempotenciaPersistida.operacionDe(
                                metodo.name(), patron.replaceAll("\\{[^/]+}", "0")))))));
        if (!faltan.isEmpty()) {
            throw new IllegalStateException(
                    "aportaya.idempotencia.operaciones-retomables nombra rutas que este servicio no tiene: " + faltan);
        }
    }
}
