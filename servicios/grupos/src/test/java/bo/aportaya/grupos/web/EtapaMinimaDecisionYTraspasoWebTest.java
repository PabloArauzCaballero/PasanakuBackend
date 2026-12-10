package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Etapa minima en el borde (2026-10-30), por los caminos de quien organiza y del traspaso: que el organizador acepte
 * (y sus reintentos) y traspasar un cupo. Partida de {@link EtapaMinimaWebTest} (limite de 300 lineas); la etapa la
 * dice un doble de {@code transparencia} con un catalogo SINTETICO ({@link EtapasDePrueba}).
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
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
class EtapaMinimaDecisionYTraspasoWebTest extends BaseDeEtapaMinimaWeb {

    @Test
    @DisplayName("traspaso: quien entra bajo la minima → 422 AP-CU64-04 (el codigo de CU-64) y no se traspasa")
    void traspasoBajoLaMinima() throws Exception {
        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(consultas.participanteDeOtro(eq(GRUPO), eq(ENTRANTE), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(afuera.etapaDe(ENTRANTE)).thenReturn(EtapasDePrueba.con("10.00"));
        rechazoPorEtapa(traspasar(), "AP-CU64-04");
        verify(cu64, never()).ejecutar(any(), any());
    }

    @Test
    @DisplayName("traspaso: quien no integra el grupo no llega a preguntar la etapa de nadie (no es un oraculo)")
    void traspasoDeQuienNoIntegraNoPreguntaLaEtapa() throws Exception {
        when(afuera.etapaDe(ENTRANTE)).thenReturn(EtapasDePrueba.con("10.00"));
        traspasar()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detalle.etapaMinima").doesNotExist());
        verify(afuera, never()).etapaDe(any());

        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        traspasar()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU64-01"))
                .andExpect(jsonPath("$.detalle.etapaMinima").doesNotExist());
        verify(afuera, never()).etapaDe(any());
    }

    @Test
    @DisplayName("traspaso repetido con el mismo acuerdo: no se pregunta la etapa y vuelve el traspaso original")
    void reintentoDelTraspasoNoPreguntaLaEtapa() throws Exception {
        UUID participanteEntrante = UUID.randomUUID();
        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(consultas.participanteDeOtro(eq(GRUPO), eq(ENTRANTE), any()))
                .thenReturn(Optional.of(participanteEntrante));
        when(cu64.yaTraspasado(eq(CUPO), any(), eq(participanteEntrante), any()))
                .thenReturn(true);
        when(afuera.etapaDe(any())).thenReturn(Optional.empty());
        when(afuera.estadoDePagos(any()))
                .thenReturn(new HechosDeOtrosServicios.EstadoDePagos(
                        true, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, "BOB"));
        UUID traspaso = UUID.randomUUID();
        when(cu64.ejecutar(any(), any())).thenReturn(traspaso);

        traspasar()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.traspasoId").value(traspaso.toString()));
        verify(afuera, never()).etapaDe(any());
    }

    @Test
    @DisplayName("traspaso: sin historial cuenta el piso de su etapa, no un cero (CU-64 recibe 500, no 0)")
    void traspasoSinHistorialNoEsCero() throws Exception {
        when(afuera.etapaDe(ENTRANTE)).thenReturn(EtapasDePrueba.con("500.00"));
        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(consultas.participanteDeOtro(eq(GRUPO), eq(ENTRANTE), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(afuera.estadoDePagos(any()))
                .thenReturn(new HechosDeOtrosServicios.EstadoDePagos(
                        true, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, "BOB"));
        when(cu64.ejecutar(any(), any())).thenReturn(UUID.randomUUID());

        traspasar().andExpect(status().isCreated());

        var entrada = ArgumentCaptor.forClass(CU64TraspasarCupo.EntradaTraspaso.class);
        verify(cu64).ejecutar(entrada.capture(), any());
        assertThat(entrada.getValue().reputacionDelEntrante()).isEqualTo(500);
    }
}
