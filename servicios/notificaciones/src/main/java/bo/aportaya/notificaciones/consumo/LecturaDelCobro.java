package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * {@code entregas.cobro_sin_cuenta} (condicion 170): que decirle a quien le toca cobrar y no tiene con que. Ningun texto dice
 * que esa sea la unica razon de la espera ni promete cuando cobra.
 */
final class LecturaDelCobro {

    private LecturaDelCobro() {}

    static List<Aviso> sinCuenta(JsonNode cuerpo) {
        String momento = LecturaDeMovimientos.texto(cuerpo, "momento");
        String falta =
                switch (momento) {
                    case "ANTES" -> "COBRO_FALTA_CUENTA_ANTES";
                    case "RETENIDO" -> "COBRO_FALTA_CUENTA";
                    case "RECORDATORIO" -> "COBRO_FALTA_CUENTA_RECORDATORIO";
                    default -> throw new IllegalArgumentException("momento fuera del pacto");
                };
        var persona = LecturaDeMovimientos.uuid(cuerpo, "usuarioId");
        return List.of(
                switch (LecturaDeMovimientos.texto(cuerpo, "causa")) {
                    case "FALTA" -> new Aviso(falta, persona, Map.of());
                    case "SIN_VERIFICAR" -> new Aviso("COBRO_CUENTA_SIN_VERIFICAR", persona, Map.of());
                    case "EN_ESPERA" -> new Aviso("COBRO_CUENTA_EN_ESPERA", persona, Map.of("desde", desde(cuerpo)));
                    default -> throw new IllegalArgumentException("causa fuera del pacto");
                });
    }

    private static String desde(JsonNode cuerpo) {
        try {
            return VariablesDelAviso.fechaYHora(OffsetDateTime.parse(LecturaDeMovimientos.texto(cuerpo, "saleDesde"))
                    .atZoneSameInstant(Reloj.ZONA)
                    .toInstant());
        } catch (DateTimeException ilegible) {
            throw new IllegalArgumentException("saleDesde no se puede leer", ilegible);
        }
    }
}
