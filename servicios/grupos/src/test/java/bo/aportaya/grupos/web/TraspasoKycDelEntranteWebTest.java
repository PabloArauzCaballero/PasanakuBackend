package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * CU-64 · F1.L3.M05: el KYC del entrante lo dice {@code identidad}, no el minimo del grupo.
 *
 * <p>Antes, el controlador pasaba {@code politica.kycMinimo()} como KYC del entrante, y el control de debida
 * diligencia aprobaba siempre. El doble de {@code identidad} es el puerto {@link HechosDeOtrosServicios}, en sus tres
 * niveles: correcto (nivel de sobra), limite (justo el minimo del grupo) e invalido (KYC no aprobado: 422 por la regla; y
 * identidad que no responde, D26: 503 reintentable, nunca confundido con un KYC no aprobado). Como {@code CU64} es un doble aca, lo que se fija es el valor
 * que recibe, y la regla de dominio {@link TraspasoAdmisible} decide con ese mismo valor.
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
class TraspasoKycDelEntranteWebTest extends BaseDeEtapaMinimaWeb {

    private static final String MINIMO_DEL_GRUPO = "BASICO"; // la politica de BaseDeEtapaMinimaWeb

    @BeforeEach
    void entranteDelGrupo() {
        when(afuera.etapaDe(ENTRANTE)).thenReturn(EtapasDePrueba.con("500.00"));
        when(consultas.participanteDe(eq(GRUPO), any(), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(consultas.participanteDeOtro(eq(GRUPO), eq(ENTRANTE), any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(afuera.estadoDePagos(any()))
                .thenReturn(new HechosDeOtrosServicios.EstadoDePagos(
                        true, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, false, "BOB"));
        when(cu64.ejecutar(any(), any())).thenReturn(UUID.randomUUID());
    }

    private String kycQueRecibeElCasoDeUso() throws Exception {
        traspasar().andExpect(status().isCreated());
        var entrada = ArgumentCaptor.forClass(CU64TraspasarCupo.EntradaTraspaso.class);
        verify(cu64).ejecutar(entrada.capture(), any());
        assertThat(entrada.getValue().kycMinimoDelGrupo()).isEqualTo(MINIMO_DEL_GRUPO);
        return entrada.getValue().kycDelEntrante();
    }

    private static boolean admitido(String kycDelEntrante) {
        return TraspasoAdmisible.impedimento("OCUPADO", false, true, kycDelEntrante, MINIMO_DEL_GRUPO, 500, 500, true)
                .isEmpty();
    }

    @Test
    @DisplayName("Correcto · el nivel del entrante sale de identidad (INTERMEDIO), no del minimo del grupo")
    void elNivelEsElDeIdentidad() throws Exception {
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.of("INTERMEDIO"));

        assertThat(kycQueRecibeElCasoDeUso()).isEqualTo("INTERMEDIO");
        verify(afuera).nivelDeKycSiResponde(ENTRANTE);
    }

    @Test
    @DisplayName("Límite · un entrante con justo el nivel minimo del grupo pasa el control")
    void justoElMinimoAlcanza() throws Exception {
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.of(MINIMO_DEL_GRUPO));

        assertThat(admitido(kycQueRecibeElCasoDeUso())).isTrue();
    }

    @Test
    @DisplayName("Inválido · KYC no aprobado: el caso de uso recibe NINGUNO y la regla lo rechaza (ENTRANTE_SIN_KYC)")
    void sinKycSeRechaza() throws Exception {
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.of("NINGUNO"));

        String recibido = kycQueRecibeElCasoDeUso();
        assertThat(recibido).isEqualTo("NINGUNO");
        assertThat(TraspasoAdmisible.impedimento("OCUPADO", false, true, recibido, MINIMO_DEL_GRUPO, 500, 500, true))
                .contains(TraspasoAdmisible.Motivo.ENTRANTE_SIN_KYC);
    }

    @Test
    @DisplayName("Inválido · identidad caida (D26): 503 con su codigo y Retry-After, y el traspaso nunca se ejecuta")
    void identidadCaidaEs503() throws Exception {
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.empty());

        traspasar()
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.codigo").value("AP-CU64-07"))
                .andExpect(
                        jsonPath("$.mensaje").value("No pudimos verificar tu identidad ahora, probá en unos minutos."));
        verify(cu64, never()).ejecutar(any(), any());
    }

    @Test
    @DisplayName("Reintento tras la caida: con identidad de vuelta el mismo pedido se ejecuta (el 503 no dejo efecto)")
    void despuesDeLaCaidaSePuedeReintentar() throws Exception {
        when(afuera.nivelDeKycSiResponde(ENTRANTE)).thenReturn(Optional.empty()).thenReturn(Optional.of("INTERMEDIO"));

        traspasar().andExpect(status().isServiceUnavailable());
        traspasar().andExpect(status().isCreated());
        verify(cu64).ejecutar(any(), any());
    }

    @Test
    @DisplayName("Reintento del mismo traspaso: no se consulta el KYC (vuelve el original)")
    void elReintentoNoConsultaElKyc() throws Exception {
        when(cu64.yaTraspasado(eq(CUPO), any(), any(), any())).thenReturn(true);

        traspasar().andExpect(status().isCreated());
        verify(afuera, never()).nivelDeKycSiResponde(any());
    }

    @Test
    @DisplayName("CU-64 · una cuota vencida que esta en gracia cuenta: el saliente no llega al dia al caso de uso")
    void conCuotaVencidaEnGracia() throws Exception {
        when(afuera.estadoDePagos(any()))
                .thenReturn(new HechosDeOtrosServicios.EstadoDePagos(
                        true,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        new BigDecimal("100.00"),
                        BigDecimal.ZERO,
                        1,
                        false,
                        "BOB"));
        traspasar();
        var entrada = org.mockito.ArgumentCaptor.forClass(CU64TraspasarCupo.EntradaTraspaso.class);
        org.mockito.Mockito.verify(cu64).ejecutar(entrada.capture(), any());
        org.assertj.core.api.Assertions.assertThat(entrada.getValue().salienteAlDia())
                .isFalse();
    }
}
