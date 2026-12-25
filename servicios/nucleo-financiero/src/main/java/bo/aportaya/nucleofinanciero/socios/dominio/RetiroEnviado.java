package bo.aportaya.nucleofinanciero.socios.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Un retiro de un negocio y sus tres horas. {@code enviadoEn} vacio es «no se sabe», nunca «no se mando». */
public record RetiroEnviado(
        UUID ordenId,
        String estado,
        Dinero neto,
        OffsetDateTime pedidoEn,
        Optional<OffsetDateTime> enviadoEn,
        Optional<OffsetDateTime> pagadoEn) {}
