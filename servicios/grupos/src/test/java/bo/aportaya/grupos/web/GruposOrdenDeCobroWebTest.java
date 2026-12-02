package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import bo.aportaya.grupos.aplicacion.OrdenDeCobro;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * CU-137 · ADR-059 · El orden de cobro en el borde: el detalle trae el criterio y SOLO la calificacion de quien pregunta
 * (la que le entrega el caso de uso, ya filtrada por su participante), con importes como cadena de dos decimales; ningun
 * otro puntaje viaja. Y el sorteo retirado responde 410 {@code AP-CU60-13} sin efecto. Datos sinteticos.
 */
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
            bo.aportaya.grupos.aplicacion.CU64TraspasoPorSubasta.class,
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
class GruposOrdenDeCobroWebTest extends BaseDeDetalleYFirmaWeb {

    private static ConsultarDetalleDelGrupo.Detalle conOrden(OrdenDeCobro orden) {
        var d = unDetalle();
        return new ConsultarDetalleDelGrupo.Detalle(
                d.grupoId(),
                d.nombre(),
                "CONFORMADO",
                d.montoAporte(),
                d.moneda(),
                d.periodicidad(),
                2,
                2,
                false,
                false,
                false,
                d.reglamentoTexto(),
                d.reglamentoHash(),
                null,
                null,
                List.of(
                        new ConsultarDetalleDelGrupo.Integrante(1, CUPO, "Rosa Quispe", "FIRMADO", true, false, 2),
                        new ConsultarDetalleDelGrupo.Integrante(
                                2, UUID.randomUUID(), "Juan Mamani", "FIRMADO", false, true, 1)),
                null,
                2,
                false,
                orden);
    }

    @Test
    @DisplayName("CU-137 · 200: criterio CALIFICACION, el turno de todos y SOLO mi calificacion con sus factores")
    void ordenPorCalificacion() throws Exception {
        when(detalle.consultar(eq(GRUPO), any()))
                .thenReturn(conOrden(new OrdenDeCobro(
                        "CALIFICACION",
                        OffsetDateTime.parse("2026-12-02T14:00:00Z"),
                        new OrdenDeCobro.MiCalificacion(
                                1,
                                true,
                                new BigDecimal("698.3"),
                                "v1",
                                OffsetDateTime.parse("2026-11-30T12:00:00Z"),
                                List.of(new OrdenDeCobro.Factor("PUNTUALIDAD", new BigDecimal("-1.5")))))));

        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenDeCobro.criterio").value("CALIFICACION"))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.turno").value(1))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.puntaje").value("698.30"))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.factores[0].codigo")
                        .value("PUNTUALIDAD"))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.factores[0].contribucion")
                        .value("-1.50"))
                .andExpect(jsonPath("$.integrantes[0].turno").value(2))
                .andExpect(jsonPath("$.integrantes[1].turno").value(1))
                // Matriz de privacidad: ningun integrante trae puntaje ni calificacion propia del otro.
                .andExpect(jsonPath("$.integrantes[0].puntaje").doesNotExist())
                .andExpect(jsonPath("$.integrantes[1].puntaje").doesNotExist())
                .andExpect(jsonPath("$.integrantes[0].calificacion").doesNotExist())
                .andExpect(jsonPath("$.puedeSortear").value(false))
                .andExpect(jsonPath("$.sorteo").doesNotExist());
    }

    @Test
    @DisplayName("CU-137 · 200: sin historial el puntaje viaja nulo (no cero) y sin factores")
    void sinHistorial() throws Exception {
        when(detalle.consultar(eq(GRUPO), any()))
                .thenReturn(conOrden(new OrdenDeCobro(
                        "CALIFICACION",
                        OffsetDateTime.parse("2026-12-02T14:00:00Z"),
                        new OrdenDeCobro.MiCalificacion(2, false, null, null, null, List.of()))));

        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.ordenDeCobro.miCalificacion.tieneHistorial").value(false))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.puntaje").doesNotExist())
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion.factores.length()")
                        .value(0));
    }

    @Test
    @DisplayName("CU-137 · 200: un grupo sorteado antes dice SORTEO y no trae calificacion de nadie")
    void grupoSorteado() throws Exception {
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(conOrden(new OrdenDeCobro("SORTEO", null, null)));

        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenDeCobro.criterio").value("SORTEO"))
                .andExpect(jsonPath("$.ordenDeCobro.miCalificacion").doesNotExist());
    }

    @Test
    @DisplayName("CU-137 · antes de iniciar no hay ordenDeCobro; quien no integra el grupo no ve nada (AP-CU69-14)")
    void sinOrdenYAjeno() throws Exception {
        when(detalle.consultar(eq(GRUPO), any())).thenReturn(unDetalle());
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenDeCobro").doesNotExist());
        when(detalle.consultar(eq(GRUPO), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 14), "No sos integrante de este grupo."));
        mvc.perform(get("/grupos/{g}/detalle", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.ordenDeCobro").doesNotExist());
        mvc.perform(get("/grupos/{g}/detalle", GRUPO)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CU-60 · 410 AP-CU60-13: comprometer y revelar el sorteo se retiraron y no hacen nada")
    void sorteoRetirado() throws Exception {
        mvc.perform(post("/grupos/{g}/sorteo", GRUPO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU60-13"));
        mvc.perform(post("/grupos/{g}/sorteo/revelacion", GRUPO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"sorteoId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU60-13"));
        verifyNoInteractions(detalle, afuera);
    }
}
