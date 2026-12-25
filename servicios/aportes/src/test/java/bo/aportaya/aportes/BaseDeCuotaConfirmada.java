package bo.aportaya.aportes;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.aportes.IdentidadDeEnsayo.Evidencia;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ActoConfirmado;
import bo.aportaya.aportes.dominio.LigaduraDePago;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Una cuota de Bs 100 y la persona que la paga con saldo, que siempre pide el segundo factor. El servicio entero, por HTTP, con el rol real de la base
 * ({@code svc_aportes}) y el verificador real de la firma. {@code identidad} y {@code grupos} son dobles declarados.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_aportes",
            "spring.datasource.hikari.minimum-idle=1"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class BaseDeCuotaConfirmada extends BaseDeAportes {

    static final IdentidadDeEnsayo identidad = new IdentidadDeEnsayo();
    static final ObjectMapper JSON = new ObjectMapper();

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", identidad::jwks);
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    Datos datos;

    @Autowired
    PlatformTransactionManager transacciones;

    @Autowired
    CU21PagarConSaldo cobro;

    @MockitoBean
    HechosDeGrupos grupos;

    /** Doble: siempre le alcanza. Lo del saldo se prueba en {@link CU21SaldoInsuficienteTest}. */
    @MockitoBean
    bo.aportaya.aportes.aplicacion.SaldoDeQuienPaga saldo;

    @Autowired
    bo.aportaya.aportes.aplicacion.SaldoParaLaCuota saldos;

    final UUID billetera = UUID.randomUUID();
    UUID persona;
    UUID obligacion;

    @BeforeEach
    void cuotaDeCien() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        when(saldo.disponible(any()))
                .thenReturn(Optional.of(bo.aportaya.plataforma.dominio.Dinero.de(
                        "1000.00", bo.aportaya.plataforma.dominio.Moneda.BOB)));
        persona = fixtura.usuario();
        obligacion = fixtura.obligacion(persona, "100.00", 10).id();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    record Http(int estado, JsonNode json) {
        String codigo() {
            return json.path("codigo").asText();
        }
    }

    Http pagar(UUID clave, String evidencia) {
        return enviar(
                clave,
                evidencia == null
                        ? null
                        : "{\"cuentaBilleteraId\":\"" + billetera + "\",\"evidenciaMfa\":\"" + evidencia + "\"}");
    }

    Http enviar(UUID clave, String cuerpo) {
        try {
            var pedido = post("/aportes/obligaciones/{id}/pago-con-saldo", obligacion)
                    .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_OPERAR"))
                    .header("Idempotency-Key", clave.toString())
                    .contentType("application/json");
            if (cuerpo != null) {
                pedido.content(cuerpo);
            }
            var r = mvc.perform(pedido).andReturn().getResponse();
            return new Http(r.getStatus(), JSON.readTree(r.getContentAsString()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String huella(UUID cuenta, UUID cuota, String importe, UUID clave) {
        return new LigaduraDePago(
                        ActoConfirmado.PAGO_CUOTA, cuenta, cuota, Dinero.de(importe, Moneda.BOB), clave.toString())
                .huella();
    }

    String confirmada(UUID clave) {
        return identidad.firmar(Evidencia.de(persona, huella(billetera, obligacion, "100.00", clave)));
    }

    int pagos() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }
}
