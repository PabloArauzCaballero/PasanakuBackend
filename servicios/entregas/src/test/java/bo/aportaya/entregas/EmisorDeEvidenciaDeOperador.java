package bo.aportaya.entregas;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * DOBLE DECLARADO de {@code identidad} (regla 65) para la evidencia step-up de operador
 * ({@code docs/auditoria-produccion/contratos/step-up-jwt.md}, proposito {@code ADMIN}): publica un JWKS real por HTTP
 * y firma evidencias con RS256. La validacion que se prueba ({@code EvidenciaDeStepUpJwt}) es la de produccion; lo
 * unico simulado es quien firma. Mismo patron que {@code EmisorDeEvidenciaDePrueba} de nucleo-financiero.
 */
final class EmisorDeEvidenciaDeOperador implements AutoCloseable {

    static final String ISS = "aportaya-identidad";
    /** R10-03: la audiencia propia de entregas. */
    static final String AUD = "aportaya-entregas";

    static final String AUD_NUCLEO = "aportaya-nucleo-financiero";

    private final RSAKey clave;
    private final RSAKey claveAjena;
    private final HttpServer servidor;

    EmisorDeEvidenciaDeOperador() {
        try {
            this.clave = new RSAKeyGenerator(2048).keyID("kid-prueba-operador").generate();
            this.claveAjena = new RSAKeyGenerator(2048).keyID("kid-ajeno").generate();
            this.servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            servidor.createContext("/.well-known/jwks.json", intercambio -> {
                byte[] cuerpo =
                        ("{\"keys\":[" + clave.toPublicJWK().toJSONString() + "]}").getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(200, cuerpo.length);
                try (var salida = intercambio.getResponseBody()) {
                    salida.write(cuerpo);
                }
            });
            servidor.setExecutor(Executors.newSingleThreadExecutor());
            servidor.start();
        } catch (JOSEException | IOException e) {
            throw new IllegalStateException("No se pudo armar el doble de identidad", e);
        }
    }

    URI jwksUri() {
        return URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/.well-known/jwks.json");
    }

    @Override
    public void close() {
        servidor.stop(0);
    }

    /** Lo que la evidencia confirma (contrato v2, R10-03): acto, entrega y neto con su moneda. */
    record Firma(String acto, UUID entrega, String monto, String moneda) {}

    /** El neto de las entregas fondeadas de las pruebas: Bs 6.000. */
    static Firma autorizar(UUID entrega) {
        return new Firma("AUTORIZAR_ENTREGA", entrega, "6000.00", "BOB");
    }

    static Firma emitir(UUID entrega) {
        return new Firma("EMITIR_DESEMBOLSO", entrega, "6000.00", "BOB");
    }

    /** CORRECTO: todos los claims del contrato v2, vigente, jti nuevo. */
    String correcta(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "ADMIN", AUD, true, 300), f), clave);
    }

    /** LIMITE: el mismo jti en dos evidencias. */
    String conJti(UUID operador, UUID jti, Firma f) {
        return firmar(atada(base(operador, jti, "ADMIN", AUD, true, 300), f), clave);
    }

    /** LIMITE: vencio hace un segundo (sin margen). */
    String vencida(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "ADMIN", AUD, true, -1), f), clave);
    }

    /** INVALIDO: firmada con una clave que el JWKS no publica. */
    String firmaAjena(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "ADMIN", AUD, true, 300), f), claveAjena);
    }

    /** INVALIDO: de otra persona. */
    String deOtro(Firma f) {
        return firmar(atada(base(UUID.randomUUID(), UUID.randomUUID(), "ADMIN", AUD, true, 300), f), clave);
    }

    /** INVALIDO: la evidencia del RETIRO del participante no firma actos de operador. */
    String deRetiro(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "RETIRO", AUD, true, 300), f), clave);
    }

    /** INVALIDO (R10-03): la audiencia de NUCLEO (la de antes): una evidencia de otro servicio no sirve aca. */
    String otraAudiencia(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "ADMIN", AUD_NUCLEO, true, 300), f), clave);
    }

    /** INVALIDO: sin acr=mfa. */
    String sinMfa(UUID operador, Firma f) {
        return firmar(atada(base(operador, UUID.randomUUID(), "ADMIN", AUD, false, 300), f), clave);
    }

    /** INVALIDO (R10-03): una evidencia v1, sin acto, recurso ni monto. */
    String sinAtadura(UUID operador) {
        return firmar(base(operador, UUID.randomUUID(), "ADMIN", AUD, true, 300), clave);
    }

    /** CUENTA_DESTINO · la persona confirma donde cobra. Cada parametro que no cuadra es un caso invalido. */
    String deCuenta(UUID persona, String proposito, String audiencia, String huella, boolean mfa, long segundosDeVida) {
        return firmar(
                base(persona, UUID.randomUUID(), proposito, audiencia, mfa, segundosDeVida)
                        .claim("ligadura", huella),
                clave);
    }

    String deCuentaConFirmaAjena(UUID persona, String huella) {
        return firmar(
                base(persona, UUID.randomUUID(), "CUENTA_DESTINO", AUD, true, 300)
                        .claim("ligadura", huella),
                claveAjena);
    }

    private static JWTClaimsSet.Builder atada(JWTClaimsSet.Builder b, Firma f) {
        return b.claim("acto", f.acto())
                .claim("recurso", f.entrega().toString())
                .claim("monto", f.monto())
                .claim("moneda", f.moneda());
    }

    private static JWTClaimsSet.Builder base(
            UUID sub, UUID jti, String proposito, String aud, boolean mfa, long segundosDeVida) {
        Instant ahora = Instant.now();
        var b = new JWTClaimsSet.Builder()
                .issuer(ISS)
                .audience(aud)
                .subject(sub.toString())
                .jwtID(jti.toString())
                .issueTime(Date.from(ahora.minusSeconds(Math.max(0, -segundosDeVida) + 10)))
                .expirationTime(Date.from(ahora.plusSeconds(segundosDeVida)))
                .claim("proposito", proposito)
                .claim("amr", List.of("totp"));
        return mfa ? b.claim("acr", "mfa") : b;
    }

    private static String firmar(JWTClaimsSet.Builder claims, RSAKey conQue) {
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(conQue.getKeyID())
                            .build(),
                    claims.build());
            jwt.sign(new RSASSASigner(conQue));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("No se pudo firmar la evidencia de prueba", e);
        }
    }
}
