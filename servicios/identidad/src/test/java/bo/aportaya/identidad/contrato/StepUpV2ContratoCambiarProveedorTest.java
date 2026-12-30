package bo.aportaya.identidad.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.ContextoSinBase;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.ActoDeGobierno;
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
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * E6 · PRUEBA DE CONTRATO del lado PRODUCTOR (regla 98.1.4): la evidencia de {@code CAMBIAR_PROVEEDOR_DE_MENSAJERIA} que emite
 * el {@link CU04StepUp} real, firmada por el {@link EmisorDeAcceso} real y decodificada con SU JWKS publico, trae exactamente
 * lo que compara notificaciones ({@code EvidenciaDeStepUpJwt}: emisor, audiencia, sujeto, proposito, nivel, acto, recurso y
 * sin monto). Correcto, limite e invalido. Mismos dobles que {@link StepUpV2ContratoVerificarCuentaTest}.
 */
@Timeout(60) // clave RSA-2048 + primer Mockito en una maquina cargada
class StepUpV2ContratoCambiarProveedorTest {
    private static final String CODIGO = "123456";
    private static final String AUD = "aportaya-notificaciones";
    private static final String ACTO = "CAMBIAR_PROVEEDOR_DE_MENSAJERIA";
    private static EmisorDeAcceso emisor;
    private static JwtDecoder decodificadorDelConsumidor;

    private final UUID operador = UUID.randomUUID();
    private final UUID proveedor = UUID.randomUUID();
    private CU04StepUp stepUp;
    private Datos datos;
    private AccesoRepositorio accesos;
    private DesafioDeFactor factor;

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
    void armar() {
        factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenReturn(UUID.randomUUID());
        when(factor.validarPara(any(), any(), any(), eq(CODIGO))).thenReturn(true);
        datos = ContextoSinBase.datos();
        accesos = bo.aportaya.identidad.AccesosDePrueba.conCuentaActiva();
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

    @Test
    @DisplayName("E6 · contrato: el payload es exactamente el que consume notificaciones, sin monto ni moneda")
    void payload() {
        var c = decodificadorDelConsumidor.decode(evidencia(AUD, ACTO, proveedor, null, null));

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
        assertThat(c.getAudience()).containsExactly(AUD);
        assertThat(c.getSubject()).isEqualTo(operador.toString());
        assertThat(c.getClaimAsString("proposito")).isEqualTo("ADMIN");
        assertThat(c.getClaimAsString("acr")).isEqualTo("mfa");
        assertThat(c.getClaimAsString("acto")).isEqualTo(ACTO);
        assertThat(c.getClaimAsString("recurso")).isEqualTo(proveedor.toString());
        assertThat(UUID.fromString(c.getId())).isNotNull();
        assertThat(Duration.between(c.getIssuedAt(), c.getExpiresAt())).isLessThanOrEqualTo(Duration.ofMinutes(5));
    }

    @Test
    @DisplayName(
            "E6 · limite: no le sirve a un servicio de dinero, ni la de un servicio de dinero sirve para notificaciones")
    void noCruzaServicios() {
        String jwt = evidencia(AUD, ACTO, proveedor, null, null);
        assertThat(new VerificadoresDeReferencia.Entregas(decodificadorDelConsumidor)
                        .validar(
                                operador,
                                jwt,
                                new VerificadoresDeReferencia.Atadura(
                                        "VERIFICAR_CUENTA_DESTINO", proveedor, null, null)))
                .isEmpty();
        assertThat(new VerificadoresDeReferencia.Nucleo(decodificadorDelConsumidor)
                        .validar(
                                operador,
                                jwt,
                                new VerificadoresDeReferencia.Atadura(
                                        "APROBAR_RETIRO", proveedor, new BigDecimal("0.00"), "BOB")))
                .isEmpty();
        var deEntregas = decodificadorDelConsumidor.decode(
                evidencia("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", proveedor, null, null));
        assertThat(deEntregas.getAudience()).doesNotContain(AUD);
        assertThat(deEntregas.getClaimAsString("acto")).isNotEqualTo(ACTO);
    }

    @Test
    @DisplayName("E6 · invalido: no se firma con monto, sin recurso, ni para otra audiencia")
    void listaCerrada() {
        String p = proveedor.toString();
        invalida("ADMIN", AUD, ACTO, p, "0.00", "BOB");
        invalida("ADMIN", AUD, ACTO, null, null, null);
        invalida("ADMIN", AUD, ACTO, "1-1-1-1-1", null, null);
        invalida("RETIRO", AUD, ACTO, p, null, null);
        for (String otra : List.of(
                "aportaya-entregas",
                "aportaya-nucleo-financiero",
                "aportaya-identidad",
                "aportaya-publicidad",
                "APORTAYA-NOTIFICACIONES")) {
            invalida("ADMIN", otra, ACTO, p, null, null);
            invalida("ADMIN", otra, ACTO, p, "10.00", "BOB");
        }
    }

    @Test
    @DisplayName("E6 · invalido: para notificaciones se firma ese acto y ninguno de los otros que identidad conoce")
    void ningunOtroActoParaNotificaciones() {
        String p = proveedor.toString();
        var otros = new TreeSet<>(AtaduraDeEvidencia.actosDeDinero().keySet());
        otros.addAll(AtaduraDeEvidencia.actosSinDinero().keySet());
        for (var acto : ActoDeGobierno.values()) {
            otros.add(acto.name());
        }
        otros.remove(ACTO);
        otros.addAll(List.of("CAMBIAR_PROVEEDOR", "cambiar_proveedor_de_mensajeria", "APROBAR_CAMPANA"));
        assertThat(otros).hasSizeGreaterThan(25);
        for (String acto : otros) {
            invalida("ADMIN", AUD, acto, p, null, null);
            invalida("ADMIN", AUD, acto, p, "10.00", "BOB");
            invalida("ADMIN", AUD, acto, null, null, null);
        }
    }

    private static void invalida(
            String proposito, String aud, String acto, String recurso, String monto, String moneda) {
        assertThatThrownBy(() -> AtaduraDeEvidencia.de(proposito, aud, acto, recurso, monto, moneda))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
    }
}
