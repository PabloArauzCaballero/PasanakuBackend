package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M6 · el mayor asienta las dos partes de un pago tardio que no son de la cuota (el productor es {@code aportes}, doble
 * de contrato): la que salda la deuda con el fondo (RECUPERACION_FONDO) y la que queda a favor de la persona
 * (A_FAVOR_DEL_PARTICIPANTE). Las dos entran por el banco (QR): Debe custodia / Haber la cuenta del destino. Tres niveles:
 * correcto (cada destino), limite (el mismo pago dos veces mueve una vez), invalido (con canal de billetera se rechaza,
 * AP-CU24-08, sin mover nada).
 */
class CUConsumoDeAportesTardioTest extends BaseDeRecargo {

    private static final String QR = "QR_INTEROPERABLE";

    private AporteCobrado tardio(Aporte a, String monto, String canal, String tipo) {
        return new AporteCobrado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                a.obligacion(),
                a.grupo(),
                a.usuario(),
                Dinero.de(monto, Moneda.BOB),
                canal,
                Optional.of(tipo));
    }

    @Test
    @DisplayName(
            "correcto: lo que queda a favor (Bs 50) sube la billetera de la persona y el pasivo con las personas; el grupo y el"
                    + " fondo no se mueven")
    void aFavorDeLaPersona() {
        var a = aporte("0.00");
        UUID fondo = fondo();
        BigDecimal usuariosAntes = saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB"));
        BigDecimal fondoAntes = saldoDelLibro(fondo);

        var salida = procesar(tardio(a, "50.00", QR, "A_FAVOR_DEL_PARTICIPANTE"));

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("50.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(fondo).subtract(fondoAntes)).isEqualByComparingTo("0.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB")).subtract(usuariosAntes))
                .isEqualByComparingTo("50.00");
        var tx = dsl.fetchOne(
                "SELECT tipo, origen_tipo FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                salida.transaccionId().orElseThrow());
        assertThat(tx.get(0)).isEqualTo("RECARGA");
        assertThat(tx.get(1)).isEqualTo("OBLIGACION_APORTE");
        System.out.println(
                "ASIENTO | pago tardio a favor | DEBE custodia 50.00 | HABER " + MAPEO.get("SALDO_USUARIOS.BOB")
                        + " 50.00 | billetera de la persona 0.00 -> " + saldoDelLibro(a.billetera()));
    }

    @Test
    @DisplayName(
            "correcto: lo que salda la deuda con el fondo (Bs 100) sube la billetera y la reserva del fondo; la persona y el grupo"
                    + " no se mueven")
    void recuperaElFondo() {
        var a = aporte("0.00");
        UUID fondo = fondo();
        BigDecimal reservaAntes = saldoDelMayor(reservaRespaldo);
        BigDecimal fondoAntes = saldoDelLibro(fondo);

        var salida = procesar(tardio(a, "100.00", QR, "RECUPERACION_FONDO"));

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(fondo).subtract(fondoAntes)).isEqualByComparingTo("100.00");
        assertThat(saldoDelMayor(reservaRespaldo).subtract(reservaAntes)).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(dsl.fetchOne(
                                "SELECT tipo FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionId().orElseThrow())
                        .get(0))
                .isEqualTo("REPOSICION_GARANTIA");
    }

    @Test
    @DisplayName("limite: el mismo pago tardio entregado dos veces (y con otro id de evento) mueve la plata UNA vez")
    void duplicado() {
        var a = aporte("0.00");
        var e = tardio(a, "30.00", QR, "A_FAVOR_DEL_PARTICIPANTE");

        assertThat(procesar(e).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(procesar(e).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(reenviado(e)).resultado()).isEqualTo(Resultado.YA_APLICADO);

        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("30.00");
        assertThat(transacciones(a.obligacion())).isZero();
    }

    @Test
    @DisplayName(
            "invalido: un destino de pago tardio por canal de billetera se rechaza (AP-CU24-08) y no mueve ni marca nada")
    void soloPorElBanco() {
        var a = aporte("1000.00");
        var e = tardio(a, "50.00", "BILLETERA_MOVIL", "A_FAVOR_DEL_PARTICIPANTE");

        assertThatThrownBy(() -> procesar(e)).isInstanceOf(ErrorDeNegocio.class).satisfies(x -> assertThat(codigo(x))
                .isEqualTo("AP-CU24-08"));

        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1000.00");
        assertThat(marcas(e.eventoId())).isZero();
        assertThat(asientosDeAportes(a.grupo())).isZero();
    }
}
