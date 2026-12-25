package bo.aportaya.nucleofinanciero;

import java.util.UUID;

/** Consultas de verificacion que comparten las pruebas de la consulta automatica de recargas. */
abstract class ConsultasDeRecargaParaPruebas extends BaseDeBilletera {

    protected UUID cuenta;

    protected int saldo() {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id=?", cuenta);
    }

    protected int creditos() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id=? AND sentido='CREDITO'",
                cuenta);
    }

    protected String estado(UUID orden) {
        return (String) dsl.fetchOne("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id=?", orden)
                .get(0);
    }

    protected int discrepancias(UUID orden, String tipo) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id=? AND tipo=?",
                orden,
                tipo);
    }

    protected int eventos(UUID orden, String tipo) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id=? AND tipo=?",
                orden,
                "nucleo_financiero." + tipo);
    }
}
