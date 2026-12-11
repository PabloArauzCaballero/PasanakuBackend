package bo.aportaya.identidad.contrato;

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
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * EJEC-13 · R10-26 (P-25) · PRUEBA DE CONTRATO del lado PRODUCTOR (regla 98.1.4) del unico acto sin plata de entregas:
 * la evidencia de {@code VERIFICAR_CUENTA_DESTINO} que emite el {@link CU04StepUp} real, firmada por el
 * {@link EmisorDeAcceso} real y decodificada con SU JWKS publico, fija el payload exacto que consume entregas
 * ({@code CU18VerificarPorOperador} + {@code EvidenciaDeStepUpJwt.atada}, EJEC-10 @ f72f4580) y se valida con la copia
 * de referencia de ese verificador ({@link VerificadoresDeReferencia}). Correcto, limite e invalido. Mismos dobles que
 * {@link StepUpV2ContratoConsumidoresTest}; separada de ella por tamano.
 */
@Timeout(60) // clave RSA-2048 + primer Mockito en una maquina cargada
class StepUpV2ContratoVerificarCuentaTest {
    private static final String CODIGO = "123456";
    private static EmisorDeAcceso emisor;
    private static JwtDecoder decodificadorDelConsumidor;

    private final UUID operador = UUID.randomUUID();
    private final UUID entrega = UUID.randomUUID();
    private final UUID cuenta = UUID.randomUUID();
    private final Set<UUID> jtiConsumidos = new HashSet<>();
    private CU04StepUp stepUp;
    private Datos datos;
    private AccesoRepositorio accesos;
    private DesafioDeFactor factor;
    private VerificadoresDeReferencia.Entregas entregas;
    private VerificadoresDeReferencia.Nucleo nucleo;

    @BeforeAll
    static void claveYJwks() throws Exception {
        emisor = new EmisorDeAcceso("", "");
        // Lo que publica /.well-known/jwks.json: el consumidor solo conoce la parte publica.
        RSAKey publica = (RSAKey) JWKSet.parse(emisor.jwks()).getKeys().get(0);
        decodificadorDelConsumidor =
                NimbusJwtDecoder.withPublicKey(publica.toRSAPublicKey()).build();
    }

    @BeforeEach
    @Timeout(60)
    @SuppressWarnings("unchecked")
    void armar() {
        factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenReturn(UUID.randomUUID());
        when(factor.validar(any(), any(), eq(CODIGO))).thenReturn(true);
        datos = mock(Datos.class);
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<Object, Object>) i.getArgument(1)).apply(null));
        accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), eq(operador))).thenReturn(Optional.of("TOTP"));
        stepUp = new CU04StepUp(
                datos,
                accesos,
                factor,
                emisor,
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new bo.aportaya.identidad.DesafiosEnMemoria(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
        entregas = new VerificadoresDeReferencia.Entregas(decodificadorDelConsumidor);
        nucleo = new VerificadoresDeReferencia.Nucleo(decodificadorDelConsumidor);
    }

    private ContextoSesion como(UUID u) {
        return ContextoSesion.de(u, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    /** Lo que hace el portal: abre el desafio atado (via la validacion del controlador) y presenta el factor. */
    private String evidencia(String aud, String acto, UUID recurso, String monto, String moneda) {
        var atadura = AtaduraDeEvidencia.de("ADMIN", aud, acto, recurso.toString(), monto, moneda);
        var d = stepUp.abrir("ADMIN", atadura, como(operador));
        return stepUp.verificar(d.id(), CODIGO, como(operador)).jwt();
    }

    private static VerificadoresDeReferencia.Atadura pedido(String acto, UUID recurso, String monto, String moneda) {
        return new VerificadoresDeReferencia.Atadura(acto, recurso, new BigDecimal(monto), moneda);
    }

    /** El consumidor: valida y consume el jti en su transaccion; false si ya se habia consumido. */
    private boolean consumirEnEntregas(UUID actor, String jwt, VerificadoresDeReferencia.Atadura p) {
        return entregas.validar(actor, jwt, p).map(jtiConsumidos::add).orElse(false);
    }

    private static VerificadoresDeReferencia.Atadura pedidoSinMonto(String acto, UUID recurso) {
        return new VerificadoresDeReferencia.Atadura(acto, recurso, null, null);
    }

    @Test
    @DisplayName(
            "R10-26 · correcto: entregas acepta la evidencia de P-25 (VERIFICAR_CUENTA_DESTINO, su cuenta, sin monto)")
    void entregasAceptaVerificarCuenta() {
        String jwt = evidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", cuenta, null, null);
        assertThat(consumirEnEntregas(operador, jwt, pedidoSinMonto("VERIFICAR_CUENTA_DESTINO", cuenta)))
                .isTrue();
        assertThat(consumirEnEntregas(operador, jwt, pedidoSinMonto("VERIFICAR_CUENTA_DESTINO", cuenta)))
                .as("el jti se consume una vez")
                .isFalse();
    }

    @Test
    @DisplayName("R10-26 · contrato: el payload de P-25 es exactamente el que consume entregas (sin monto ni moneda)")
    void payloadDeVerificarCuenta() throws Exception {
        String jwt = evidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", cuenta, null, null);
        var c = decodificadorDelConsumidor.decode(jwt);
        assertThat(c.getClaims().keySet())
                .containsExactlyInAnyOrder(
                        "iss",
                        "aud",
                        "sub",
                        "iat",
                        "exp",
                        "jti",
                        "proposito",
                        "desafio_id",
                        "acr",
                        "amr",
                        "acto",
                        "recurso");
        assertThat(c.getClaimAsString("iss")).isEqualTo("aportaya-identidad");
        assertThat(c.getAudience()).containsExactly("aportaya-entregas");
        assertThat(c.getSubject()).isEqualTo(operador.toString());
        assertThat(c.getClaimAsString("proposito")).isEqualTo("ADMIN");
        assertThat(c.getClaimAsString("acr")).isEqualTo("mfa");
        assertThat(c.getClaimAsString("acto")).isEqualTo("VERIFICAR_CUENTA_DESTINO");
        assertThat(c.getClaimAsString("recurso")).isEqualTo(cuenta.toString());
        assertThat(UUID.fromString(c.getId())).isNotNull();
        assertThat(Duration.between(c.getIssuedAt(), c.getExpiresAt())).isLessThanOrEqualTo(Duration.ofMinutes(5));
    }

    @Test
    @DisplayName(
            "R10-26 · limite: la evidencia de P-25 no sirve para otra cuenta, otro acto, otro operador ni con monto")
    void verificarCuentaNoSeReusa() {
        String jwt = evidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", cuenta, null, null);
        assertThat(entregas.validar(operador, jwt, pedidoSinMonto("VERIFICAR_CUENTA_DESTINO", entrega)))
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("VERIFICAR_CUENTA_DESTINO", cuenta, "0.00", "BOB")))
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("AUTORIZAR_ENTREGA", cuenta, "0.00", "BOB")))
                .isEmpty();
        assertThat(entregas.validar(UUID.randomUUID(), jwt, pedidoSinMonto("VERIFICAR_CUENTA_DESTINO", cuenta)))
                .isEmpty();
        assertThat(nucleo.validar(operador, jwt, pedido("APROBAR_RETIRO", cuenta, "0.00", "BOB")))
                .isEmpty();
        // Y una evidencia CON monto (de otro acto de entregas) no sirve para P-25.
        String conMonto = evidencia("aportaya-entregas", "AUTORIZAR_ENTREGA", cuenta, "0.00", "BOB");
        assertThat(entregas.validar(operador, conMonto, pedidoSinMonto("VERIFICAR_CUENTA_DESTINO", cuenta)))
                .isEmpty();
    }

    @Test
    @DisplayName("R10-26 · invalido: identidad no emite P-25 con monto, ni otro acto de entregas sin monto")
    void verificarCuentaInvalidaNoSeEmite() {
        assertThatThrownBy(() -> evidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", cuenta, "0.00", "BOB"))
                .isInstanceOf(ErrorDeNegocio.class);
        for (String acto : new String[] {"AUTORIZAR_ENTREGA", "EMITIR_DESEMBOLSO", "ANULAR_DESEMBOLSO"}) {
            assertThatThrownBy(() -> evidencia("aportaya-entregas", acto, cuenta, null, null))
                    .isInstanceOf(ErrorDeNegocio.class);
        }
    }
}
