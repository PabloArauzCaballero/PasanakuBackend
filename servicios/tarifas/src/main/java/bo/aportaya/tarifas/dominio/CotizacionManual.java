package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Cuantos bolivianos vale un dolar un dia sin cotizacion oficial, cargado a mano por dos personas (R-TAR-28). */
public record CotizacionManual(
        UUID id,
        LocalDate fecha,
        BigDecimal bolivianosPorDolar,
        String fuenteNombre,
        String fuenteUrl,
        String estado,
        UUID pedidaPor,
        OffsetDateTime pedidaEn,
        Optional<UUID> resueltaPor,
        Optional<OffsetDateTime> resueltaEn,
        Optional<String> motivoRechazo,
        Optional<String> motivoAutorizacion,
        Optional<Correccion> corrige,
        Optional<OffsetDateTime> reemplazadaEn) {

    /** Que cotizacion autorizada viene a reemplazar, y por que. */
    public record Correccion(UUID cotizacionId, String motivo) {}

    public static final String PEDIDA = "PEDIDA";
    public static final String AUTORIZADA = "AUTORIZADA";
    public static final String RECHAZADA = "RECHAZADA";
    public static final String REEMPLAZADA = "REEMPLAZADA";

    public boolean laPidio(UUID persona) {
        return pedidaPor.equals(persona);
    }

    public boolean laResolvio(UUID persona, String como) {
        return estado.equals(como) && resueltaPor.filter(persona::equals).isPresent();
    }

    /** Lo que decide que un reintento es el mismo pedido y no otro con la clave reutilizada. */
    public boolean esElMismoPedido(CotizacionManual otro) {
        return fecha.equals(otro.fecha)
                && bolivianosPorDolar.compareTo(otro.bolivianosPorDolar) == 0
                && fuenteNombre.equals(otro.fuenteNombre)
                && fuenteUrl.equals(otro.fuenteUrl)
                && pedidaPor.equals(otro.pedidaPor)
                && corrige.equals(otro.corrige);
    }
}
