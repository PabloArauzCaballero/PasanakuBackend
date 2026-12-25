package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.dominio.EtapaDeIncidente.Rechazo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-159 · the stage machine alone: one step forward, root cause before the post mortem. */
class EtapaDeIncidenteTest {

    @Test
    @DisplayName("correcto · cada etapa avanza a la siguiente")
    void avanzaDeAUna() {
        assertThat(EtapaDeIncidente.evaluar("DETECTADO", "MITIGADO", false)).isEmpty();
        assertThat(EtapaDeIncidente.evaluar("MITIGADO", "POST_MORTEM", true)).isEmpty();
        assertThat(EtapaDeIncidente.evaluar("POST_MORTEM", "RESUELTO", true)).isEmpty();
    }

    @Test
    @DisplayName("limite · RESUELTO no tiene siguiente; la causa ya guardada alcanza para resolver")
    void bordes() {
        assertThat(EtapaDeIncidente.siguiente("RESUELTO")).isEmpty();
        assertThat(EtapaDeIncidente.evaluar("RESUELTO", "RESUELTO", true)).contains(Rechazo.ETAPA_NO_ADMITIDA);
        assertThat(EtapaDeIncidente.evaluar("POST_MORTEM", "RESUELTO", false)).isEmpty();
    }

    @Test
    @DisplayName("invalido · saltar, volver atras, quedarse o una etapa desconocida se rechaza")
    void rechazos() {
        assertThat(EtapaDeIncidente.evaluar("DETECTADO", "POST_MORTEM", true)).contains(Rechazo.ETAPA_NO_ADMITIDA);
        assertThat(EtapaDeIncidente.evaluar("MITIGADO", "DETECTADO", true)).contains(Rechazo.ETAPA_NO_ADMITIDA);
        assertThat(EtapaDeIncidente.evaluar("MITIGADO", "MITIGADO", true)).contains(Rechazo.ETAPA_NO_ADMITIDA);
        assertThat(EtapaDeIncidente.evaluar("CERRADO", "RESUELTO", true)).contains(Rechazo.ETAPA_NO_ADMITIDA);
    }

    @Test
    @DisplayName("invalido · post mortem sin causa raiz se rechaza")
    void postMortemSinCausa() {
        assertThat(EtapaDeIncidente.evaluar("MITIGADO", "POST_MORTEM", false)).contains(Rechazo.CAUSA_RAIZ_REQUERIDA);
    }
}
