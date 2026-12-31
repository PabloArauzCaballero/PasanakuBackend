package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * El asiento que se propone al devolver una partida a aclarar a quien la pago: debita la cuenta donde entro
 * ({@code cuenta}) y acredita el saldo de la persona. Cuentas LOGICAS; el codigo del plan lo pone el mayor.
 */
public record AsientoDePartidaDevuelta(UUID partidaId, String cuenta, Dinero monto) {

    public Map<String, Object> comoCarga() {
        String importe = monto.toString();
        String cero = Dinero.cero(monto.moneda()).toString();
        String moneda = monto.moneda().name();
        return Map.of(
                "origenTipo",
                AsientoDeDevolucionDelFondo.ORIGEN_TIPO,
                "origenId",
                partidaId.toString(),
                "partidas",
                List.of(
                        Map.of("cuenta", cuenta, "debe", importe, "haber", cero, "moneda", moneda),
                        Map.of(
                                "cuenta",
                                AsientoDeDevolucionDelFondo.SALDO_USUARIOS,
                                "debe",
                                cero,
                                "haber",
                                importe,
                                "moneda",
                                moneda)));
    }
}
