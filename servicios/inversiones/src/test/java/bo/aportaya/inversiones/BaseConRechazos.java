package bo.aportaya.inversiones;

import bo.aportaya.inversiones.aplicacion.Transaccionar;
import org.jooq.DSLContext;

/** Mirar la base por fuera del servicio: contar filas y ver con que mensaje rechaza una escritura directa. */
abstract class BaseConRechazos {

    protected static DSLContext dslFixtura;
    protected static Transaccionar txDelDueno;

    protected int contar(String sql, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(sql, parametros).get(0)).intValue();
    }

    private static final class Deshacer extends RuntimeException {
        Deshacer() {
            super("deshacer", null, false, false);
        }
    }

    /** Devuelve el mensaje con que la BASE rechaza la sentencia, o vacio si la acepto (y la deshace). */
    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            txDelDueno.en(() -> {
                dslFixtura.execute(sql, parametros);
                throw new Deshacer();
            });
            return "";
        } catch (Deshacer aceptada) {
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    protected String raizDe(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getCause() != raiz) {
            raiz = raiz.getCause();
        }
        return String.valueOf(raiz.getMessage());
    }
}
