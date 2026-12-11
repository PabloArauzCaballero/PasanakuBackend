package bo.aportaya.identidad.dominio.puertos;

import java.util.UUID;

/**
 * F1.L4.M19 · lo que identidad le pregunta a {@code grupos}: si quien llama es integrante vigente de un grupo. La invitacion
 * (el unico camino de entrada a un grupo) solo la emite quien pertenece a ese grupo; el rol correcto sobre un grupo ajeno
 * sigue siendo acceso indebido (regla 90.1.2). Se pregunta, no se lee el esquema de grupos (98.1). Ante la duda —sin
 * respuesta, 4xx, 5xx, circuito abierto— la respuesta es «no»: falla cerrado.
 */
public interface MembresiaEnGrupos {

    /** {@code true} solo si grupos responde que {@code usuarioId} (el de la sesion) es integrante vigente de {@code grupoId}. */
    boolean esMiembroVigente(UUID grupoId, UUID usuarioId);
}
