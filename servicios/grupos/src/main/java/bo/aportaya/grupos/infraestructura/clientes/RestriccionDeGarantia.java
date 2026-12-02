package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.Restriccion;
import java.math.BigDecimal;
import java.util.List;

/** Lectura de {@code RestriccionVigente} de garantia (CU-68), separada de {@link HechosPorHttp}. */
final class RestriccionDeGarantia {

    private RestriccionDeGarantia() {}

    /**
     * {@code RestriccionVigente} de garantia 1.5.0 (R7-31). {@code montoQueLaLevanta} es {@code [string, null]} y esta
     * deprecado: viaja {@code null} cuando hay deudas vivas en mas de una moneda, porque no se suman monedas distintas
     * (regla 91.1.2). Null significa que HAY deuda viva: la persona queda restringida (fallo cerrado explicito, sin
     * importar {@code vigente}) y el monto queda sin dato (no se inventa una suma). Un monto que no es un decimal del
     * contrato tambien se trata como restringido sin monto, en vez de un 500.
     */
    static Restriccion aRestriccion(Restringido r) {
        if (r.montoQueLaLevanta() == null) {
            return new Restriccion(true, null);
        }
        try {
            return new Restriccion(r.vigente(), new BigDecimal(r.montoQueLaLevanta()));
        } catch (NumberFormatException ilegible) {
            return new Restriccion(true, null);
        }
    }

    /** Lo que garantia publica (1.4.0 suma {@code moneda} y {@code porMoneda}; 1.5.0 vuelve nullable el monto). */
    record Restringido(boolean vigente, String montoQueLaLevanta, String moneda, List<Dinero> porMoneda) {}

    /** {@code Dinero} de garantia: monto en cadena con dos decimales y su moneda ISO-4217. */
    record Dinero(String monto, String moneda) {}
}
