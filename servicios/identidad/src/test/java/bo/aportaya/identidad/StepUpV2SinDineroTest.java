package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * EJEC-13 · R10-26 (P-25): la UNICA excepcion cerrada de un servicio de dinero, {@code VERIFICAR_CUENTA_DESTINO} para
 * {@code aportaya-entregas}, se firma con recurso (la cuenta destino) y SIN monto ni moneda. Tres niveles (regla 65):
 * correcto (emite sin monto), limite (el mismo acto con monto, u otro acto de dinero sin monto, se rechaza) e invalido
 * (acto desconocido, recurso vacio o ausente, proposito no ADMIN). Separada de {@code StepUpV2Test} por tamano.
 */
@Timeout(60) // generar una clave RSA-2048 agota los 5 s del corredor en una maquina cargada
class StepUpV2SinDineroTest {
    private static EmisorDeAcceso emisor;
    private static final String CODIGO = "123456";
    private static final String ENTREGAS = "aportaya-entregas";
    private static final String NUCLEO = "aportaya-nucleo-financiero";

    private final UUID operador = UUID.randomUUID();
    private final UUID cuenta = UUID.randomUUID();
    private CU04StepUp stepUp;
    private Datos datos;
    private AccesoRepositorio accesos;
    private DesafioDeFactor factor;

    @BeforeAll
    static void clave() {
        emisor = new EmisorDeAcceso("", "");
    }

    @BeforeEach
    @Timeout(60)
    @SuppressWarnings("unchecked")
    void armar() {
        factor = mock(DesafioDeFactor.class);
        when(factor.emitir(eq(operador), any())).thenReturn(UUID.randomUUID());
        when(factor.validar(eq(operador), any(), eq(CODIGO))).thenReturn(true);
        datos = mock(Datos.class);
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<Object, Object>) i.getArgument(1)).apply(null));
        accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), eq(operador))).thenReturn(Optional.of("TOTP"));
        stepUp = conVigencia(Duration.ofMinutes(5));
    }

    private CU04StepUp conVigencia(Duration vigencia) {
        return new CU04StepUp(
                datos,
                accesos,
                factor,
                emisor,
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                vigencia,
                NUCLEO,
                Duration.ofHours(24),
                new DesafiosEnMemoria(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
    }

    private ContextoSesion como(UUID u) {
        return ContextoSesion.de(u, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static Optional<AtaduraDeEvidencia> atadura(
            String proposito, String aud, String acto, String recurso, String monto, String moneda) {
        return AtaduraDeEvidencia.de(proposito, aud, acto, recurso, monto, moneda);
    }

    private JWTClaimsSet emitir(Optional<AtaduraDeEvidencia> a, String proposito) throws Exception {
        var d = stepUp.abrir(proposito, a, como(operador));
        var e = stepUp.verificar(d.id(), CODIGO, como(operador));
        return SignedJWT.parse(e.jwt()).getJWTClaimsSet();
    }

    private static void invalidaCon(org.assertj.core.api.ThrowableAssert.ThrowingCallable pedido) {
        assertThatThrownBy(pedido)
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
    }

    @Test
    @DisplayName(
            "R10-26 · correcto: VERIFICAR_CUENTA_DESTINO se firma para entregas con recurso = la cuenta y SIN monto")
    void verificarCuentaDestino() throws Exception {
        var c = emitir(atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", cuenta.toString(), null, null), "ADMIN");
        assertThat(c.getAudience()).containsExactly(ENTREGAS);
        assertThat(c.getStringClaim("proposito")).isEqualTo("ADMIN");
        assertThat(c.getStringClaim("acr")).isEqualTo("mfa");
        assertThat(c.getStringClaim("acto")).isEqualTo("VERIFICAR_CUENTA_DESTINO");
        assertThat(c.getStringClaim("recurso")).isEqualTo(cuenta.toString());
        assertThat(c.getClaims()).doesNotContainKeys("monto", "moneda");
        assertThat(c.getSubject()).isEqualTo(operador.toString());
    }

    @Test
    @DisplayName(
            "R10-26 · limite: el acto sin plata CON monto o moneda se rechaza; los actos de dinero SIN monto tambien")
    void excepcionCerrada() {
        String c = cuenta.toString();
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", c, "0.00", "BOB"));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", c, "1500.00", null));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", c, null, "BOB"));
        for (String acto : new String[] {"AUTORIZAR_ENTREGA", "EMITIR_DESEMBOLSO", "ANULAR_DESEMBOLSO"}) {
            invalidaCon(() -> atadura("ADMIN", ENTREGAS, acto, c, null, null));
        }
        for (String acto : new String[] {"APROBAR_RETIRO", "RECHAZAR_RETIRO"}) {
            invalidaCon(() -> atadura("ADMIN", NUCLEO, acto, c, null, null));
        }
        // La excepcion es por PAR (acto, audiencia): el mismo acto en otra audiencia no se firma.
        invalidaCon(() -> atadura("ADMIN", NUCLEO, "VERIFICAR_CUENTA_DESTINO", c, null, null));
        invalidaCon(() -> atadura("ADMIN", "aportaya-identidad", "VERIFICAR_CUENTA_DESTINO", c, null, null));
        // La invariante vive en el constructor (REV-13 B1): tampoco se arma a mano un acto de dinero sin monto.
        invalidaCon(() -> new AtaduraDeEvidencia(ENTREGAS, "ANULAR_DESEMBOLSO", cuenta, null, null));
        invalidaCon(() -> new AtaduraDeEvidencia(
                ENTREGAS,
                "VERIFICAR_CUENTA_DESTINO",
                cuenta,
                new java.math.BigDecimal("1.00"),
                bo.aportaya.plataforma.dominio.Moneda.BOB));
        invalidaCon(() -> new AtaduraDeEvidencia(ENTREGAS, "VERIFICAR_CUENTA_DESTINO", null, null, null));
        assertThat(AtaduraDeEvidencia.actosSinDinero())
                .containsExactlyInAnyOrderEntriesOf(java.util.Map.of(
                        "VERIFICAR_CUENTA_DESTINO",
                        ENTREGAS,
                        "CAMBIAR_PROVEEDOR_DE_MENSAJERIA",
                        "aportaya-notificaciones"));
    }

    @Test
    @DisplayName("R10-26 · invalido: acto desconocido, recurso vacio, ausente o no canonico, o proposito no ADMIN")
    void invalidosSinDinero() {
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA", cuenta.toString(), null, null));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "verificar_cuenta_destino", cuenta.toString(), null, null));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", "", null, null));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", null, null, null));
        invalidaCon(() -> atadura("ADMIN", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", "1-1-1-1-1", null, null));
        invalidaCon(() -> atadura("RETIRO", ENTREGAS, "VERIFICAR_CUENTA_DESTINO", cuenta.toString(), null, null));
        invalidaCon(() -> atadura("ADMIN", null, "VERIFICAR_CUENTA_DESTINO", cuenta.toString(), null, null));
    }
}
