package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-18 · la cuenta bancaria a la que sale el dinero.
 *
 * <p>Dos afirmaciones que solo existen en la respuesta HTTP.
 *
 * <p><b>El número de cuenta no vuelve nunca.</b> Entra en claro para derivar el
 * enmascarado y el hash, y de ahí no sale: ni en el cuerpo de éxito, ni en el del
 * error. Una cuenta completa en una respuesta es una cuenta completa en el registro del
 * navegador, en la traza y en la bitácora del gateway.
 *
 * <p><b>La titularidad se comprueba ANTES de la transacción.</b> Es una llamada de red
 * y meterla adentro violaría el invariante 6. Que el caso de uso no se toque cuando el
 * titular no coincide es lo que prueba que ese orden se respeta.
 */
@PruebaWeb(CuentasBancariasController.class)
class CuentasBancariasControllerWebTest {

    private static final UUID CUENTA = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final String EN_CLARO = "1234567890123456";

    private static final String CUERPO =
            """
            {"tipoCuenta":"AHORRO","entidadFinanciera":"Banco Nacional",
             "numeroCuenta":"1234567890123456",
             "titularNombre":"Bruno Prueba","titularDocumento":"1234567","moneda":"BOB"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private TitularDeLaBilletera titular;

    /** P-25: el controlador lo inyecta; aca no se ejercita (ver {@code VerificacionPorOperadorWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador verificacionPorOperador;

    /** CORR-A H2: el controlador los inyecta; aca no se ejercitan (ver {@code CuentaDeCobroWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro consultarMiCuentaDeCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba verificacionDeCuentaDePrueba;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir porDecidir;

    private org.springframework.test.web.servlet.ResultActions registrar(String cuerpo) throws Exception {
        return mvc.perform(post("/cuentas-bancarias")
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Nested
    @DisplayName("POST /cuentas-bancarias — registrar")
    class Registrar {

        @Test
        @DisplayName("CU-18 · 201 con el número ENMASCARADO, y el número en claro no vuelve")
        void caminoFeliz() throws Exception {
            when(titular.esElMismo(any(), any(), any())).thenReturn(true);
            when(confirmadas.registrar(any(), any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.SalidaRegistro(
                            CUENTA, "****3456", "PENDIENTE", true, "Banco"));

            String cuerpo = registrar(CUERPO)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.cuentaId").value(CUENTA.toString()))
                    .andExpect(jsonPath("$.numeroEnmascarado").value("****3456"))
                    .andExpect(jsonPath("$.esNueva").value(true))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            org.assertj.core.api.Assertions.assertThat(cuerpo)
                    .as("el numero en claro salio en la respuesta")
                    .doesNotContain(EN_CLARO);
        }

        @Test
        @DisplayName(
                "B-33 · durante CU-18 el MDC no lleva datos de la persona: ni entidad, ni numero, ni titular (90.2.1)")
        void elMdcNoLlevaDatosDeLaPersona() throws Exception {
            when(titular.esElMismo(any(), any(), any())).thenReturn(true);
            var visto = new java.util.concurrent.atomic.AtomicReference<java.util.Map<String, String>>();
            when(confirmadas.registrar(any(), any(), any())).thenAnswer(invocacion -> {
                visto.set(org.slf4j.MDC.getCopyOfContextMap());
                return new CU18RegistrarCuentaDestino.SalidaRegistro(CUENTA, "****3456", "PENDIENTE", true, "Banco");
            });

            registrar(CUERPO).andExpect(status().isCreated());

            org.assertj.core.api.Assertions.assertThat(visto.get()).isNotNull();
            org.assertj.core.api.Assertions.assertThat(
                            String.join("|", visto.get().values()))
                    .as("el MDC termina en cada linea de log")
                    .doesNotContain("Banco Nacional")
                    .doesNotContain(EN_CLARO)
                    .doesNotContain("Bruno Prueba")
                    .doesNotContain("1234567");
        }

        @Test
        @DisplayName("CU-18 · 200 cuando la cuenta ya estaba registrada: reintentar no duplica")
        void reintento() throws Exception {
            when(titular.esElMismo(any(), any(), any())).thenReturn(true);
            when(confirmadas.registrar(any(), any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.SalidaRegistro(
                            CUENTA, "****3456", "PENDIENTE", false, "Banco"));

            registrar(CUERPO)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esNueva").value(false));
        }

        @Test
        @DisplayName(
                "CU-18 · AP-CU18-21: si no se pudo comprobar el titular, 503 para reintentar y no se toca la cuenta")
        void titularSinComprobar() throws Exception {
            var sinComprobar = new ServicioNoDisponible(CodigoError.de(18, 18), "No pudimos comprobar el titular.", 60);
            when(titular.esElMismo(any(), any(), any())).thenThrow(sinComprobar);

            registrar(CUERPO)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.codigo").value("AP-CU18-21"));
            verify(cu18, never()).registrar(any(), any());
        }

        @Test
        @DisplayName("CU-18 · AP-CU18-01: si el titular no coincide, el caso de uso NO se toca")
        void titularQueNoCoincide() throws Exception {
            when(titular.esElMismo(any(), any(), any())).thenReturn(false);

            String cuerpo = registrar(CUERPO)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU18-01"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            // La comprobacion es una llamada de red y va ANTES de la transaccion
            // (invariante 6). Que el caso de uso no se haya tocado es lo que lo prueba.
            verify(confirmadas, never()).registrar(any(), any(), any());
            // Y el error tampoco puede contar el numero ni el documento del titular.
            org.assertj.core.api.Assertions.assertThat(cuerpo)
                    .doesNotContain(EN_CLARO)
                    .doesNotContain("1234567");
        }

        @Test
        @DisplayName("CU-18 · el nombre y el documento llegan al caso de uso tal como se comprobaron")
        void loQueLlegaAlCasoDeUso() throws Exception {
            when(titular.esElMismo(any(), any(), any())).thenReturn(true);
            when(confirmadas.registrar(any(), any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.SalidaRegistro(
                            CUENTA, "****3456", "PENDIENTE", true, "Banco"));

            registrar(CUERPO).andExpect(status().isCreated());

            var capturada = ArgumentCaptor.forClass(CU18RegistrarCuentaDestino.EntradaRegistro.class);
            verify(confirmadas).registrar(capturada.capture(), any(), any());
            var entrada = capturada.getValue();

            org.assertj.core.api.Assertions.assertThat(entrada.tipoCuenta()).isEqualTo("AHORRO");
            org.assertj.core.api.Assertions.assertThat(entrada.entidadFinanciera())
                    .isEqualTo("Banco Nacional");
            org.assertj.core.api.Assertions.assertThat(entrada.moneda()).isEqualTo("BOB");
        }

        @Test
        @DisplayName("CU-18 · 400: un tipo de cuenta que el contrato no enumera")
        void tipoDeCuentaFueraDelContrato() throws Exception {
            registrar(CUERPO.replace("AHORRO", "COLCHON")).andExpect(status().isBadRequest());
            verifyNoInteractions(confirmadas);
            verifyNoInteractions(titular);
        }

        @Test
        @DisplayName("CU-18 · 400: un número de cuenta más corto que el mínimo del contrato")
        void numeroDemasiadoCorto() throws Exception {
            registrar(CUERPO.replace(EN_CLARO, "123")).andExpect(status().isBadRequest());
            verifyNoInteractions(confirmadas);
        }

        @Test
        @DisplayName("CU-18 · 400: un numeroCifrado del cliente se rechaza; el cifrado lo hace el servidor (SEG-007)")
        void rechazaElCifradoDelCliente() throws Exception {
            registrar(CUERPO.replace("\"numeroCuenta\":", "\"numeroCifrado\":\"enc:v1:otro-numero\",\"numeroCuenta\":"))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(confirmadas);
            verifyNoInteractions(titular);
        }
    }

    @Nested
    @DisplayName("El enfriamiento y la cuenta principal")
    class Disponibilidad {

        @Test
        @DisplayName("CU-18 · 200 con lo que falta del enfriamiento, en segundos")
        void enfriamientoEnCurso() throws Exception {
            when(cu18.disponibilidad(any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.Disponibilidad(
                            false, Duration.ofHours(6), "en enfriamiento desde la verificacion"));

            mvc.perform(get("/cuentas-bancarias/{id}/disponibilidad", CUENTA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.disponible").value(false))
                    // En segundos y no en texto: el cliente tiene que poder mostrar
                    // cuanto falta sin interpretar una frase.
                    .andExpect(jsonPath("$.restanteSegundos").value(21600))
                    .andExpect(jsonPath("$.motivo").exists());
        }

        @Test
        @DisplayName("CU-18 · una cuenta ya disponible informa cero segundos restantes")
        void yaDisponible() throws Exception {
            when(cu18.disponibilidad(any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.Disponibilidad(true, Duration.ZERO, null));

            mvc.perform(get("/cuentas-bancarias/{id}/disponibilidad", CUENTA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.disponible").value(true))
                    .andExpect(jsonPath("$.restanteSegundos").value(0));
        }

        @Test
        @DisplayName(
                "CU-18 · pedir la verificacion devuelve el estado de la cuenta (PENDIENTE): el titular no la verifica")
        void verificar() throws Exception {
            when(cu18.verificar(any(), any(), any()))
                    .thenReturn(new CU18RegistrarCuentaDestino.SalidaVerificacion(CUENTA, "PENDIENTE", null, true));

            mvc.perform(post("/cuentas-bancarias/{id}/verificacion", CUENTA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"metodo\":\"MICRODEPOSITO\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.esNueva").value(true));
        }

        @Test
        @DisplayName(
                "CU-18 · R10-02: un metodo que CU-18 no define (DECLARACION_TITULAR) es 400 y no llega al caso de uso")
        void metodoNoDefinido() throws Exception {
            mvc.perform(post("/cuentas-bancarias/{id}/verificacion", CUENTA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"metodo\":\"DECLARACION_TITULAR\"}"))
                    .andExpect(status().isBadRequest());
            org.mockito.Mockito.verifyNoInteractions(confirmadas);
        }

        @Test
        @DisplayName("CU-18 · designar principal contesta si quedó designada, y nada más")
        void designarPrincipal() throws Exception {
            when(confirmadas.designarPrincipal(any(), any(), any())).thenReturn(true);

            mvc.perform(post("/cuentas-bancarias/{id}/principal", CUENTA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.designada").value(true));
        }
    }
}
