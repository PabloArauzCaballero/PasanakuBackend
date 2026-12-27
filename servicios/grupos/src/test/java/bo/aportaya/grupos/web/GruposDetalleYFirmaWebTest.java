package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** CU-69 · el detalle del grupo y la firma del reglamento en el borde (2026-10-20). Datos sinteticos. */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
            "aportaya.grupos.admision.humana-obligatoria=false",
            "aportaya.grupos.inicio.porcentaje=75",
        })
@Import(IntegrantesDelGrupo.class)
@MockitoBean(
        types = {
            CanjearInvitacion.class,
            CU20CrearGrupo.class,
            CU59CalcularPlazo.class,
            CU64TraspasarCupo.class,
            CU65Retirarse.class,
            CU68Postular.class,
            CU68AceptarIngreso.class,
            InvitacionesWeb.class,
            AdmisionDelGrupo.class,
            CU69Invitar.class,
            RespuestasAOtrosServicios.class,
            CU69EnlaceDeGrupo.class,
            Consultas.class,
            GruposDeBackoffice.class,
            bo.aportaya.grupos.aplicacion.CU69IniciarGrupo.class
        })
class GruposDetalleYFirmaWebTest extends BaseDeDetalleYFirmaWeb {

    @Test
    @DisplayName("CU-69 · 200: el detalle trae una fila por cupo con nombre y estado, sin telefono ni correo")
    void detalleDelGrupo() throws Exception {
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(unDetalle());
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montoAporte").value("500.00"))
                .andExpect(jsonPath("$.debeFirmar").value(true))
                .andExpect(jsonPath("$.reglamento.hash").value(HASH))
                .andExpect(jsonPath("$.integrantes.length()").value(2))
                .andExpect(jsonPath("$.integrantes[0].nombre").value("Rosa Quispe"))
                .andExpect(jsonPath("$.integrantes[0].estado").value("FIRMADO"))
                .andExpect(jsonPath("$.integrantes[1].soyYo").value(true))
                .andExpect(jsonPath("$.integrantes[0].telefono").doesNotExist())
                .andExpect(jsonPath("$.integrantes[0].correo").doesNotExist());
    }

    /** El organizador de un grupo de 10 que pide MEDIA, con {@code firmados} OCUPADO y {@code reservados} sin firmar. */
    private static ConsultarDetalleDelGrupo.Detalle paraIniciar(int firmados, int reservados) {
        return paraIniciar(firmados, reservados, false);
    }

    private static ConsultarDetalleDelGrupo.Detalle paraIniciar(int firmados, int reservados, boolean iniciado) {
        var d = unDetalle();
        return new ConsultarDetalleDelGrupo.Detalle(
                d.grupoId(),
                d.nombre(),
                d.estado(),
                d.montoAporte(),
                d.moneda(),
                d.periodicidad(),
                10,
                firmados + reservados,
                true,
                false,
                d.reglamentoTexto(),
                d.reglamentoHash(),
                null,
                null,
                d.integrantes(),
                new ConsultarDetalleDelGrupo.Inicio(new BigDecimal("500.00"), firmados, reservados, iniciado));
    }

    @Test
    @DisplayName("CU-69 · 200 (2026-10-30): minimoParaIniciar, puedoIniciar y la etapa minima por su codigo")
    void detalleConInicioYEtapa() throws Exception {
        org.mockito.Mockito.when(afuera.catalogoDeEtapas()).thenReturn(java.util.Optional.of(EtapasDePrueba.CATALOGO));
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(paraIniciar(8, 0));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minimoParaIniciar").value(8))
                .andExpect(jsonPath("$.puedoIniciar").value(true))
                .andExpect(jsonPath("$.traspasoDisponible").value(false))
                .andExpect(jsonPath("$.etapaMinima").value("MEDIA"));

        when(detalle.traspasoDisponible()).thenReturn(true);
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(paraIniciar(7, 0));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(jsonPath("$.traspasoDisponible").value(true))
                .andExpect(jsonPath("$.puedoIniciar").value(false));
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(paraIniciar(8, 1));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(jsonPath("$.puedoIniciar").value(false));
    }

    @Test
    @DisplayName("CU-69 · 200: dice si el grupo ya empezo, que el estado solo no lo dice")
    void detalleDeUnoIniciado() throws Exception {
        for (boolean iniciado : new boolean[] {true, false}) {
            when(detalle.consultar(eq(GRUPO), any())).thenReturn(paraIniciar(10, 0, iniciado));
            mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.iniciado").value(iniciado));
        }
    }

    @Test
    @DisplayName("CU-69 · 200: sin respuesta de transparencia el detalle sale igual, sin etapaMinima")
    void detalleSinTransparencia() throws Exception {
        org.mockito.Mockito.when(afuera.catalogoDeEtapas()).thenReturn(java.util.Optional.empty());
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(paraIniciar(8, 0));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minimoParaIniciar").value(8))
                .andExpect(jsonPath("$.etapaMinima").doesNotExist());
    }

    @Test
    @DisplayName("CU-69 · 422: quien no integra el grupo no ve su detalle ni hace preguntar la etapa de nadie")
    void ajenoNoVeElDetalle() throws Exception {
        when(detalle.consultar(eq(GRUPO), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 14), "No sos integrante de este grupo."));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-14"))
                .andExpect(jsonPath("$.integrantes").doesNotExist());
        verifyNoInteractions(afuera);
    }

    /** La que la lista da para transferirle a Rosa (CU-12). */
    private static final UUID PARTICIPACION = UUID.fromString("d1590000-0000-4000-8000-000000000001");

    /** Un grupo con dos ocupantes y un cupo libre, para la etapa por integrante (2026-10-30). */
    private static ConsultarDetalleDelGrupo.Detalle conOcupantes(UUID rosa, UUID juan, boolean pendiente) {
        var d = unDetalle();
        return new ConsultarDetalleDelGrupo.Detalle(
                d.grupoId(),
                d.nombre(),
                "CONFORMADO",
                d.montoAporte(),
                d.moneda(),
                d.periodicidad(),
                3,
                2,
                false,
                false,
                d.reglamentoTexto(),
                d.reglamentoHash(),
                null,
                null,
                List.of(
                        new ConsultarDetalleDelGrupo.Integrante(
                                1, CUPO, rosa, "Rosa Quispe", "FIRMADO", true, false, 1, PARTICIPACION),
                        new ConsultarDetalleDelGrupo.Integrante(
                                2, UUID.randomUUID(), juan, "Juan Mamani", "FIRMADO", false, true, 2, null),
                        new ConsultarDetalleDelGrupo.Integrante(
                                3, UUID.randomUUID(), null, null, "LIBRE", false, false, null, null)),
                null,
                2,
                pendiente,
                null);
    }

    @Test
    @DisplayName("CU-69 · 200 (2026-10-30): cada ocupante con su etapa (codigo y nombre, nunca el puntaje), "
            + "en UNA consulta; el cupo libre sin etapa")
    void etapaDeCadaIntegrante() throws Exception {
        UUID rosa = UUID.randomUUID();
        UUID juan = UUID.randomUUID();
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(conOcupantes(rosa, juan, false));
        when(afuera.etapasDe(any()))
                .thenReturn(java.util.Optional.of(java.util.Map.of(
                        rosa, new bo.aportaya.grupos.dominio.Etapas.Visible("MEDIA", "Etapa 1 · Media"),
                        juan, new bo.aportaya.grupos.dominio.Etapas.Visible("BAJA", "En recuperacion"))));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.integrantes[0].etapa.codigo").value("MEDIA"))
                .andExpect(jsonPath("$.integrantes[0].etapa.nombre").value("Etapa 1 · Media"))
                .andExpect(jsonPath("$.integrantes[0].etapa.puntaje").doesNotExist())
                .andExpect(jsonPath("$.integrantes[0].etapa.desde").doesNotExist())
                .andExpect(jsonPath("$.integrantes[1].etapa.codigo").value("BAJA"))
                .andExpect(jsonPath("$.integrantes[2].etapa").doesNotExist());
        org.mockito.Mockito.verify(afuera, org.mockito.Mockito.times(1))
                .etapasDe(org.mockito.ArgumentMatchers.argThat(
                        pedidos -> List.copyOf(pedidos).equals(List.of(rosa, juan))));
        org.mockito.Mockito.verify(afuera, org.mockito.Mockito.never()).etapaDe(any());
        org.mockito.Mockito.verify(afuera, org.mockito.Mockito.never()).reputacion(any());
    }

    @Test
    @DisplayName("CU-69 · 200 (2026-10-30): transparencia no contesta → el detalle sale igual, sin etapas")
    void detalleSinEtapasSiTransparenciaNoContesta() throws Exception {
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(conOcupantes(UUID.randomUUID(), UUID.randomUUID(), true));
        when(afuera.etapasDe(any())).thenReturn(java.util.Optional.empty());
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.integrantes.length()").value(3))
                .andExpect(jsonPath("$.integrantes[0].participanteId").value(PARTICIPACION.toString()))
                .andExpect(jsonPath("$.integrantes[1].participanteId").doesNotExist())
                .andExpect(jsonPath("$.integrantes[2].participanteId").doesNotExist())
                .andExpect(jsonPath("$.integrantes[0].etapa").doesNotExist())
                .andExpect(jsonPath("$.integrantes[1].etapa").doesNotExist())
                // La version vigente y si me falta aceptarla.
                .andExpect(jsonPath("$.reglamentoPendienteDeAceptar").value(true))
                .andExpect(jsonPath("$.reglamento.hash").value(HASH))
                .andExpect(jsonPath("$.reglamento.version").value(2));
    }
}
