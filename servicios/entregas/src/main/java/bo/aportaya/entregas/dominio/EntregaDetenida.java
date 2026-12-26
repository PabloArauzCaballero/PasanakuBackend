package bo.aportaya.entregas.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Una entrega automatica que no avanza sola: {@code FALLIDA}, o {@code INICIADA} despues de varios intentos. */
public record EntregaDetenida(
        UUID periodoId,
        UUID grupoId,
        String estado,
        String motivo,
        int intentos,
        OffsetDateTime desde,
        OffsetDateTime proximoIntentoEn,
        UUID pedidaPor,
        OffsetDateTime pedidaEn,
        String motivoDeLaRetoma) {}
