package bo.aportaya.cumplimiento.cribados.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que se sabe de un cribado y lo unico que sale de cumplimiento: resultado, cantidad y versiones de las listas.
 * Sin nombres, sin NIT y sin el motivo de la coincidencia (deber de reserva).
 */
public record FichaDeCribado(
        UUID cribadoId,
        String tipo,
        UUID referenciaId,
        String resultado,
        int coincidencias,
        String versionesListas,
        boolean listasSimuladas,
        OffsetDateTime resueltoEn,
        OffsetDateTime creadoEn,
        OffsetDateTime liberadoEn) {}
