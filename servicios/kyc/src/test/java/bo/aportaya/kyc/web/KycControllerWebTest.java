package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import bo.aportaya.kyc.dominio.ResumenDeDocumento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H4.S3.M4 (AMB-F5, AMB-F11) · las cuatro operaciones INTERNAS {@code /kyc/...}: solo las llama identidad con su
 * credencial de servicio ({@code SERVICIO_IDENTIDAD}). Matriz negativa para cada una: sin token 401; otro servicio,
 * un participante o un operador de backoffice 403, antes de tocar el caso de uso. Y el contrato de cada respuesta:
 * 201/200 del alta, 422 AP-CU01-03 con su campo, 204 del borrado, y ningun numero de documento en la salida.
 */
@PruebaWeb(KycController.class)
class KycControllerWebTest {

    private static final UUID USUARIO = UUID.fromString("dddddddd-0000-4000-8000-0000000000c1");
    private static final String HASH = "a".repeat(64);
    private static final String DOCUMENTO_DEL_ALTA = "{\"tipo\":\"CI\",\"hashNumero\":\"" + HASH
            + "\",\"numeroCifrado\":\"cifrado:" + HASH + "\",\"paisEmision\":\"BO\",\"lugarExpedicion\":\"LP\","
            + "\"fechaExpiracion\":\"2031-01-15\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.ControlDeHuellas controlDeHuellas;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumento comparacion;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas comparacionDeListas;

    @MockitoBean
    private DocumentosDelAlta documentos;

    @MockitoBean
    private BorradoresDelAlta borradores;

    /** La lectura de R-UIF-09 (otra operacion del mismo controlador); aca no se usa. */
    @MockitoBean
    private LecturasDelExpediente lecturas;

    static MockHttpServletRequestBuilder[] lasCuatro() {
        return new MockHttpServletRequestBuilder[] {
            post("/kyc/documentos/disponibilidad")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"hashNumero\":\"" + HASH + "\"}"),
            post("/kyc/altas/{id}/documento", USUARIO)
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(DOCUMENTO_DEL_ALTA),
            post("/kyc/borradores/consulta")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"correo\":\"persona@example.test\"}"),
            post("/kyc/borradores/eliminacion")
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"correo\":\"persona@example.test\"}")
        };
    }

    @ParameterizedTest(name = "rechaza: sin token es 401 (operacion {0})")
    @ValueSource(ints = {0, 1, 2, 3})
    void sinTokenEs401(int operacion) throws Exception {
        mvc.perform(lasCuatro()[operacion]).andExpect(status().isUnauthorized());
        verifyNoInteractions(documentos, borradores);
    }

    @ParameterizedTest(name = "rechaza: cualquier sesion que no sea SERVICIO_IDENTIDAD es 403 (operacion {0})")
    @ValueSource(ints = {0, 1, 2, 3})
    void otraSesionEs403(int operacion) throws Exception {
        for (RequestPostProcessor sesion : new RequestPostProcessor[] {
            Sesiones.como("SERVICIO_ENTREGAS"),
            Sesiones.como("SERVICIO_KYC"),
            Sesiones.como("PARTICIPANTE", "BILLETERA_VER"),
            Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER", "DATOS_SENSIBLES_LEER"),
            Sesiones.sinPermisos()
        }) {
            mvc.perform(lasCuatro()[operacion].with(sesion)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(documentos, borradores);
    }

    @Test
    @DisplayName("disponibilidad: identidad pregunta por el hash y recibe solo si/no")
    void disponibilidad() throws Exception {
        UUID excepto = UUID.randomUUID();
        UUID titular = UUID.randomUUID();
        when(documentos.disponibilidad(eq(HASH), eq("SC"), eq(excepto), any()))
                .thenReturn(new bo.aportaya.kyc.aplicacion.DocumentosDelAlta.Disponibilidad(false, titular));

        String cuerpo = mvc.perform(post("/kyc/documentos/disponibilidad")
                        .with(Sesiones.como("SERVICIO_IDENTIDAD"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hashNumero\":\"" + HASH + "\",\"lugarExpedicion\":\"SC\",\"exceptoUsuarioId\":\""
                                + excepto + "\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        // F1.L4.M13 (aditivo): quien lo tiene, solo para que identidad le avise; ningun dato mas.
        assertThat(cuerpo).isEqualTo("{\"disponible\":false,\"titularId\":\"" + titular + "\"}");
    }

    @Test
    @DisplayName("disponibilidad: libre trae titularId nulo")
    void disponibilidadLibreSinTitular() throws Exception {
        when(documentos.disponibilidad(eq(HASH), any(), any(), any()))
                .thenReturn(new bo.aportaya.kyc.aplicacion.DocumentosDelAlta.Disponibilidad(true, null));

        String cuerpo = mvc.perform(post("/kyc/documentos/disponibilidad")
                        .with(Sesiones.como("SERVICIO_IDENTIDAD"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hashNumero\":\"" + HASH + "\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).isEqualTo("{\"disponible\":true,\"titularId\":null}");
    }

    @Test
    @DisplayName("disponibilidad: un hash que no es SHA-256 hex es 400 y no llega al caso de uso")
    void hashMalFormado() throws Exception {
        mvc.perform(post("/kyc/documentos/disponibilidad")
                        .with(Sesiones.como("SERVICIO_IDENTIDAD"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hashNumero\":\"1234567\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(documentos);
    }

    @Test
    @DisplayName(
            "alta: 201 cuando abre la verificacion, 200 con la misma en el reintento, 422 AP-CU01-03 si es de otro")
    void documentoDelAlta() throws Exception {
        UUID verificacion = UUID.randomUUID();
        when(documentos.registrar(eq(USUARIO), any(), eq("cifrado:" + HASH), any()))
                .thenReturn(new DocumentosDelAlta.Registro(verificacion, true))
                .thenReturn(new DocumentosDelAlta.Registro(verificacion, false))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(1, 3), "Ya hay una cuenta con ese documento.", Map.of("campo", "documento")));

        mvc.perform(lasCuatro()[1].with(Sesiones.como("SERVICIO_IDENTIDAD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificacionId").value(verificacion.toString()));
        mvc.perform(lasCuatro()[1].with(Sesiones.como("SERVICIO_IDENTIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificacionId").value(verificacion.toString()));
        mvc.perform(lasCuatro()[1].with(Sesiones.como("SERVICIO_IDENTIDAD")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-03"))
                .andExpect(jsonPath("$.detalle.campo").value("documento"));
    }

    @Test
    @DisplayName("borrador: devuelve el borrador vigente y el documento sin numero; el correo viaja en el cuerpo")
    void consultaDelBorrador() throws Exception {
        var borrador = new BorradorOnboardingDatos(
                "persona@example.test",
                null,
                "Ana",
                "Quispe",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "datos");
        when(borradores.loDelAlta(eq("persona@example.test"), eq(USUARIO), any()))
                .thenReturn(new BorradoresDelAlta.LoDelAlta(
                        Optional.of(borrador),
                        Optional.of(new ResumenDeDocumento("CI", "LP", LocalDate.of(2031, 1, 15)))));

        mvc.perform(post("/kyc/borradores/consulta")
                        .with(Sesiones.como("SERVICIO_IDENTIDAD"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"persona@example.test\",\"usuarioId\":\"" + USUARIO + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.borrador.nombres").value("Ana"))
                .andExpect(jsonPath("$.documento.tipo").value("CI"))
                .andExpect(jsonPath("$.documento.fechaExpiracion").value("2031-01-15"))
                .andExpect(jsonPath("$.documento.numero").doesNotExist());
    }

    @Test
    @DisplayName("borrador: sin borrador ni documento la respuesta es un objeto vacio, no un 404")
    void consultaSinNada() throws Exception {
        when(borradores.loDelAlta(any(), any(), any()))
                .thenReturn(new BorradoresDelAlta.LoDelAlta(Optional.empty(), Optional.empty()));

        mvc.perform(lasCuatro()[2].with(Sesiones.como("SERVICIO_IDENTIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.borrador").doesNotExist())
                .andExpect(jsonPath("$.documento").doesNotExist());
    }

    @Test
    @DisplayName("borrador: eliminar es 204, tambien cuando no habia nada")
    void eliminarBorrador() throws Exception {
        mvc.perform(lasCuatro()[3].with(Sesiones.como("SERVICIO_IDENTIDAD"))).andExpect(status().isNoContent());
        verify(borradores).eliminar(eq("persona@example.test"), any());
    }
}
