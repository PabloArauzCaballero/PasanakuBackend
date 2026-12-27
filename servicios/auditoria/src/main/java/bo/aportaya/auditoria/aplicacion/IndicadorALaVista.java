package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.IndicadorDisponible;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jooq.DSLContext;

/** Sobre que indicadores puede actuar quien pregunta: los de las areas que ve, segun el catalogo vigente. */
final class IndicadorALaVista {

    static final CodigoError NO_DISPONIBLE = CodigoError.de(98, 9);

    private IndicadorALaVista() {}

    static Set<String> todos(DSLContext dsl, TableroRepositorio tableros, Set<String> duenos, OffsetDateTime ahora) {
        return tableros.catalogo(dsl, ahora).stream()
                .filter(d -> duenos.contains(d.duenoFamilia()))
                .map(IndicadorDisponible::codigo)
                .collect(Collectors.toSet());
    }

    /** El mismo mensaje para el que no existe y el de otra area. */
    static void exigir(
            DSLContext dsl, TableroRepositorio tableros, Set<String> duenos, String codigo, OffsetDateTime ahora) {
        if (!todos(dsl, tableros, duenos, ahora).contains(codigo)) {
            throw new ErrorDeNegocio(
                    NO_DISPONIBLE, "Ese indicador no existe o no lo podes ver.", Map.of("codigo", codigo));
        }
    }
}
