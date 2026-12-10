package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo;
import bo.aportaya.grupos.dominio.InvitacionRegistrada;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Etapa minima y desbloqueos en el borde, por TODOS los caminos que pasan por esta pagina (2026-10-30): canjear una invitacion,
 * pedir por el enlace del grupo, traspasar un cupo y crear un grupo. H2.S1.M8: el canje y el enlace del grupo ADMITEN por
 * sistema, y la etapa es el piso con el que se admite; postular, aceptar por el enlace de invitacion y proponer o resolver la
 * admision estan retirados (410/422, ver {@code GruposAdmisionRetiradaWebTest} e {@code IngresoSoloPorInvitacionWebTest}). La etapa
 * la dice {@code transparencia}: aca es un doble con un catalogo SINTETICO ({@link EtapasDePrueba}). En cada rechazo se comprueba
 * que el caso de uso no llego a correr.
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
class EtapaMinimaWebTest extends BaseDeEtapaMinimaWeb {

    private static final UUID PARTICIPANTE = UUID.fromString("a7e00000-0000-4000-8000-000000000009");

    private org.springframework.test.web.servlet.ResultActions pedirPorEnlace() throws Exception {
        when(enlacesDeGrupo.grupoDe(eq(CODIGO), any())).thenReturn(GRUPO);
        return mvc.perform(post("/grupos/enlace-del-grupo/solicitudes")
                .with(Sesiones.como("PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + CODIGO + "\"}"));
    }

    private void elSistemaAdmite() {
        when(enlacesDeGrupo.solicitar(eq(CODIGO), any(), any(), any()))
                .thenReturn(new CU69EnlaceDeGrupo.Solicitada(SOLICITUD, GRUPO));
        when(cu68Decision.admitirPorSistema(eq(SOLICITUD), any(), any()))
                .thenReturn(new CU68AceptarIngreso.Resultado(SOLICITUD, "APROBADA", PARTICIPANTE, CUPO));
    }

    @Test
    @DisplayName("enlace del grupo: 500.00, el piso exacto de MEDIA, entra y el sistema admite")
    void enlaceEnElPiso() throws Exception {
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("500.00"));
        elSistemaAdmite();
        pedirPorEnlace()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ADMITIDO"))
                .andExpect(jsonPath("$.participanteId").value(PARTICIPANTE.toString()));
        verify(cu68Decision).admitirPorSistema(eq(SOLICITUD), any(BigDecimal.class), any());
    }

    @Test
    @DisplayName(
            "enlace del grupo: 499.99 (BAJA) en un grupo que pide MEDIA → 422 AP-CU68-03 y no se solicita ni se admite")
    void enlaceBajoLaMinimaNoAdmite() throws Exception {
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("499.99"));
        rechazoPorEtapa(pedirPorEnlace(), "AP-CU68-03");
        verify(enlacesDeGrupo, never()).solicitar(any(), any(), any(), any());
        verify(cu68Decision, never()).admitirPorSistema(any(), any(), any());
    }

    @Test
    @DisplayName("canjear: bajo la minima → 422 AP-CU68-03 ANTES de consumir el enlace en identidad")
    void canjeBajoLaMinima() throws Exception {
        when(cu69.consultar(eq(INVITACION), any()))
                .thenReturn(new InvitacionRegistrada(
                        "ENVIADA", (short) 1, GRUPO, OffsetDateTime.now().plusDays(1), UUID.randomUUID(), null));
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("100.00"));
        rechazoPorEtapa(
                mvc.perform(post("/grupos/{g}/invitaciones/{i}/canje", GRUPO, INVITACION)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + "a".repeat(64) + "\",\"cuposSolicitados\":1}")),
                "AP-CU68-03");
        verify(afuera, never()).consumirInvitacion(any(), any(), any(), any());
        verify(canjes, never()).ejecutar(any(), any(), any(), any());
    }

    @Test
    @DisplayName("canjear de nuevo con la misma clave un canje completo: no se pregunta la etapa y vuelve la misma"
            + " solicitud, aunque transparencia no conteste")
    void reintentoDelCanjeNoPreguntaLaEtapa() throws Exception {
        when(cu69.consultar(eq(INVITACION), any()))
                .thenReturn(new InvitacionRegistrada(
                        "ACEPTADA", (short) 1, GRUPO, OffsetDateTime.now().plusDays(1), UUID.randomUUID(), null));
        when(canjes.comprobarAntesDeConsumir(eq(INVITACION), any(), any())).thenReturn(true);
        when(afuera.etapaDe(any())).thenReturn(Optional.empty());
        var recibo = new HechosDeOtrosServicios.ConsumoInvitacion(
                UUID.randomUUID(), GRUPO, UUID.randomUUID(), UUID.fromString(CLAVE), OffsetDateTime.now());
        when(afuera.consumirInvitacion(any(), any(), any(), any())).thenReturn(recibo);
        when(canjes.ejecutar(any(), any(), any(), any())).thenReturn(SOLICITUD);
        when(cu68Decision.pendiente(eq(SOLICITUD), any())).thenReturn(false);
        when(cu68Decision.admitirPorSistema(eq(SOLICITUD), any(), any()))
                .thenReturn(new CU68AceptarIngreso.Resultado(SOLICITUD, "APROBADA", PARTICIPANTE, CUPO));

        canjear()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solicitudId").value(SOLICITUD.toString()))
                .andExpect(jsonPath("$.estado").value("ADMITIDO"));
        verify(afuera, never()).etapaDe(any());
    }

    @Test
    @DisplayName(
            "canjear de nuevo con la misma clave cuando la solicitud quedo PENDIENTE (fallo entre canje y admision):"
                    + " la etapa se mide ahora, porque nadie mas la va a resolver")
    void reintentoConSolicitudPendienteMideLaEtapa() throws Exception {
        when(cu69.consultar(eq(INVITACION), any()))
                .thenReturn(new InvitacionRegistrada(
                        "ACEPTADA", (short) 1, GRUPO, OffsetDateTime.now().plusDays(1), UUID.randomUUID(), null));
        when(canjes.comprobarAntesDeConsumir(eq(INVITACION), any(), any())).thenReturn(true);
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("650.00"));
        var recibo = new HechosDeOtrosServicios.ConsumoInvitacion(
                UUID.randomUUID(), GRUPO, UUID.randomUUID(), UUID.fromString(CLAVE), OffsetDateTime.now());
        when(afuera.consumirInvitacion(any(), any(), any(), any())).thenReturn(recibo);
        when(canjes.ejecutar(any(), any(), any(), any())).thenReturn(SOLICITUD);
        when(cu68Decision.pendiente(eq(SOLICITUD), any())).thenReturn(true);
        when(cu68Decision.admitirPorSistema(eq(SOLICITUD), any(), any()))
                .thenReturn(new CU68AceptarIngreso.Resultado(SOLICITUD, "APROBADA", PARTICIPANTE, CUPO));

        canjear().andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ADMITIDO"));
        verify(afuera).etapaDe(any());
        verify(cu68Decision).admitirPorSistema(eq(SOLICITUD), any(BigDecimal.class), any());
    }

    @Test
    @DisplayName(
            "canjear: si en la carrera el grupo se lleno, el sistema RECHAZA con motivo y el canje responde 200 RECHAZADO")
    void canjeRechazadoPorSistema() throws Exception {
        when(cu69.consultar(eq(INVITACION), any()))
                .thenReturn(new InvitacionRegistrada(
                        "ENVIADA", (short) 1, GRUPO, OffsetDateTime.now().plusDays(1), UUID.randomUUID(), null));
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("650.00"));
        var recibo = new HechosDeOtrosServicios.ConsumoInvitacion(
                UUID.randomUUID(), GRUPO, UUID.randomUUID(), UUID.fromString(CLAVE), OffsetDateTime.now());
        when(afuera.consumirInvitacion(any(), any(), any(), any())).thenReturn(recibo);
        when(canjes.ejecutar(any(), any(), any(), any())).thenReturn(SOLICITUD);
        when(cu68Decision.admitirPorSistema(eq(SOLICITUD), any(), any()))
                .thenReturn(new CU68AceptarIngreso.Resultado(SOLICITUD, "RECHAZADA", null, null));

        canjear()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.participanteId").doesNotExist())
                .andExpect(jsonPath("$.motivo").isNotEmpty());
    }

    @Test
    @DisplayName(
            "pedir de nuevo por el enlace del grupo con la solicitud PENDIENTE: la etapa se mide siempre y el sistema"
                    + " la resuelve, porque nadie mas lo hara")
    void reintentoDelEnlaceMideLaEtapa() throws Exception {
        when(enlacesDeGrupo.pendienteDe(eq(GRUPO), any())).thenReturn(Optional.of(SOLICITUD));
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("650.00"));
        elSistemaAdmite();
        pedirPorEnlace()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.solicitudId").value(SOLICITUD.toString()))
                .andExpect(jsonPath("$.estado").value("ADMITIDO"));
        verify(afuera).etapaDe(any());
    }

    @Test
    @DisplayName("enlace del grupo: bajo la minima → 422 AP-CU68-03 y no queda solicitud")
    void enlaceDelGrupoBajoLaMinima() throws Exception {
        when(enlacesDeGrupo.grupoDe(eq(CODIGO), any())).thenReturn(GRUPO);
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("0.00"));
        rechazoPorEtapa(
                mvc.perform(post("/grupos/enlace-del-grupo/solicitudes")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"" + CODIGO + "\"}")),
                "AP-CU68-03");
        verify(enlacesDeGrupo, never()).solicitar(any(), any(), any(), any());
    }

    @Test
    @DisplayName("desbloqueo: MEDIA llega hasta 10 cupos; en uno de 12 → 422 AP-CU69-18 con lo que si desbloquea")
    void desbloqueoExcedidoAlEntrar() throws Exception {
        when(consultas.condicionesDeIngreso(eq(GRUPO), any()))
                .thenReturn(EtapasDePrueba.grupo(GRUPO, EtapasDePrueba.MEDIA, 12, "500.00"));
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("650.00"));
        pedirPorEnlace()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-18"))
                .andExpect(jsonPath("$.detalle.cuposMax").value(10))
                .andExpect(jsonPath("$.detalle.aporteMax").value("500.00"))
                .andExpect(jsonPath("$.detalle.moneda").value("BOB"));
        verifyNoInteractions(cu68Decision);
    }

    @Test
    @DisplayName("desbloqueo PROPUESTO no limita: ALTA (propuesto, 3 cupos) entra a un grupo de 10")
    void desbloqueoPropuestoNoLimita() throws Exception {
        when(afuera.etapaDe(any())).thenReturn(EtapasDePrueba.con("900.00"));
        elSistemaAdmite();
        pedirPorEnlace()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ADMITIDO"));
    }

    @Test
    @DisplayName("transparencia no contesta: no se entra (falla cerrado) y el caso de uso no corre")
    void sinTransparenciaNoSeEntra() throws Exception {
        when(afuera.etapaDe(any())).thenReturn(Optional.empty());
        pedirPorEnlace()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-DOM-01"));
        verifyNoInteractions(cu68Decision);
        verify(enlacesDeGrupo, never()).solicitar(any(), any(), any(), any());
    }

    @Test
    @DisplayName("grupo ya iniciado: la etapa no se pregunta; el caso de uso responde lo suyo (AP-CU69-17)")
    void grupoCerradoNoPreguntaLaEtapa() throws Exception {
        when(consultas.condicionesDeIngreso(eq(GRUPO), any()))
                .thenReturn(Optional.of(new bo.aportaya.grupos.dominio.CondicionesDeIngreso(
                        GRUPO, "CONFORMADO", new BigDecimal("500.00"), 8, new BigDecimal("500.00"), "BOB")));
        when(enlacesDeGrupo.solicitar(eq(CODIGO), any(), any(), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(69, 17), "Este grupo ya inicio."));
        pedirPorEnlace()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-17"));
        verify(afuera, never()).etapaDe(any());
    }
}
