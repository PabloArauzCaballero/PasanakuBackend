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
 * EJEC-13 · PRUEBA DE CONTRATO del step-up v2 del lado PRODUCTOR (regla 98.1.4): la evidencia que emite el
 * {@link CU04StepUp} real, firmada por el {@link EmisorDeAcceso} real y decodificada con SU JWKS publico (como el
 * decodificador comun de los consumidores), se valida con la copia de referencia de los verificadores de EJEC-10
 * ({@link VerificadoresDeReferencia}). Matriz: correcto, limite y la negativa pedida (otro usuario, otro recurso, otro
 * monto, otra moneda, otro acto, otra audiencia, vencida, reusada, sin factor, evidencia v1).
 *
 * <p>Dobles declarados: el factor ({@link DesafioDeFactor}) y la base ({@link Datos}) son mocks; el almacen de
 * {@code jti} consumidos del consumidor es un {@code Set} con el contrato de su {@code INSERT ... ON CONFLICT DO
 * NOTHING} (primera vez {@code true}, despues {@code false}).
 */
@Timeout(60) // clave RSA-2048 + primer Mockito en una maquina cargada
class StepUpV2ContratoConsumidoresTest {
    private static final String CODIGO = "123456";
    private static EmisorDeAcceso emisor;
    private static JwtDecoder decodificadorDelConsumidor;

    private final UUID operador = UUID.randomUUID();
    private final UUID entrega = UUID.randomUUID();
    private final UUID orden = UUID.randomUUID();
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
                Duration.ofHours(24));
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

    private String evidenciaDeEntrega(String monto) {
        return evidencia("aportaya-entregas", "AUTORIZAR_ENTREGA", entrega, monto, "BOB");
    }

    private static VerificadoresDeReferencia.Atadura pedido(String acto, UUID recurso, String monto, String moneda) {
        return new VerificadoresDeReferencia.Atadura(acto, recurso, new BigDecimal(monto), moneda);
    }

    /** El consumidor: valida y consume el jti en su transaccion; false si ya se habia consumido. */
    private boolean consumirEnEntregas(UUID actor, String jwt, VerificadoresDeReferencia.Atadura p) {
        return entregas.validar(actor, jwt, p).map(jtiConsumidos::add).orElse(false);
    }

    @Test
    @DisplayName("correcto: entregas acepta la evidencia de AUTORIZAR_ENTREGA y EMITIR_DESEMBOLSO de su entrega y neto")
    void entregasAcepta() {
        assertThat(entregas.validar(
                        operador,
                        evidenciaDeEntrega("1500.00"),
                        pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB")))
                .isPresent();
        String desembolso = evidencia("aportaya-entregas", "EMITIR_DESEMBOLSO", entrega, "1500.00", "BOB");
        assertThat(entregas.validar(operador, desembolso, pedido("EMITIR_DESEMBOLSO", entrega, "1500.00", "BOB")))
                .isPresent();
    }

    @Test
    @DisplayName(
            "R10-22/R10-31 · correcto: entregas acepta ANULAR_DESEMBOLSO de la ORDEN y su monto, y solo para ese acto")
    void entregasAceptaAnular() {
        // REV-13 B6 (entregas 2.8.0, CU28AnularOrden): recurso = la orden. Identidad firma el UUID que recibe.
        String anular = evidencia("aportaya-entregas", "ANULAR_DESEMBOLSO", orden, "1500.00", "BOB");
        assertThat(entregas.validar(operador, anular, pedido("ANULAR_DESEMBOLSO", orden, "1500.00", "BOB")))
                .isPresent();
        assertThat(entregas.validar(operador, anular, pedido("EMITIR_DESEMBOLSO", orden, "1500.00", "BOB")))
                .isEmpty();
        assertThat(entregas.validar(operador, anular, pedido("ANULAR_DESEMBOLSO", entrega, "1500.00", "BOB")))
                .as("el recurso es la orden, no la entrega")
                .isEmpty();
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

    @Test
    @DisplayName("correcto: nucleo acepta APROBAR_RETIRO y RECHAZAR_RETIRO de su orden y monto")
    void nucleoAcepta() {
        for (String acto : new String[] {"APROBAR_RETIRO", "RECHAZAR_RETIRO"}) {
            String jwt = evidencia("aportaya-nucleo-financiero", acto, orden, "250.75", "USD");
            assertThat(nucleo.validar(operador, jwt, pedido(acto, orden, "250.75", "USD")))
                    .isPresent();
        }
    }

    @Test
    @DisplayName("limite: neto cero se acepta; 1500.00 firmado vale contra 1500.0 leido de la base (compareTo)")
    void limites() {
        assertThat(entregas.validar(
                        operador, evidenciaDeEntrega("0.00"), pedido("AUTORIZAR_ENTREGA", entrega, "0", "BOB")))
                .isPresent();
        assertThat(entregas.validar(
                        operador, evidenciaDeEntrega("1500.00"), pedido("AUTORIZAR_ENTREGA", entrega, "1500.0", "BOB")))
                .isPresent();
    }

    @Test
    @DisplayName("invalido: otro usuario, otro recurso, otro monto (un centavo), otra moneda u otro acto se rechazan")
    void negativosDeAtadura() {
        String jwt = evidenciaDeEntrega("1500.00");
        var bien = pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB");
        assertThat(entregas.validar(UUID.randomUUID(), jwt, bien))
                .as("otro usuario")
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("AUTORIZAR_ENTREGA", UUID.randomUUID(), "1500.00", "BOB")))
                .as("otro recurso")
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("AUTORIZAR_ENTREGA", entrega, "1500.01", "BOB")))
                .as("otro monto")
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "USD")))
                .as("otra moneda")
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, pedido("EMITIR_DESEMBOLSO", entrega, "1500.00", "BOB")))
                .as("otro acto")
                .isEmpty();
        assertThat(entregas.validar(operador, jwt, bien))
                .as("y la buena sigue valiendo")
                .isPresent();
    }

    @Test
    @DisplayName("invalido: otra audiencia — la evidencia de entregas no sirve en nucleo, ni la de nucleo en entregas")
    void otraAudiencia() {
        assertThat(nucleo.validar(
                        operador,
                        evidenciaDeEntrega("1500.00"),
                        pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB")))
                .isEmpty();
        String deNucleo = evidencia("aportaya-nucleo-financiero", "APROBAR_RETIRO", orden, "250.75", "USD");
        assertThat(entregas.validar(operador, deNucleo, pedido("APROBAR_RETIRO", orden, "250.75", "USD")))
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: reusada — el consumidor la consume una vez; el desafio tampoco emite una segunda")
    void reusada() {
        var bien = pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB");
        String jwt = evidenciaDeEntrega("1500.00");
        assertThat(consumirEnEntregas(operador, jwt, bien)).isTrue();
        assertThat(consumirEnEntregas(operador, jwt, bien)).as("mismo jti").isFalse();

        var atadura = AtaduraDeEvidencia.de(
                "ADMIN", "aportaya-entregas", "AUTORIZAR_ENTREGA", entrega.toString(), "1500.00", "BOB");
        var d = stepUp.abrir("ADMIN", atadura, como(operador));
        stepUp.verificar(d.id(), CODIGO, como(operador));
        assertThatThrownBy(() -> stepUp.verificar(d.id(), CODIGO, como(operador)))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("invalido: vencida — emitida con vigencia minima, el consumidor la rechaza al pasar su exp")
    void vencida() throws Exception {
        var corta = new CU04StepUp(
                datos,
                accesos,
                factor,
                emisor,
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                Duration.ofSeconds(1),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24));
        var atadura = AtaduraDeEvidencia.de(
                "ADMIN", "aportaya-entregas", "AUTORIZAR_ENTREGA", entrega.toString(), "1500.00", "BOB");
        var d = corta.abrir("ADMIN", atadura, como(operador));
        var e = corta.verificar(d.id(), CODIGO, como(operador));
        // Espera por condicion (no por tiempo fijo): hasta que el exp de la evidencia quede en el pasado.
        while (!java.time.Instant.now().isAfter(e.expiraEn())) {
            Thread.sleep(20);
        }
        assertThat(entregas.validar(operador, e.jwt(), pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB")))
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: sin factor enrolado no hay desafio; con el codigo errado no hay evidencia")
    void sinFactor() {
        UUID sinFactor = UUID.randomUUID();
        var atadura = AtaduraDeEvidencia.de(
                "ADMIN", "aportaya-entregas", "AUTORIZAR_ENTREGA", entrega.toString(), "1500.00", "BOB");
        assertThatThrownBy(() -> stepUp.abrir("ADMIN", atadura, como(sinFactor)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(bo.aportaya.plataforma.dominio.CodigoError.de(4, 6));

        var d = stepUp.abrir("ADMIN", atadura, como(operador));
        assertThatThrownBy(() -> stepUp.verificar(d.id(), "000000", como(operador)))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName(
            "invalido: una evidencia v1 (sin atadura) ya no autoriza nada en entregas ni en nucleo (falla cerrado)")
    void evidenciaV1() {
        var d = stepUp.abrir("ADMIN", como(operador));
        String v1 = stepUp.verificar(d.id(), CODIGO, como(operador)).jwt();
        assertThat(entregas.validar(operador, v1, pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB")))
                .isEmpty();
        assertThat(nucleo.validar(operador, v1, pedido("APROBAR_RETIRO", orden, "1500.00", "BOB")))
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: firmada con otra clave (otro emisor) no decodifica en el consumidor")
    void otraClave() {
        var ajeno = new EmisorDeAcceso("", "");
        String jwt = ajeno.emitirEvidencia(
                        operador,
                        "ADMIN",
                        UUID.randomUUID(),
                        "totp",
                        Duration.ofMinutes(5),
                        "ignorada",
                        AtaduraDeEvidencia.de(
                                        "ADMIN",
                                        "aportaya-entregas",
                                        "AUTORIZAR_ENTREGA",
                                        entrega.toString(),
                                        "1500.00",
                                        "BOB")
                                .orElseThrow())
                .token();
        assertThat(entregas.validar(operador, jwt, pedido("AUTORIZAR_ENTREGA", entrega, "1500.00", "BOB")))
                .isEmpty();
    }
}
