package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.OperacionDelAliado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Lo que el aliado dijo al confirmar una orden: con esto nace la inversion cuando el libro la cobra. Se guarda con la
 * orden porque entre una cosa y la otra puede pasar tiempo, y la inversion no espera otra respuesta del aliado.
 */
public record Suscripcion(
        String transaccion,
        String posicionExterna,
        BigDecimal monto,
        LocalDate constitucion,
        Optional<LocalDate> fechaValor,
        Optional<LocalDate> vencimiento,
        Optional<BigDecimal> cuotas,
        Optional<BigDecimal> valorCuota) {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** @param hoy el dia en que empieza a correr si el aliado no informa otro */
    static Suscripcion de(OperacionDelAliado op, LocalDate hoy) {
        var detalle = op.detalle();
        return new Suscripcion(
                op.transaccion(),
                op.posicionExterna().orElse(null),
                op.monto().orElse(null),
                Optional.ofNullable(detalle.get("constitucion"))
                        .map(LocalDate::parse)
                        .orElse(hoy),
                op.fechaValor(),
                Optional.ofNullable(detalle.get("vencimiento")).map(LocalDate::parse),
                op.cuotas(),
                Optional.ofNullable(detalle.get("valorCuota")).map(BigDecimal::new));
    }

    public String json() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("transaccion", transaccion);
        m.put("posicionExterna", posicionExterna);
        m.put("monto", monto == null ? null : monto.toPlainString());
        m.put("constitucion", constitucion.toString());
        fechaValor.ifPresent(x -> m.put("fechaValor", x.toString()));
        vencimiento.ifPresent(x -> m.put("vencimiento", x.toString()));
        cuotas.ifPresent(x -> m.put("cuotas", x.toPlainString()));
        valorCuota.ifPresent(x -> m.put("valorCuota", x.toPlainString()));
        try {
            return JSON.writeValueAsString(m);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    static Suscripcion leer(String json) {
        try {
            Map<String, String> m = JSON.readValue(json, new TypeReference<>() {});
            return new Suscripcion(
                    m.get("transaccion"),
                    m.get("posicionExterna"),
                    new BigDecimal(m.get("monto")),
                    LocalDate.parse(m.get("constitucion")),
                    Optional.ofNullable(m.get("fechaValor")).map(LocalDate::parse),
                    Optional.ofNullable(m.get("vencimiento")).map(LocalDate::parse),
                    Optional.ofNullable(m.get("cuotas")).map(BigDecimal::new),
                    Optional.ofNullable(m.get("valorCuota")).map(BigDecimal::new));
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("La confirmacion guardada no se puede leer", ilegible);
        }
    }
}
