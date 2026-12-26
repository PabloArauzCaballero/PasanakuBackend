package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import bo.aportaya.publicidad.socios.infraestructura.CribadoPorHttp;
import bo.aportaya.publicidad.socios.infraestructura.CuentaDelNegocioPorHttp;
import bo.aportaya.publicidad.socios.infraestructura.KycPorHttp;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M3–M5 · los tres adaptadores HTTP de CU-143 contra un servidor de verdad ({@link ServidorHttpDePrueba}, doble
 * declarado de identidad, cumplimiento y nucleo), en los tres niveles de cada contrato: CORRECTO (la respuesta valida,
 * con la identidad de SERVICIO y la misma clave), LIMITE (404 = no existe / sin cuenta; VENCIDO cuenta como RECHAZADO)
 * e INVALIDO (5xx, cuerpo de otra persona, enumerado desconocido, sin credencial y el dependido que no responde dentro
 * del timeout → NO_DISPONIBLE / vacio). Verificado contra el doble: falta contra los servicios reales (REPORTE).
 */
class ClientesDelExpedientePorHttpTest {

    static final UUID USUARIO = UUID.fromString("5a000000-0000-4000-8000-0000000000e1");
    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000e2");
    static final UUID CRIBADO = UUID.fromString("5a000000-0000-4000-8000-0000000000e3");
    static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");

    static KycPorHttp kyc(ServidorHttpDePrueba s, CredencialDeServicio c) {
        return new KycPorHttp(ServidorHttpDePrueba.cliente(), s.url(), ConfiguracionDeCircuito.porOmision(), c);
    }

    static CribadoPorHttp cribado(ServidorHttpDePrueba s) {
        return new CribadoPorHttp(
                ServidorHttpDePrueba.cliente(), s.url(), ConfiguracionDeCircuito.porOmision(), SERVICIO);
    }

    static CuentaDelNegocioPorHttp cuenta(ServidorHttpDePrueba s) {
        return new CuentaDelNegocioPorHttp(
                ServidorHttpDePrueba.cliente(), s.url(), ConfiguracionDeCircuito.porOmision(), SERVICIO);
    }

    // ------------------------------------------------------------------ identidad.consultarNivelKyc

    @Test
    @DisplayName("KYC correcto: el nivel del usuario pedido, con la identidad de servicio")
    void kycCorrecto() throws Exception {
        try (var s =
                new ServidorHttpDePrueba(200, "[{\"usuarioId\":\"" + USUARIO + "\",\"nivelKyc\":\"INTERMEDIO\"}]", 0)) {
            var n = kyc(s, SERVICIO).nivelDe(USUARIO);
            assertThat(n.desenlace()).isEqualTo(KycDeIdentidad.Desenlace.LEIDO);
            assertThat(n.nivel()).isEqualTo("INTERMEDIO");
            assertThat(s.autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
            assertThat(s.ruta.get()).isEqualTo("/usuarios-de-socio/consulta");
        }
    }

    @Test
    @DisplayName("KYC límite: una lista vacía es «no existe», no «caído»")
    void kycInexistente() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "[]", 0)) {
            assertThat(kyc(s, SERVICIO).nivelDe(USUARIO).desenlace()).isEqualTo(KycDeIdentidad.Desenlace.INEXISTENTE);
        }
    }

    @Test
    @DisplayName(
            "KYC inválido: 500, otra persona, nivel desconocido, sin credencial o sin respuesta a tiempo → NO_DISPONIBLE")
    void kycInvalido() throws Exception {
        try (var s = new ServidorHttpDePrueba(500, "{}", 0)) {
            assertThat(kyc(s, SERVICIO).nivelDe(USUARIO).desenlace()).isEqualTo(KycDeIdentidad.Desenlace.NO_DISPONIBLE);
        }
        try (var s = new ServidorHttpDePrueba(
                200, "[{\"usuarioId\":\"" + UUID.randomUUID() + "\",\"nivelKyc\":\"COMPLETO\"}]", 0)) {
            assertThat(kyc(s, SERVICIO).nivelDe(USUARIO).desenlace()).isEqualTo(KycDeIdentidad.Desenlace.NO_DISPONIBLE);
        }
        try (var s =
                new ServidorHttpDePrueba(200, "[{\"usuarioId\":\"" + USUARIO + "\",\"nivelKyc\":\"SUPREMO\"}]", 0)) {
            assertThat(kyc(s, SERVICIO).nivelDe(USUARIO).desenlace()).isEqualTo(KycDeIdentidad.Desenlace.NO_DISPONIBLE);
        }
        try (var s = new ServidorHttpDePrueba(200, "{}", 0)) {
            assertThat(kyc(s, CredencialDeServicio.ninguna()).nivelDe(USUARIO).desenlace())
                    .isEqualTo(KycDeIdentidad.Desenlace.NO_DISPONIBLE);
        }
        try (var s = new ServidorHttpDePrueba(
                200, "[{\"usuarioId\":\"" + USUARIO + "\",\"nivelKyc\":\"COMPLETO\"}]", 1500)) {
            assertThat(kyc(s, SERVICIO).nivelDe(USUARIO).desenlace()).isEqualTo(KycDeIdentidad.Desenlace.NO_DISPONIBLE);
        }
    }

    // ------------------------------------------------------------------ cumplimiento.cribarContraparte

    @Test
    @DisplayName("cribado sin la marca de listas simuladas (límite): no se da por real, se toma como simulado")
    void cribadoSinMarca() throws Exception {
        String r = "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + SOCIO
                + "\",\"resultado\":\"SIN_COINCIDENCIA\"}";
        try (var s = new ServidorHttpDePrueba(201, r, 0)) {
            var c = cribado(s)
                    .cribar(new CribadoDeCumplimiento.Pedido(SOCIO, "Comercio", "1234567", null, null), "clave-2");
            assertThat(c).contains(new CribadoDeCumplimiento.Cribado(CRIBADO, "SIN_COINCIDENCIA", true));
        }
    }

    @Test
    @DisplayName(
            "cribado correcto: manda la misma clave, razón social y NIT en el cuerpo (no en la URL) y lee el resultado")
    void cribadoCorrecto() throws Exception {
        String r = "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + SOCIO
                + "\",\"resultado\":\"COINCIDENCIA_POTENCIAL\",\"listasSimuladas\":false}";
        try (var s = new ServidorHttpDePrueba(201, r, 0)) {
            var c = cribado(s)
                    .cribar(
                            new CribadoDeCumplimiento.Pedido(
                                    SOCIO,
                                    "Comercio de prueba",
                                    "1234567",
                                    new CribadoDeCumplimiento.Representante(USUARIO, "Persona Sintetica"),
                                    null),
                            "clave-1");
            assertThat(c).contains(new CribadoDeCumplimiento.Cribado(CRIBADO, "COINCIDENCIA_POTENCIAL", false));
            assertThat(s.clave.get()).isEqualTo("clave-1");
            assertThat(s.ruta.get()).isEqualTo("/cribados");
            assertThat(s.cuerpoRecibido.get()).contains("\"nit\":\"1234567\"").contains("PERSONA_JURIDICA");
            // Sin el nombre, cumplimiento rechaza el cribado (AP-CU143-12): asi fallaban todos (E7, C3).
            assertThat(s.cuerpoRecibido.get())
                    .contains("\"representanteNombre\":\"Persona Sintetica\"")
                    .contains("\"representanteUsuarioId\":\"" + USUARIO + "\"");
        }
    }

    @Test
    @DisplayName(
            "cribado límite: DESCARTADA es un resultado válido; inválido: otro socio, resultado desconocido, 500 o timeout → vacío")
    void cribadoBordes() throws Exception {
        var pedido = new CribadoDeCumplimiento.Pedido(
                SOCIO,
                "Comercio de prueba",
                "1234567",
                null,
                new CribadoDeCumplimiento.Beneficiario("Persona Sintetica", "1000001"));
        try (var s = new ServidorHttpDePrueba(
                200,
                "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + SOCIO + "\",\"resultado\":\"DESCARTADA\"}",
                0)) {
            assertThat(cribado(s).cribar(pedido, "k")).isPresent();
            assertThat(s.cuerpoRecibido.get()).doesNotContain("representante");
        }
        try (var s = new ServidorHttpDePrueba(
                200,
                "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + UUID.randomUUID()
                        + "\",\"resultado\":\"SIN_COINCIDENCIA\"}",
                0)) {
            assertThat(cribado(s).cribar(pedido, "k")).isEmpty();
        }
        try (var s = new ServidorHttpDePrueba(
                200,
                "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + SOCIO + "\",\"resultado\":\"QUIZAS\"}",
                0)) {
            assertThat(cribado(s).cribar(pedido, "k")).isEmpty();
        }
        try (var s = new ServidorHttpDePrueba(503, "{}", 0)) {
            assertThat(cribado(s).cribar(pedido, "k")).isEmpty();
        }
        try (var s = new ServidorHttpDePrueba(
                200,
                "{\"cribadoId\":\"" + CRIBADO + "\",\"referenciaId\":\"" + SOCIO + "\",\"resultado\":\"DESCARTADA\"}",
                1500)) {
            assertThat(cribado(s).cribar(pedido, "k")).isEmpty();
        }
    }

    // ------------------------------------------------------------------ nucleo.consultarCuentaBancariaDeSocio

    @Test
    @DisplayName("cuenta correcta: lo enmascarado y VERIFICADO; límite: 404 sin cuenta y VENCIDO como RECHAZADO")
    void cuentaCorrectaYLimite() throws Exception {
        try (var s = new ServidorHttpDePrueba(
                200, "{\"enmascarado\":\"****4321\",\"estadoVerificacion\":\"VERIFICADO\"}", 0)) {
            assertThat(cuenta(s).deSocio(SOCIO)).isEqualTo(CuentaDelNegocio.Cuenta.leida("****4321", "VERIFICADO"));
            assertThat(s.ruta.get()).isEqualTo("/billeteras-de-socio/" + SOCIO + "/cuenta-bancaria");
        }
        try (var s = new ServidorHttpDePrueba(404, "", 0)) {
            assertThat(cuenta(s).deSocio(SOCIO).desenlace()).isEqualTo(CuentaDelNegocio.Desenlace.SIN_CUENTA);
        }
        try (var s =
                new ServidorHttpDePrueba(200, "{\"enmascarado\":\"****4321\",\"estadoVerificacion\":\"VENCIDO\"}", 0)) {
            assertThat(cuenta(s).deSocio(SOCIO).estadoVerificacion()).isEqualTo("RECHAZADO");
        }
    }

    @Test
    @DisplayName("cuenta inválida: sin enmascarado, estado desconocido, 500 o sin respuesta a tiempo → NO_DISPONIBLE")
    void cuentaInvalida() throws Exception {
        for (var s : new ServidorHttpDePrueba[] {
            new ServidorHttpDePrueba(200, "{\"estadoVerificacion\":\"VERIFICADO\"}", 0),
            new ServidorHttpDePrueba(200, "{\"enmascarado\":\"****1\",\"estadoVerificacion\":\"OTRO\"}", 0),
            new ServidorHttpDePrueba(500, "{}", 0),
            new ServidorHttpDePrueba(200, "{\"enmascarado\":\"****1\",\"estadoVerificacion\":\"VERIFICADO\"}", 1500)
        }) {
            try (s) {
                assertThat(cuenta(s).deSocio(SOCIO).desenlace()).isEqualTo(CuentaDelNegocio.Desenlace.NO_DISPONIBLE);
            }
        }
    }
}
