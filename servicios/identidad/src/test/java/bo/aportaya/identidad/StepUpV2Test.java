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
 * EJEC-13 · step-up v2 (contrato step-up-jwt.md §v2, R10-03): la evidencia de operador atada a acto, recurso y monto.
 * Tres niveles (regla 65): correcto (claims v2 firmados tal cual), limite (neto cero, v1 intacta, vigencia en el
 * tope) e invalido (atadura a medias, acto de otra audiencia, otro proposito, monto/moneda/recurso mal formados,
 * vigencia mayor que el contrato).
 */
@Timeout(60) // generar una clave RSA-2048 agota los 5 s del corredor en una maquina cargada
class StepUpV2Test {
    private static EmisorDeAcceso emisor;
    private static final String CODIGO = "123456";
    private static final String ENTREGAS = "aportaya-entregas";
    private static final String NUCLEO = "aportaya-nucleo-financiero";

    private final UUID operador = UUID.randomUUID();
    private final UUID entrega = UUID.randomUUID();
    private final UUID orden = UUID.randomUUID();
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
                Duration.ofHours(24));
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

    @Test
    @DisplayName("correcto: la evidencia v2 lleva la audiencia del servicio del acto y acto, recurso, monto y moneda")
    void evidenciaAtada() throws Exception {
        var c = emitir(atadura("ADMIN", ENTREGAS, "AUTORIZAR_ENTREGA", entrega.toString(), "1500.00", "BOB"), "ADMIN");

        assertThat(c.getAudience()).containsExactly(ENTREGAS);
        assertThat(c.getStringClaim("proposito")).isEqualTo("ADMIN");
        assertThat(c.getStringClaim("acto")).isEqualTo("AUTORIZAR_ENTREGA");
        assertThat(c.getStringClaim("recurso")).isEqualTo(entrega.toString());
        assertThat(c.getStringClaim("monto")).isEqualTo("1500.00");
        assertThat(c.getStringClaim("moneda")).isEqualTo("BOB");
        assertThat(c.getSubject()).isEqualTo(operador.toString());
        assertThat(c.getStringClaim("acr")).isEqualTo("mfa");
        assertThat(Duration.between(
                        c.getIssueTime().toInstant(), c.getExpirationTime().toInstant()))
                .isLessThanOrEqualTo(Duration.ofMinutes(5));
    }

    @Test
    @DisplayName(
            "R10-22/R10-31 · correcto: ANULAR_DESEMBOLSO se firma para entregas (recurso = la orden, monto = el de la orden)")
    void anularDesembolso() throws Exception {
        var c = emitir(atadura("ADMIN", ENTREGAS, "ANULAR_DESEMBOLSO", orden.toString(), "1500.00", "BOB"), "ADMIN");
        assertThat(c.getAudience()).containsExactly(ENTREGAS);
        assertThat(c.getStringClaim("acto")).isEqualTo("ANULAR_DESEMBOLSO");
        assertThat(c.getStringClaim("recurso")).isEqualTo(orden.toString());
        assertThat(c.getStringClaim("monto")).isEqualTo("1500.00");
        assertThatThrownBy(() -> atadura("ADMIN", NUCLEO, "ANULAR_DESEMBOLSO", orden.toString(), "1500.00", "BOB"))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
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
                .containsExactlyEntriesOf(java.util.Map.of("VERIFICAR_CUENTA_DESTINO", ENTREGAS));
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

    @Test
    @DisplayName("correcto: cada evidencia v2 tiene un jti nuevo, aun para el mismo acto y recurso")
    void jtiNuevoPorEvidencia() throws Exception {
        var a = atadura("ADMIN", NUCLEO, "APROBAR_RETIRO", entrega.toString(), "10.50", "USD");
        assertThat(emitir(a, "ADMIN").getJWTID())
                .isNotEqualTo(emitir(a, "ADMIN").getJWTID());
    }

    @Test
    @DisplayName("limite: neto cero se firma; un pedido v1 sale sin claims de atadura y con la audiencia de siempre")
    void netoCeroYConvivenciaV1() throws Exception {
        var cero = emitir(atadura("ADMIN", ENTREGAS, "EMITIR_DESEMBOLSO", entrega.toString(), "0.00", "BOB"), "ADMIN");
        assertThat(cero.getStringClaim("monto")).isEqualTo("0.00");

        var v1 = emitir(Optional.empty(), "ADMIN");
        assertThat(v1.getAudience()).containsExactly(NUCLEO);
        assertThat(v1.getClaims()).doesNotContainKeys("acto", "recurso", "monto", "moneda");
    }

    @Test
    @DisplayName("limite: la vigencia en el tope del contrato (PT5M) arranca; PT5M1S, cero o negativa no")
    void vigenciaDelContrato() {
        assertThat(conVigencia(Duration.ofMinutes(5))).isNotNull();
        for (Duration mala : new Duration[] {
            Duration.ofMinutes(5).plusSeconds(1), Duration.ZERO, Duration.ofSeconds(-1), Duration.ofMinutes(6)
        }) {
            assertThatThrownBy(() -> conVigencia(mala)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    @DisplayName("invalido: atadura a medias, acto de otra audiencia u otro proposito responden AP-CU04-12")
    void ataduraIncoherente() {
        String r = entrega.toString();
        Runnable[] malas = {
            () -> atadura("ADMIN", ENTREGAS, "AUTORIZAR_ENTREGA", r, "1500.00", null),
            () -> atadura("ADMIN", null, null, null, "1500.00", null),
            () -> atadura("ADMIN", NUCLEO, "AUTORIZAR_ENTREGA", r, "1500.00", "BOB"),
            () -> atadura("ADMIN", ENTREGAS, "APROBAR_RETIRO", r, "1500.00", "BOB"),
            () -> atadura("ADMIN", ENTREGAS, "VACIAR_EL_POZO", r, "1500.00", "BOB"),
            () -> atadura("ADMIN", "aportaya-identidad", "AUTORIZAR_ENTREGA", r, "1500.00", "BOB"),
            () -> atadura("RETIRO", ENTREGAS, "AUTORIZAR_ENTREGA", r, "1500.00", "BOB"),
        };
        for (Runnable mala : malas) {
            assertThatThrownBy(mala::run)
                    .isInstanceOf(ErrorDeNegocio.class)
                    .extracting(e -> ((ErrorDeNegocio) e).codigo())
                    .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
        }
    }

    @Test
    @DisplayName("invalido: monto con signo, sin dos decimales, en notacion cientifica, recurso o moneda ajenos")
    void valoresMalFormados() {
        String r = entrega.toString();
        String[][] malos = {
            {r, "-1.00", "BOB"},
            {r, "1500", "BOB"},
            {r, "1500.5", "BOB"},
            {r, "1500.000", "BOB"},
            {r, "1.5E3", "BOB"},
            {r, "1234567890123.00", "BOB"},
            {r, " 1500.00", "BOB"},
            {"no-es-uuid", "1500.00", "BOB"},
            {"1-1-1-1-1", "1500.00", "BOB"},
            {r, "1500.00", "EUR"},
            {r, "1500.00", "bob"},
        };
        for (String[] m : malos) {
            assertThatThrownBy(() -> atadura("ADMIN", ENTREGAS, "AUTORIZAR_ENTREGA", m[0], m[1], m[2]))
                    .as("recurso=%s monto=%s moneda=%s", m[0], m[1], m[2])
                    .isInstanceOf(ErrorDeNegocio.class);
        }
    }

    @Test
    @DisplayName(
            "R10-15 · correcto: la v2 de gobierno lleva aud de identidad, su acto y su recurso, sin monto; un alta sin recurso")
    void evidenciaDeGobierno() throws Exception {
        UUID rol = UUID.randomUUID();
        var c = emitir(atadura("ADMIN", "aportaya-identidad", "RETIRAR_ROL", rol.toString(), null, null), "ADMIN");
        assertThat(c.getAudience()).containsExactly("aportaya-identidad");
        assertThat(c.getStringClaim("acto")).isEqualTo("RETIRAR_ROL");
        assertThat(c.getStringClaim("recurso")).isEqualTo(rol.toString());
        assertThat(c.getClaims()).doesNotContainKeys("monto", "moneda");

        var alta = emitir(atadura("ADMIN", "aportaya-identidad", "CREAR_ROL", null, null, null), "ADMIN");
        assertThat(alta.getStringClaim("acto")).isEqualTo("CREAR_ROL");
        assertThat(alta.getClaims()).doesNotContainKeys("recurso", "monto", "moneda");
    }

    @Test
    @DisplayName(
            "R10-15 · invalido: gobierno con monto, sin recurso, alta con recurso o acto de dinero con aud identidad")
    void gobiernoIncoherente() {
        String r = entrega.toString();
        Runnable[] malas = {
            () -> atadura("ADMIN", "aportaya-identidad", "RETIRAR_ROL", r, "0.00", "BOB"),
            () -> atadura("ADMIN", "aportaya-identidad", "RETIRAR_ROL", null, null, null),
            () -> atadura("ADMIN", "aportaya-identidad", "CREAR_ROL", r, null, null),
            () -> atadura("ADMIN", "aportaya-identidad", "APROBAR_RETIRO", r, "1.00", "BOB"),
            () -> atadura("ADMIN", ENTREGAS, "RETIRAR_ROL", r, "1.00", "BOB"),
        };
        for (Runnable mala : malas) {
            assertThatThrownBy(mala::run)
                    .isInstanceOf(ErrorDeNegocio.class)
                    .extracting(e -> ((ErrorDeNegocio) e).codigo())
                    .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
        }
    }

    @Test
    @DisplayName("REV-13 B1 · invalido: el record no se construye incoherente (sin pasar por de)")
    void recordNoSeConstruyeIncoherente() {
        var bob = bo.aportaya.plataforma.dominio.Moneda.BOB;
        Runnable[] malas = {
            () -> new AtaduraDeEvidencia(NUCLEO, "AUTORIZAR_ENTREGA", entrega, new java.math.BigDecimal("1.00"), bob),
            () -> new AtaduraDeEvidencia(ENTREGAS, "AUTORIZAR_ENTREGA", entrega, new java.math.BigDecimal("1000"), bob),
            () -> new AtaduraDeEvidencia(
                    ENTREGAS, "AUTORIZAR_ENTREGA", entrega, new java.math.BigDecimal("-1.00"), bob),
            () -> new AtaduraDeEvidencia(ENTREGAS, "AUTORIZAR_ENTREGA", null, new java.math.BigDecimal("1.00"), bob),
            () -> new AtaduraDeEvidencia(ENTREGAS, "AUTORIZAR_ENTREGA", entrega, null, null),
            () -> new AtaduraDeEvidencia("aportaya-identidad", "CREAR_ROL", entrega, null, null),
            () -> new AtaduraDeEvidencia("aportaya-identidad", "RETIRAR_ROL", entrega, java.math.BigDecimal.ONE, bob),
            () -> new AtaduraDeEvidencia(null, "AUTORIZAR_ENTREGA", entrega, java.math.BigDecimal.ONE, bob),
        };
        for (Runnable mala : malas) {
            assertThatThrownBy(mala::run).isInstanceOf(ErrorDeNegocio.class);
        }
    }

    @Test
    @DisplayName("REV-13 B3 · un tercero que conoce el desafioId no lo quema: su duenio lo sigue verificando")
    void terceroNoQuemaElDesafio() {
        var d = stepUp.abrir("ADMIN", Optional.empty(), como(operador));
        assertThatThrownBy(() -> stepUp.verificar(d.id(), CODIGO, como(UUID.randomUUID())))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(stepUp.verificar(d.id(), CODIGO, como(operador)).jwt()).isNotBlank();
    }

    @Test
    @DisplayName("invalido: el caso de uso tampoco abre un desafio atado con un proposito que no es ADMIN")
    void elCasoDeUsoExigeAdmin() {
        var a = new AtaduraDeEvidencia(
                ENTREGAS,
                "AUTORIZAR_ENTREGA",
                entrega,
                new java.math.BigDecimal("1.00"),
                bo.aportaya.plataforma.dominio.Moneda.BOB);
        assertThatThrownBy(() -> stepUp.abrir("RETIRO", Optional.of(a), como(operador)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
    }
}
