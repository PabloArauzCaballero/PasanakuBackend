package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Entrada;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Resultado;
import bo.aportaya.entregas.dominio.FirmaDelAvisoDeDesembolso;
import bo.aportaya.entregas.infraestructura.ProveedorDeDesembolsoSimulado;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S2.M2 · el aviso FIRMADO del proveedor de desembolso es la unica via a ACREDITADA. Base real, rol real; el
 * proveedor es un DOBLE declarado (regla 65, D30): el resultado vale contra el doble, no contra el proveedor real.
 *
 * <p>Tres niveles del contrato: correcto (firma valida, monto igual → ACREDITADA), limite (el mismo aviso dos veces
 * acredita una vez; +-5 minutos exactos se aceptan, un segundo mas se rechaza) e invalido (firma mala, timestamp
 * cambiado tras firmar, cuerpo alterado, secreto ajeno, cuerpo ilegible, orden inexistente, monto o moneda distintos:
 * ninguno acredita).
 */
class CU28AvisoFirmadoDelProveedorTest extends EscenarioDeDesembolso {

    static final String SECRETO = "secreto-de-prueba-sintetico";
    static final Instant AHORA = Instant.parse("2026-12-10T12:00:00Z");

    CU28RecibirAvisoDelProveedor receptor;

    @BeforeEach
    void armarReceptor() {
        receptor = new CU28RecibirAvisoDelProveedor(
                new ProveedorDeDesembolsoSimulado(SECRETO), desembolsoCU, devolucionCU, () -> AHORA);
    }

    /** En produccion el proxy de Spring abre la transaccion de anotarRespuesta; aca la abre la prueba. */
    CU28RecibirAvisoDelProveedor.Salida enviar(Entrada entrada) {
        return transaccion.execute(t -> receptor.recibir(entrada));
    }

    String ts(long desplazamiento) {
        return Long.toString(AHORA.getEpochSecond() + desplazamiento);
    }

    String cuerpo(UUID ordenId, String eventoId, boolean exitoso, String monto, String moneda) {
        return "{\"eventoId\":\"%s\",\"ordenId\":\"%s\",\"exitoso\":%s,\"referencia\":\"ref-%s\",\"monto\":\"%s\",\"moneda\":\"%s\"}"
                .formatted(eventoId, ordenId, exitoso, eventoId, monto, moneda);
    }

    Entrada firmado(String timestamp, String cuerpo) {
        return new Entrada(timestamp, cuerpo, FirmaDelAvisoDeDesembolso.firmar(timestamp, cuerpo, SECRETO));
    }

    UUID ordenEmitida() {
        Caso c = caso(true, true);
        return transaccion
                .execute(t -> desembolsoCU.emitir(orden(c, "av-" + UUID.randomUUID()), tesoreria))
                .ordenId();
    }

    String estado(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    int acreditados(UUID ordenId) {
        return contar(
                "SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = 'entregas.desembolso_acreditado' AND agregado_id = ?",
                ordenId);
    }

    @Test
    @DisplayName(
            "Dada una orden de desembolso emitida y un aviso del proveedor con firma válida y monto igual al de la orden · Cuando el receptor de avisos lo recibe · Entonces la orden queda ACREDITADA y se publica un solo desembolso_acreditado")
    void correcto() {
        UUID orden = ordenEmitida();
        var salida = enviar(firmado(ts(0), cuerpo(orden, "ev1", true, "6000.00", "BOB")));

        assertThat(salida.resultado()).isEqualTo(Resultado.PROCESADO);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden ya acreditada por un aviso firmado · Cuando el mismo aviso llega por segunda vez · Entonces la orden sigue ACREDITADA y no se acredita de nuevo")
    void mismoAvisoDosVeces() {
        UUID orden = ordenEmitida();
        var aviso = firmado(ts(0), cuerpo(orden, "ev2", true, "6000.00", "BOB"));
        enviar(aviso);
        var segundo = enviar(aviso);

        assertThat(segundo.resultado()).isEqualTo(Resultado.PROCESADO);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un aviso firmado con el timestamp en el borde de la ventana de cinco minutos · Cuando el receptor lo recibe · Entonces se acepta a ±300 segundos y se rechaza a ±301 sin efecto")
    void bordeDeLaVentana() {
        UUID dentro = ordenEmitida();
        assertThat(enviar(firmado(ts(-300), cuerpo(dentro, "ev3", true, "6000.00", "BOB")))
                        .resultado())
                .isEqualTo(Resultado.PROCESADO);
        assertThat(estado(dentro)).isEqualTo("ACREDITADA");

        UUID fuera = ordenEmitida();
        assertThat(enviar(firmado(ts(-301), cuerpo(fuera, "ev4", true, "6000.00", "BOB")))
                        .resultado())
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(firmado(ts(301), cuerpo(fuera, "ev4", true, "6000.00", "BOB")))
                        .resultado())
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(estado(fuera)).isNotEqualTo("ACREDITADA");
        assertThat(acreditados(fuera)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un aviso con firma mala, secreto ajeno, cuerpo alterado o timestamp cambiado tras firmar · Cuando el receptor lo recibe · Entonces se rechaza como firma inválida y la orden no cambia")
    void firmaInvalida() {
        UUID orden = ordenEmitida();
        String cuerpo = cuerpo(orden, "ev5", true, "6000.00", "BOB");
        String firmaBuena = FirmaDelAvisoDeDesembolso.firmar(ts(0), cuerpo, SECRETO);

        // Siempre distinta de la buena: con «00» fijo, una firma que ya empezaba asi quedaba igual y se aceptaba.
        String firmaMala = (firmaBuena.startsWith("0") ? "1" : "0") + firmaBuena.substring(1);
        assertThat(enviar(new Entrada(ts(0), cuerpo, firmaMala)).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(new Entrada(ts(0), cuerpo, FirmaDelAvisoDeDesembolso.firmar(ts(0), cuerpo, "otro")))
                        .resultado())
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(new Entrada(ts(0), cuerpo.replace("6000.00", "9999.00"), firmaBuena))
                        .resultado())
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(new Entrada(ts(1), cuerpo, firmaBuena)).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(new Entrada(ts(0), cuerpo, null)).resultado()).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(enviar(new Entrada("no-es-un-numero", cuerpo, firmaBuena)).resultado())
                .isEqualTo(Resultado.FIRMA_INVALIDA);

        assertThat(estado(orden)).isNotEqualTo("ACREDITADA");
        assertThat(acreditados(orden)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un aviso firmado con cuerpo ilegible o sobre una orden inexistente · Cuando el receptor lo recibe · Entonces se rechaza sin efecto")
    void ilegibleYSinOrden() {
        assertThat(enviar(firmado(ts(0), "esto no es json")).resultado()).isEqualTo(Resultado.ILEGIBLE);
        assertThat(enviar(firmado(ts(0), "{\"eventoId\":\"x\"}")).resultado()).isEqualTo(Resultado.ILEGIBLE);
        assertThat(enviar(firmado(ts(0), cuerpo(UUID.randomUUID(), "ev6", true, "6000.00", "BOB")))
                        .resultado())
                .isEqualTo(Resultado.ORDEN_INEXISTENTE);
    }

    @Test
    @DisplayName(
            "Dado un aviso firmado con monto o moneda distintos de los de la orden · Cuando el receptor lo recibe · Entonces no se acredita lo que vino y la orden no queda ACREDITADA")
    void montoOMonedaDistintos() {
        UUID distinto = ordenEmitida();
        enviar(firmado(ts(0), cuerpo(distinto, "ev7", true, "5999.99", "BOB")));
        assertThat(estado(distinto)).isNotEqualTo("ACREDITADA");
        assertThat(acreditados(distinto)).isZero();

        UUID otraMoneda = ordenEmitida();
        enviar(firmado(ts(0), cuerpo(otraMoneda, "ev8", true, "6000.00", "USD")));
        assertThat(estado(otraMoneda)).isNotEqualTo("ACREDITADA");
        assertThat(acreditados(otraMoneda)).isZero();
    }
}
