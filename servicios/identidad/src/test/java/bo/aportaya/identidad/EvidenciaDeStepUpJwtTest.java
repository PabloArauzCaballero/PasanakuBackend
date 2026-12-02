package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.infraestructura.EvidenciaDeStepUpJwt;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * La evidencia step-up de los actos de gobierno (GU-11, R10-15) en sus tres niveles (regla 65): la valida (v2 atada a
 * su acto y recurso; v1 en convivencia), los bordes (vence ya, reuso, fin de la convivencia) y lo que se rechaza
 * (firma, sujeto, proposito, audiencia, acr, jti, y la atadura a otro acto, otro recurso u otro servicio). La firma la
 * hace el {@link JwtDecoder} real en produccion; aca se lo reemplaza por un decodificador que devuelve el JWT armado,
 * para probar lo que este adaptador decide DESPUES de la firma. La emision real la cubre {@code
 * StepUpV2ReusoCruzadoTest}.
 */
class EvidenciaDeStepUpJwtTest {

    private static final UUID ACTOR = UUID.fromString("66666666-7777-4888-8999-aaaaaaaaaaaa");
    private static final UUID ROL = UUID.fromString("11111111-2222-4333-8444-555555555555");
    private static final String LEGADA = "aportaya-nucleo-financiero";
    private static final String V1_HASTA = "2026-12-15T00:00:00Z";
    private static final Clock EN_CONVIVENCIA = Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC);
    private static final Clock FIN_DE_CONVIVENCIA = Clock.fixed(Instant.parse(V1_HASTA), ZoneOffset.UTC);

    /** v2 de identidad para retirar el rol ROL. */
    private static final UnaryOperator<Jwt.Builder> V2 = b -> b.audience(List.of(ActoDeGobierno.AUDIENCIA))
            .claim("acto", "RETIRAR_ROL")
            .claim("recurso", ROL.toString());

    @Test
    @DisplayName("correcto: la v2 del propio actor para ESTE acto y ESTE recurso se acepta una sola vez")
    void v2UnaSolaVez() {
        var adaptador = adaptador(V2, EN_CONVIVENCIA);
        assertThat(adaptador.consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isTrue();
        assertThat(adaptador.consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
    }

    @Test
    @DisplayName("correcto: la v2 de un alta no lleva recurso y se acepta; despues del fin de la convivencia tambien")
    void v2DeAlta() {
        UnaryOperator<Jwt.Builder> alta =
                b -> b.audience(List.of(ActoDeGobierno.AUDIENCIA)).claim("acto", "CREAR_ROL");
        assertThat(adaptador(alta, FIN_DE_CONVIVENCIA).consumir(ACTOR, "evidencia", ActoDeGobierno.CREAR_ROL, null))
                .isTrue();
    }

    @Test
    @DisplayName("limite: la v1 (aud legada, sin acto) sirve en convivencia y deja de servir al llegar v1-hasta")
    void v1SoloEnConvivencia() {
        assertThat(adaptador(UnaryOperator.identity(), EN_CONVIVENCIA)
                        .consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isTrue();
        assertThat(adaptador(UnaryOperator.identity(), FIN_DE_CONVIVENCIA)
                        .consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
    }

    @Test
    @DisplayName("limite: vencida un segundo antes se rechaza aunque la firma valga")
    void vencida() {
        assertThat(adaptador(V2.andThen(b -> b.expiresAt(Instant.parse("2026-12-02T11:59:59Z")))::apply, EN_CONVIVENCIA)
                        .consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
    }

    @Test
    @DisplayName("invalido R10-15: la v2 de otro acto, otro recurso, otro servicio, con monto o un alta con recurso")
    void atadaAOtraCosa() {
        List<UnaryOperator<Jwt.Builder>> malas = List.of(
                b -> V2.apply(b).claim("acto", "EDITAR_ROL"),
                b -> V2.apply(b).claim("recurso", UUID.randomUUID().toString()),
                b -> V2.apply(b).claims(c -> c.remove("recurso")),
                b -> V2.apply(b).audience(List.of(LEGADA)),
                b -> V2.apply(b).claim("monto", "0.00").claim("moneda", "BOB"),
                // La evidencia de un retiro de nucleo, tal como la emite identidad (aud nucleo, acto de nucleo).
                b -> b.claim("acto", "APROBAR_RETIRO")
                        .claim("recurso", ROL.toString())
                        .claim("monto", "1500.00")
                        .claim("moneda", "BOB"));
        for (UnaryOperator<Jwt.Builder> mala : malas) {
            assertThat(adaptador(mala, EN_CONVIVENCIA).consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                    .isFalse();
        }
        UnaryOperator<Jwt.Builder> altaConRecurso = b -> b.audience(List.of(ActoDeGobierno.AUDIENCIA))
                .claim("acto", "CREAR_ROL")
                .claim("recurso", ROL.toString());
        assertThat(adaptador(altaConRecurso, EN_CONVIVENCIA)
                        .consumir(ACTOR, "evidencia", ActoDeGobierno.CREAR_ROL, null))
                .isFalse();
    }

    @Test
    @DisplayName("invalido: otro sujeto, otro proposito, sin acr mfa, otro emisor, jti no UUID o v1 de otra audiencia")
    void invalidas() {
        List<UnaryOperator<Jwt.Builder>> malas = List.of(
                b -> V2.apply(b).subject(UUID.randomUUID().toString()),
                b -> V2.apply(b).claim("proposito", "RETIRO"),
                b -> V2.apply(b).claim("acr", "pwd"),
                b -> V2.apply(b).claim("iss", "otro-emisor"),
                b -> V2.apply(b).jti("no-es-un-uuid"),
                b -> b.audience(List.of("aportaya")));
        for (UnaryOperator<Jwt.Builder> mala : malas) {
            assertThat(adaptador(mala, EN_CONVIVENCIA).consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                    .isFalse();
        }
    }

    @Test
    @DisplayName("invalido: sin evidencia, sin acto o con firma rota no hay step-up")
    void sinEvidenciaOFirmaRota() {
        var adaptador = adaptador(V2, EN_CONVIVENCIA);
        assertThat(adaptador.consumir(ACTOR, null, ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
        assertThat(adaptador.consumir(ACTOR, " ", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
        assertThat(adaptador.consumir(ACTOR, "evidencia", null, ROL)).isFalse();

        JwtDecoder firmaRota = token -> {
            throw new BadJwtException("firma invalida");
        };
        assertThat(new EvidenciaDeStepUpJwt(
                                firmaRota, new ConsumoDeEvidenciaEnMemoria(), LEGADA, V1_HASTA, EN_CONVIVENCIA)
                        .consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isFalse();
    }

    @Test
    @DisplayName("arranque: v1-hasta es configuracion sin tope en codigo; vacia, nula o sin zona no levanta")
    void configuracionDeLaConvivencia() {
        JwtDecoder nada = token -> null;
        for (String mala : new String[] {null, "", " ", "2027-01-31T00:00:00", "mañana"}) {
            assertThatThrownBy(() -> new EvidenciaDeStepUpJwt(
                            nada, new ConsumoDeEvidenciaEnMemoria(), LEGADA, mala, EN_CONVIVENCIA))
                    .as("v1-hasta=%s", mala)
                    .isInstanceOf(IllegalStateException.class);
        }
        // R10-16: una prorroga decidida por Pablo se configura, no choca contra una fecha del codigo.
        var prorroga = new EvidenciaDeStepUpJwt(
                token -> Jwt.withTokenValue(token)
                        .header("alg", "RS256")
                        .claim("iss", "aportaya-identidad")
                        .audience(List.of(LEGADA))
                        .subject(ACTOR.toString())
                        .claim("proposito", "ADMIN")
                        .claim("acr", "mfa")
                        .jti(UUID.randomUUID().toString())
                        .issuedAt(Instant.parse("2026-12-20T00:00:00Z"))
                        .expiresAt(Instant.parse("2026-12-20T00:04:00Z"))
                        .build(),
                new ConsumoDeEvidenciaEnMemoria(),
                LEGADA,
                "2027-01-31T00:00:00-04:00",
                Clock.fixed(Instant.parse("2026-12-20T00:01:00Z"), ZoneOffset.UTC));
        assertThat(prorroga.consumir(ACTOR, "evidencia", ActoDeGobierno.RETIRAR_ROL, ROL))
                .isTrue();
    }

    private static EvidenciaDeStepUpJwt adaptador(UnaryOperator<Jwt.Builder> ajuste, Clock reloj) {
        String jti = UUID.randomUUID().toString();
        Instant ahora = reloj.instant();
        JwtDecoder decodificador = token -> ajuste.apply(Jwt.withTokenValue(token)
                        .header("alg", "RS256")
                        .claim("iss", "aportaya-identidad")
                        .audience(List.of(LEGADA))
                        .subject(ACTOR.toString())
                        .claim("proposito", "ADMIN")
                        .claim("acr", "mfa")
                        .jti(jti)
                        .issuedAt(ahora.minusSeconds(5))
                        .expiresAt(ahora.plusSeconds(240)))
                .build();
        return new EvidenciaDeStepUpJwt(decodificador, new ConsumoDeEvidenciaEnMemoria(), LEGADA, V1_HASTA, reloj);
    }
}
