package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Capacidad;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Tope;
import bo.aportaya.publicidad.socios.infraestructura.PaquetesDeSocioRepositorio;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Como se consulta un limite del paquete (E7, R-PUB-32). La base ya lo exige por trigger para productos, usuarios,
 * categorias, importacion y publicidad; estas preguntas existen para responder con un codigo que la pantalla entienda.
 * Las sucursales no tienen trigger todavia: quien las crea tiene que llamar a {@link #exigirCupo} en su transaccion.
 *
 * <p>Un negocio sin paquete no tiene topes, pero tampoco publica (R-PUB-31).
 */
@Component
public class LimitesDelPaquete {

    private final PaquetesDeSocioRepositorio paquetes;

    public LimitesDelPaquete(PaquetesDeSocioRepositorio paquetes) {
        this.paquetes = paquetes;
    }

    /**
     * Antes de sumar uno mas, en la MISMA transaccion del alta. Bloquea la asignacion y recien entonces cuenta: dos altas
     * simultaneas no entran las dos en el ultimo lugar. 409 AP-CU175-05 con el tope en el detalle.
     */
    public void exigirCupo(DSLContext dsl, UUID socioId, Tope tope, IntSupplier actuales) {
        exigirCupo(dsl, socioId, tope, actuales, "AP-CU175-05");
    }

    /**
     * La planilla entera o nada (CU-144): el paquete incluye la importacion, tiene lugar para {@code cuantos} productos mas y
     * admite sus categorias. Se pregunta al cargarla, para no revisar en vano, y otra vez al confirmarla.
     */
    public void exigirImportacion(
            DSLContext dsl, UUID socioId, int cuantos, Collection<String> categorias, IntSupplier actuales) {
        exigirIncluido(dsl, socioId, Capacidad.IMPORTACION);
        exigirCupo(dsl, socioId, Tope.PRODUCTOS, cuantos, actuales, "AP-CU175-05");
        categorias.stream().distinct().sorted().forEach(c -> exigirCategoria(dsl, socioId, c));
    }

    void exigirCupo(DSLContext dsl, UUID socioId, Tope tope, IntSupplier actuales, String codigo) {
        exigirCupo(dsl, socioId, tope, 1, actuales, codigo);
    }

    private void exigirCupo(DSLContext dsl, UUID socioId, Tope tope, int cuantos, IntSupplier actuales, String codigo) {
        paquetes.bloquearVigente(dsl, socioId);
        paquetes.vigente(dsl, socioId).map(PaqueteDeSocio.Vigente::paquete).ifPresent(p -> {
            int usados = actuales.getAsInt();
            if (cuantos > 0 && !p.admiteOtro(tope, usados + cuantos - 1)) {
                throw new ErrorDeSocio(
                        409,
                        codigo,
                        "El paquete del negocio no admite mas. Hay que cambiarlo o liberar un lugar.",
                        Map.of("tope", tope.name(), "maximo", p.tope(tope), "usados", usados, "pedidos", cuantos));
            }
        });
    }

    /** Antes de mirar si una clave ya se uso: con dos envios iguales a la vez, el segundo espera y encuentra lo del primero. */
    public void ordenarAltas(DSLContext dsl, UUID socioId) {
        paquetes.bloquearVigente(dsl, socioId);
    }

    /** 409 AP-CU175-06 si el paquete no incluye esa capacidad. */
    public void exigirIncluido(DSLContext dsl, UUID socioId, Capacidad capacidad) {
        paquetes.vigente(dsl, socioId).map(PaqueteDeSocio.Vigente::paquete).ifPresent(p -> {
            if (!p.incluye(capacidad)) {
                throw noIncluido(capacidad.name());
            }
        });
    }

    /** 409 AP-CU175-06 si el paquete no admite vender en esa categoria. */
    public void exigirCategoria(DSLContext dsl, UUID socioId, String codigo) {
        paquetes.vigente(dsl, socioId).map(PaqueteDeSocio.Vigente::paquete).ifPresent(p -> {
            if (!p.admiteCategoria(codigo)) {
                throw noIncluido(codigo);
            }
        });
    }

    private static ErrorDeSocio noIncluido(String que) {
        return new ErrorDeSocio(
                409, "AP-CU175-06", "El paquete del negocio no incluye eso.", Map.of("noIncluido", que));
    }
}
