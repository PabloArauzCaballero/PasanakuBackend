package bo.aportaya.conversaciones.dominio.puertos;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Quien atiende los chats de un socio (D14). La fuente de verdad es publicidad (Ola 2); este servicio la lee de su
 * replica {@code miembro_socio_chat}, alimentada por el evento de miembros que la Ola 2 tiene que publicar
 * (ADR-070 §2). Hasta que exista, el lote L1 lo cubre con un doble declarado en tres niveles (regla 65):
 * correcto (ADMIN/ATENCION atienden), limite (VENTAS no atiende; miembro inactivo) e invalido (no es miembro).
 */
public interface MiembrosDelSocio {

    /** El rol vigente de la persona en el socio, solo si es miembro ACTIVO. */
    Optional<RolDeSocio> rolActivo(UUID socioId, UUID usuarioId);

    /** Los socios cuyos chats atiende la persona (rol ADMIN o ATENCION, activo). */
    List<UUID> sociosQueAtiende(UUID usuarioId);
}
