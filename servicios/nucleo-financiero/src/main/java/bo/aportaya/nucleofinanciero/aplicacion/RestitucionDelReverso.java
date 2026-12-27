package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import org.jooq.DSLContext;

/** AP-CU14-03 · si el espejo dejaria una billetera en negativo. Una sola cuenta para decidir y para mostrarlo antes. */
final class RestitucionDelReverso {

    private RestitucionDelReverso() {}

    static boolean haceFalta(DSLContext dsl, CuentaBilleteraRepositorio cuentas, ReversoRepositorio.Original original) {
        return original.patas().stream()
                .filter(pata -> "CREDITO".equals(pata.sentido()))
                .anyMatch(pata -> {
                    var cuenta = cuentas.ver(dsl, pata.cuentaId()).orElseThrow();
                    return pata.monto().esMayorQue(cuenta.disponible()) && !cuenta.permiteNegativo();
                });
    }
}
