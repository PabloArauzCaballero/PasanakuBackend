package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-28 · el proveedor aclara tarde que no ejecuto un pago del que no se sabia. Ese intento deja de contar como pago posible
 * (R-DES-10) y lo que el banco ya habia devuelto se aplica. PostgreSQL y rol reales; el proveedor es un doble declarado.
 */
class CU28AclaracionDeIntentoTest extends EscenarioDeDevolucion {

    @Test
    @DisplayName(
            "Dada una entrega confirmada con otro intento sin desenlace y una devolución por conciliar · Cuando el proveedor aclara que ese intento no se ejecutó · Entonces la devolución se aplica una sola vez y la entrega se puede pagar de nuevo")
    void sobreAcreditada() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-A1");
        intentoSinDesenlace(orden, 9);
        devolucion(orden, "DEV-A1", "CUENTA_CERRADA", "6000.00");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");

        assertThat(noEjecutada(orden, "ev-a1").estadoDeLaOrden()).isEqualTo("DEVUELTA_POR_BANCO");
        noEjecutada(orden, "ev-a1");
        noEjecutada(orden, "ev-a1-otro");

        assertThat(resultados(orden)).isEqualTo("EXITOSO,FALLIDO");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(texto(
                        "SELECT devolucion_ref || '/' || motivo_devolucion FROM entregas.orden_desembolso WHERE id = ?",
                        orden))
                .isEqualTo("DEV-A1/CUENTA_CERRADA");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        assertThat(eventos("entregas.turno_devuelto")).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(incidencias(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una orden retenida sin saber si se pagó y una devolución por conciliar · Cuando el proveedor aclara el otro intento · Entonces la devolución se aplica y nada se da por entregado")
    void sobreRetenida() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        intentoSinDesenlace(orden, 2);
        devolucion(orden, "DEV-A2", "CUENTA_CERRADA", "6000.00");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");

        assertThat(noEjecutada(orden, "ev-a2").estadoDeLaOrden()).isEqualTo("DEVUELTA_POR_BANCO");

        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(eventos("entregas.entrega_reversada")).isZero();
        assertThat(sinDevolver(orden)).isZero();
    }

    @Test
    @DisplayName(
            "evento duplicado: con dos intentos sin desenlace, el mismo aviso repetido aclara uno solo; hace falta otro aviso para el otro")
    void unAvisoAclaraUno() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-A3");
        intentoSinDesenlace(orden, 8);
        intentoSinDesenlace(orden, 9);
        devolucion(orden, "DEV-A3", "CUENTA_CERRADA", "6000.00");

        for (int vez = 0; vez < 3; vez++) {
            noEjecutada(orden, "ev-a3");
        }
        assertThat(resultados(orden)).isEqualTo("EXITOSO,TIMEOUT,FALLIDO");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
        assertThat(sinDevolver(orden)).isEqualTo(1);
        assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);

        noEjecutada(orden, "ev-a3-bis");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
    }

    @Test
    @DisplayName(
            "Dada una orden en vuelo con un intento sin desenlace · Cuando el proveedor aclara que no se ejecutó · Entonces se cierra ese intento, sin inventar otro, y la orden queda rechazada")
    void enVuelo() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        noContesta(orden);
        assertThat(resultados(orden)).isEqualTo("TIMEOUT");

        noEjecutada(orden, "ev-a4");
        noEjecutada(orden, "ev-a4");

        assertThat(resultados(orden)).isEqualTo("FALLIDO");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("RECHAZADA");
        assertThat(eventos("entregas.desembolso_rechazado")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden retenida sin saber si se pagó · Cuando el proveedor vuelve a decir que no sabe · Entonces no suma otro pago posible, y una devolución entera alcanza")
    void noSabeOtraVez() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        intentoSinDesenlace(orden, 2);
        dslFixtura.execute("UPDATE entregas.orden_desembolso SET estado = 'RETENIDA' WHERE id = ?", orden);
        noContesta(orden);
        int posibles = sinDevolver(orden);

        noContesta(orden);
        noContesta(orden);

        assertThat(sinDevolver(orden)).isEqualTo(posibles).isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza: aclarar un intento no toca un pago hecho ni aplica una devolución por otro importe")
    void noTocaLoPagado() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-A6");
        devolucion(orden, "DEV-A6", "CUENTA_CERRADA", "5999.99");

        noEjecutada(orden, "ev-a6");

        assertThat(resultados(orden)).isEqualTo("EXITOSO");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
        assertThat(sinDevolver(orden)).isEqualTo(1);
        assertThat(incidencias(c)).isEqualTo(1);
    }
}
