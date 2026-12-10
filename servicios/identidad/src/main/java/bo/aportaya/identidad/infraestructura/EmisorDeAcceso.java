package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El unico emisor de tokens del sistema (ADR-024).
 *
 * <p>RS256 y no HS256: con clave simetrica los catorce servicios tendrian que conocer
 * el secreto de firma, y entonces cualquiera de ellos podria emitir un token de
 * administrador. Con clave asimetrica **solo identidad firma** y los otros trece solo
 * verifican.
 *
 * <p>Los reclamos son los que fija el ADR: {@code sub}, {@code rol}, {@code permisos},
 * {@code nivel_diligencia}, {@code dispositivo}, {@code exp} y {@code jti}. Ni uno mas:
 * un token es un dato que viaja por catorce procesos y queda en logs y trazas, asi que
 * lo que no hace falta para autorizar no entra.
 *
 * <p><b>La clave.</b> Viene por configuracion en formato JWK. Si no viene, se genera una
 * al arrancar y **queda solo en memoria**: sirve para desarrollo y para las pruebas de
 * punta a punta, y tiene el precio de que al reiniciar identidad los tokens vivos dejan
 * de validar. En cualquier entorno con datos reales se configura, porque una clave que
 * cambia sola no es una clave.
 *
 * <p><b>Rotacion sin cortar sesiones.</b> Rotar {@code aportaya.jwt.clave-firma} con una sola
 * clave publicada invalida de golpe todo token vivo (la clave vieja desaparece del JWKS y los
 * otros catorce servicios dejan de poder verificarlos). Por eso el JWKS publica DOS claves:
 * la vigente, con la que se firma, y opcionalmente {@code aportaya.jwt.clave-firma-anterior},
 * que solo se publica para que los tokens firmados antes sigan validando hasta que venzan
 * (14 minutos, ver VIGENCIA) — nunca firma. Rotacion: pasar la vigente a «anterior», poner la nueva como
 * vigente, reiniciar; pasada la vida del token, vaciar la «anterior». Cada token lleva el
 * {@code kid} de la clave que lo firmo, que es lo que permite elegir sin probar una por una.
 */
@Component
public class EmisorDeAcceso {

    /** ADR-024: vida corta, porque un token firmado no se puede revocar. */
    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(EmisorDeAcceso.class);

    /**
     * F1.S3.M1: un token de una cuenta suspendida o dada de baja deja de servir en 15
     * minutos como maximo. Los servidores de recurso aceptan {@code exp} con la tolerancia
     * de reloj por omision de Spring ({@code JwtTimestampValidator}, 60 s), asi que la vida
     * del token es el tope menos esa tolerancia. Al suspender se revocan las sesiones y el
     * refresco se niega ({@code PuedeAutenticarse}); lo unico vivo es este token.
     */
    public static final Duration TOPE_TRAS_REVOCAR = Duration.ofMinutes(15);

    public static final Duration TOLERANCIA_DEL_DECODIFICADOR = Duration.ofSeconds(60);

    static final Duration VIGENCIA = TOPE_TRAS_REVOCAR.minus(TOLERANCIA_DEL_DECODIFICADOR);

    private static final int TAMANO_DE_CLAVE = 2048;

    private final RSAKey clave;

    /** Solo se publica, nunca firma: es la ventana de solapamiento de una rotacion. */
    private final RSAKey claveAnterior;

    /** Solo para pruebas: un entorno descartable, donde una clave vacia se genera en memoria. */
    public EmisorDeAcceso(String claveJwk, String claveAnteriorJwk) {
        this(claveJwk, claveAnteriorJwk, true);
    }

    /**
     * F1.L4.M03: <b>falla cerrado salvo en un entorno descartable declarado</b>. Antes el
     * fallo dependia de los nombres de perfil ({@code staging}/{@code production}) y TEST corre
     * con {@code local}: una clave olvidada generaba una en memoria sin que nadie lo notara.
     * Ahora la unica forma de arrancar sin {@code JWT_CLAVE_FIRMA} es declarar
     * {@code aportaya.entorno.descartable=true} (maquina de desarrollo, pruebas).
     */
    @org.springframework.beans.factory.annotation.Autowired
    public EmisorDeAcceso(
            @Value("${aportaya.jwt.clave-firma:}") String claveJwk,
            @Value("${aportaya.jwt.clave-firma-anterior:}") String claveAnteriorJwk,
            @Value("${aportaya.entorno.descartable:false}") boolean entornoDescartable) {
        boolean generada = claveJwk == null || claveJwk.isBlank();
        if (generada && !entornoDescartable) {
            throw new IllegalStateException(
                    "aportaya.jwt.clave-firma vacía fuera de un entorno descartable. Fail closed (ADR-024 / ADR-037,"
                            + " F1.L4.M03): inyectar JWT_CLAVE_FIRMA desde el almacén de secretos, o declarar"
                            + " aportaya.entorno.descartable=true solo en una máquina de desarrollo o de pruebas.");
        }
        this.clave = generada ? generar() : leer(claveJwk, "aportaya.jwt.clave-firma");
        this.claveAnterior = anterior(generada, claveAnteriorJwk, clave);
        if (generada) {
            // **No es un detalle de desarrollo.** ADR-037 pide dos replicas como
            // minimo, y con la clave generada en memoria cada replica firma con la
            // suya y publica su propio JWKS: un token emitido por la primera lo
            // rechaza la segunda, y la sesion se cae sola en cuanto el balanceador
            // cambia de instancia. Sirve para una maquina de desarrollo y para las
            // pruebas, y para nada mas.
            BITACORA.warn("aportaya.jwt.clave-firma vacia: se genero una clave EN MEMORIA. "
                    + "Con mas de una replica los tokens de una no valen en la otra. "
                    + "En cualquier entorno compartido, inyectala desde el almacen de secretos.");
        }
    }

    /**
     * El token de acceso de una sesion ya abierta.
     *
     * @param permisos los efectivos, que CU-08 calculo al asignar el rol. Vacio
     *     significa <b>no puede nada</b>: el token no es una llave maestra.
     */
    public Emitido emitir(
            UUID usuarioId,
            String rol,
            List<String> permisos,
            String nivelDiligencia,
            String dispositivo,
            UUID sesionId) {
        return emitir(usuarioId, rol, permisos, nivelDiligencia, dispositivo, sesionId, false);
    }

    /**
     * Igual, y con {@code restringida} el token lleva {@code alcance=RESTRINGIDO} (CU-134, D-6): la guardia de cada
     * servicio solo lo deja llegar a las rutas {@code @PermitidoEnRestriccion}.
     */
    public Emitido emitir(
            UUID usuarioId,
            String rol,
            List<String> permisos,
            String nivelDiligencia,
            String dispositivo,
            UUID sesionId,
            boolean restringida) {

        Instant ahora = Instant.now();
        Instant vence = ahora.plus(VIGENCIA);

        var constructor = new JWTClaimsSet.Builder()
                .subject(usuarioId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(ahora))
                .expirationTime(Date.from(vence))
                .claim("rol", rol)
                .claim("permisos", permisos)
                .claim("nivel_diligencia", nivelDiligencia)
                .claim("dispositivo", dispositivo);
        if (sesionId != null) constructor.claim("sesion_id", sesionId.toString());
        if (restringida) {
            constructor.claim(SesionDeLaPeticion.RECLAMO_ALCANCE, SesionDeLaPeticion.ALCANCE_RESTRINGIDO);
        }
        return firmar(constructor.build(), vence);
    }

    /**
     * Firma con la clave vigente lo que arme quien emite. Visible en el paquete para {@link EmisorParaKyc} (H4.S3.M4): el
     * token de alta y la credencial de servicio hacia kyc se firman con la MISMA clave que publica el JWKS.
     */
    Emitido firmar(JWTClaimsSet reclamos, Instant vence) {
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(clave.getKeyID())
                            .build(),
                    reclamos);
            jwt.sign(new RSASSASigner(clave));
            return new Emitido(jwt.serialize(), vence);
        } catch (JOSEException imposible) {
            throw new IllegalStateException("No se pudo firmar el token", imposible);
        }
    }

    /** Compatibilidad para emisores de pruebas/otros flujos que no abren una sesión revocable. */
    public Emitido emitir(
            UUID usuarioId, String rol, List<String> permisos, String nivelDiligencia, String dispositivo) {
        return emitir(usuarioId, rol, permisos, nivelDiligencia, dispositivo, null);
    }

    /**
     * La evidencia step-up: prueba de que ESTE usuario paso un segundo factor AHORA, para UNA
     * operacion (contrato docs/auditoria-produccion/contratos/step-up-jwt.md). Firmada con la
     * misma clave que el token de acceso, pero con otra audiencia: un token de acceso no sirve como
     * evidencia ni al reves.
     *
     * @param amr como se probo el factor (`totp`, `otp`, `biometria`); informativo.
     */
    public Emitido emitirEvidencia(
            UUID usuarioId, String proposito, UUID desafioId, String amr, Duration vigencia, String audiencia) {
        return emitirEvidencia(usuarioId, proposito, desafioId, amr, vigencia, audiencia, null);
    }

    /**
     * Step-up v2 (contrato §v2, R10-03): con {@code atadura}, la evidencia lleva la audiencia del servicio que ejecuta
     * el acto (no {@code audiencia}) y los claims {@code acto}, {@code recurso}, {@code monto} (cadena decimal exacta)
     * y {@code moneda}. Sin atadura es exactamente la evidencia v1 (convivencia).
     */
    public Emitido emitirEvidencia(
            UUID usuarioId,
            String proposito,
            UUID desafioId,
            String amr,
            Duration vigencia,
            String audiencia,
            bo.aportaya.identidad.dominio.AtaduraDeEvidencia atadura) {
        return emitirEvidencia(usuarioId, proposito, desafioId, amr, vigencia, audiencia, atadura, null);
    }

    /**
     * F1.L4.M17: con {@code huellaDeLigadura} la evidencia de un RETIRO lleva el claim {@code ligadura}: la huella de la
     * cuenta, el destino, el monto, la moneda y la clave que el titular vio al abrir el desafio. Sin ella, la evidencia v1
     * de siempre (convivencia).
     */
    public Emitido emitirEvidencia(
            UUID usuarioId,
            String proposito,
            UUID desafioId,
            String amr,
            Duration vigencia,
            String audiencia,
            bo.aportaya.identidad.dominio.AtaduraDeEvidencia atadura,
            String huellaDeLigadura) {
        Instant ahora = Instant.now();
        Instant vence = ahora.plus(vigencia);
        var constructor = new JWTClaimsSet.Builder();
        if (huellaDeLigadura != null) {
            constructor.claim("ligadura", huellaDeLigadura);
        }
        if (atadura != null) {
            constructor.claim("acto", atadura.acto());
            // R10-15: un acto de gobierno de alta no tiene recurso, y ninguno de gobierno lleva monto.
            if (atadura.recurso() != null) {
                constructor.claim("recurso", atadura.recurso().toString());
            }
            if (atadura.monto() != null) {
                constructor
                        .claim("monto", atadura.montoFirmado())
                        .claim("moneda", atadura.moneda().name());
            }
        }
        var reclamos = constructor
                .issuer("aportaya-identidad")
                .audience(atadura != null ? atadura.audiencia() : audiencia)
                .subject(usuarioId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(ahora))
                .expirationTime(Date.from(vence))
                .claim("proposito", proposito)
                .claim("desafio_id", desafioId.toString())
                .claim("acr", "mfa")
                .claim("amr", List.of(amr))
                .build();
        return firmar(reclamos, vence);
    }

    /**
     * Lo que se publica: la parte publica, y nada mas. La vigente primero; la anterior, si hay
     * una rotacion en curso.
     */
    public Map<String, Object> jwks() {
        var publicas = new java.util.ArrayList<com.nimbusds.jose.jwk.JWK>();
        publicas.add(clave.toPublicJWK());
        if (claveAnterior != null) {
            publicas.add(claveAnterior.toPublicJWK());
        }
        return new JWKSet(publicas).toJSONObject();
    }

    private static RSAKey anterior(boolean vigenteGenerada, String claveAnteriorJwk, RSAKey vigente) {
        if (claveAnteriorJwk == null || claveAnteriorJwk.isBlank()) {
            return null;
        }
        if (vigenteGenerada) {
            // Una vigente generada al arrancar no sobrevive al reinicio: publicar una «anterior»
            // al lado de ella no rota nada y esconde que la configuracion esta incompleta.
            throw new IllegalStateException(
                    "aportaya.jwt.clave-firma-anterior sin aportaya.jwt.clave-firma: no hay nada que rotar");
        }
        RSAKey previa = leer(claveAnteriorJwk, "aportaya.jwt.clave-firma-anterior");
        if (previa.getKeyID() == null || previa.getKeyID().equals(vigente.getKeyID())) {
            // Dos claves con el mismo kid hacen que el verificador elija una al azar.
            throw new IllegalStateException(
                    "aportaya.jwt.clave-firma-anterior tiene que traer un kid distinto al de la vigente");
        }
        return previa;
    }

    private static RSAKey generar() {
        try {
            return new RSAKeyGenerator(TAMANO_DE_CLAVE)
                    .keyID(UUID.randomUUID().toString())
                    .generate();
        } catch (JOSEException imposible) {
            throw new IllegalStateException("No se pudo generar la clave de firma", imposible);
        }
    }

    private static RSAKey leer(String claveJwk, String propiedad) {
        try {
            return RSAKey.parse(claveJwk);
        } catch (java.text.ParseException mal) {
            // Sin el JWK en el mensaje ni como causa: es una clave privada.
            throw new IllegalStateException(propiedad + " no es un JWK RSA valido");
        }
    }

    public record Emitido(String token, Instant expiraEn) {}
}
