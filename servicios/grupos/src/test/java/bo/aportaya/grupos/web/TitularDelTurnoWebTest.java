package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET /grupos/turnos/{id}/titular}: lo que {@code entregas} pregunta antes de pagar un turno. Productor del pacto
 * {@code grupos-entregas-titular-del-turno.json}. Solo con {@code SERVICIO_ENTREGAS} (regla 98.6).
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
@org.springframework.context.annotation.Import(RespuestasAOtrosServicios.class)
class TitularDelTurnoWebTest {

    private static final UUID TURNO = UUID.fromString("e19d0000-0000-4000-8000-000000000001");
    private static final UUID TITULAR = UUID.fromString("e19d0000-0000-4000-8000-000000000002");
    private static final String RUTA = "/grupos/turnos/{id}/titular";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private InvitacionesWeb invitaciones;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    @Test
    @DisplayName("correcto · entregas recibe el dueño del turno: solo ids, sin nombre ni alias")
    void conDueno() throws Exception {
        when(consultas.titularDelTurno(eq(TURNO), any())).thenReturn(Optional.of(Optional.of(TITULAR)));

        mvc.perform(get(RUTA, TURNO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_ENTREGAS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnoId").value(TURNO.toString()))
                .andExpect(jsonPath("$.tieneTitular").value(true))
                .andExpect(jsonPath("$.participanteId").value(TITULAR.toString()))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    @DisplayName("limite · un turno sin dueño es 200 y lo dice; un turno que no existe es 404 sin cuerpo")
    void sinDuenoEInexistente() throws Exception {
        when(consultas.titularDelTurno(eq(TURNO), any())).thenReturn(Optional.of(Optional.empty()));
        mvc.perform(get(RUTA, TURNO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_ENTREGAS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tieneTitular").value(false))
                .andExpect(jsonPath("$.participanteId").isEmpty());

        when(consultas.titularDelTurno(eq(TURNO), any())).thenReturn(Optional.empty());
        mvc.perform(get(RUTA, TURNO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_ENTREGAS")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "invalido · {0} con {1} pregunta el titular: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_GRUPOS",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void soloEntregas(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA, TURNO).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(RUTA, TURNO)).andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/turnos/no-es-un-uuid/titular")
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_ENTREGAS")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
