package bo.aportaya.notificaciones.dominio.campanas;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-181 · un cambio de descanso o de tope que espera a otra persona. Lo pedido no se edita: se rechaza y se pide otro. */
public record PropuestaDePolitica(
        UUID id, PoliticaDeMarketing valores, String estado, UUID propuestaPor, OffsetDateTime propuestaEn) {}
