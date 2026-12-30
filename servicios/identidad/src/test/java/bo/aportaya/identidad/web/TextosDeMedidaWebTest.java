package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.RegistroDeMedida;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Matriz del contrato HTTP de CU-134 (ADR-043): camino feliz, validacion, 404 y permiso. */
// Las rutas de CU-134 son parte de IdentidadApi: las sirve IdentidadController (ver RutasDeParticipantes).
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class
        })
class TextosDeMedidaWebTest {

    private static final UUID EXPEDIENTE = UUID.randomUUID();
    private static final UUID PARTICIPANTE = UUID.randomUUID();
    private static final OffsetDateTime AHORA = OffsetDateTime.now();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExplicarMedida textos;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante consulta;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134GestionarMedida medidas;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134LiberarEntrega liberacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExportarPadron padron;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ResolverApelacion apelaciones;

    @Test
    @DisplayName(
            "textos: escribe quien propone y revisa quien decide; cada uno recibe 403 en lo del otro y la persona en los dos")
    void textosCadaUnoLoSuyo() throws Exception {
        when(textos.escribir(eq(EXPEDIENTE), any(), any())).thenReturn(vista("CAUTELAR"));
        when(textos.revisar(eq(EXPEDIENTE), eq(true), any(), any())).thenReturn(vista("CAUTELAR"));
        String hechos = "{\"relacionConCumplimiento\":\"NINGUNA\",\"texto\":\"" + "a".repeat(60) + "\"}";
        String revision = "{\"aprobado\":true}";

        enviar("hechos", hechos, "FRAUD_ANALYST", "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isOk());
        enviar("hechos/revision", revision, "RESPONSABLE_SEGURIDAD", "PARTICIPANTES_MEDIDA_DECIDIR")
                .andExpect(status().isOk());
        enviar("hechos", hechos, "RESPONSABLE_SEGURIDAD", "PARTICIPANTES_MEDIDA_DECIDIR")
                .andExpect(status().isForbidden());
        enviar("hechos/revision", revision, "FRAUD_ANALYST", "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isForbidden());
        enviar("hechos", hechos, "PARTICIPANTE", "PARTICIPANTE").andExpect(status().isForbidden());
        enviar("hechos/revision", revision, "PARTICIPANTE", "PARTICIPANTE").andExpect(status().isForbidden());
        enviar(
                        "hechos",
                        "{\"relacionConCumplimiento\":\"NINGUNA\",\"texto\":\"corto\"}",
                        "FRAUD_ANALYST",
                        "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isBadRequest());
        mvc.perform(post("/identidad/medidas-cuenta/{id}/hechos", EXPEDIENTE)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(hechos))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions enviar(
            String ruta, String cuerpo, String rol, String permiso) throws Exception {
        return mvc.perform(post("/identidad/medidas-cuenta/" + EXPEDIENTE + "/" + ruta)
                .with(Sesiones.como(rol, permiso))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static CU134GestionarMedida.Vista vista(String estado) {
        var e = new RegistroDeMedida.Expediente(
                EXPEDIENTE,
                PARTICIPANTE,
                UUID.randomUUID(),
                "CUENTA_COMPROMETIDA",
                "BLOQUEO_CAUTELAR",
                true,
                "Accesos anomalos",
                estado,
                "ACTIVO",
                UUID.randomUUID(),
                AHORA,
                null,
                null,
                null,
                null,
                null,
                null,
                AHORA.plusDays(90),
                AHORA.plusMonths(12),
                null,
                null);
        return new CU134GestionarMedida.Vista(
                e,
                List.of(new RegistroDeMedida.Hito(null, "CAUTELAR", null, AHORA)),
                Optional.empty(),
                "BLOQUEADO_SEGURIDAD",
                List.of());
    }
}
