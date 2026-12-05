package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/**
 * Puerto hacia {@code nucleo-financiero.consultarCuentaBancariaDeSocio} (CU-143 paso 4 y 6). Solo lo enmascarado y el
 * estado de verificacion: el numero completo nunca llega a publicidad.
 */
public interface CuentaDelNegocio {

    enum Desenlace {
        LEIDA,
        SIN_CUENTA,
        NO_DISPONIBLE
    }

    record Cuenta(Desenlace desenlace, String enmascarado, String estadoVerificacion) {
        public static Cuenta leida(String enmascarado, String estado) {
            return new Cuenta(Desenlace.LEIDA, enmascarado, estado);
        }

        public static Cuenta sinCuenta() {
            return new Cuenta(Desenlace.SIN_CUENTA, null, null);
        }

        public static Cuenta noDisponible() {
            return new Cuenta(Desenlace.NO_DISPONIBLE, null, null);
        }
    }

    Cuenta deSocio(UUID socioId);
}
