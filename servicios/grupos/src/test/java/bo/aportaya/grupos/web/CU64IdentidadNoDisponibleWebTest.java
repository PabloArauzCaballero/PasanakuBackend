package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * CU-64 · D26: criterio «identidad no responde al verificar el KYC del entrante». El doble de {@code identidad} es el
 * puerto {@link HechosDeOtrosServicios}; el detalle en tres niveles vive en {@link TraspasoKycDelEntranteWebTest}.
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupos.ingreso.solo-por-invitacion=false",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
            "aportaya.grupos.admision.humana-obligatoria=false",
        })
@MockitoBean(
        types = {
            CU59CalcularPlazo.class,
            CU65Retirarse.class,
            InvitacionesWeb.class,
            AdmisionDelGrupo.class,
            RespuestasAOtrosServicios.class,
            IntegrantesDelGrupo.class,
            GruposDeBackoffice.class
        })
class CU64IdentidadNoDisponibleWebTest extends BaseDeEtapaMinimaWeb {

    @BeforeEach
    void entranteDelGrupo() {
        when(afuera.etapaDe(ENTRANTE)).thenReturn(EtapasDePrueba.con("500.00"));
        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(consultas.participanteDeOtro(eq(GRUPO), eq(ENTRANTE), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName(
            "Dado un entrante cuyo KYC no se puede verificar porque identidad no responde · Cuando su titular pide el traspaso · Entonces responde 503 IDENTIDAD_NO_DISPONIBLE reintentable y no se crea el traspaso")
    void identidadNoRespondeEs503() throws Exception {
        traspasar()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU64-07"));
        verify(cu64, never()).ejecutar(any(), any());
    }
}
