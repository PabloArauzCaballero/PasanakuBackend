package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;

/** Una fila del avance en un tutorial (ADR-045), sin el dueño: ese es siempre el de la sesion. */
public record ProgresoDeTutorialFila(
        String tutorialId,
        String version,
        String estado,
        String pasoId,
        int indice,
        OffsetDateTime iniciadoEn,
        OffsetDateTime terminadoEn,
        OffsetDateTime ultimaInteraccion,
        int repeticiones) {}
