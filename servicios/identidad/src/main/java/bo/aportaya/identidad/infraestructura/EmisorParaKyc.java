package bo.aportaya.identidad.infraestructura;

import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * H4.S3.M4 · los dos tokens que identidad firma para {@code kyc}, con la misma clave que publica el JWKS (ADR-024: el
 * unico emisor). Aparte de {@link EmisorDeAcceso} por tamano (el barrido corta en 300 lineas).
 *
 * <ul>
 *   <li><b>Token de alta</b> (AMB-F4): permiso de la persona recien registrada para completar SU expediente, que ahora
 *       vive en kyc. kyc lo valida con el JWKS: ya no hay una pimienta compartida entre los dos servicios. Audiencia
 *       propia ({@code aportaya-kyc}) y {@code proposito}: no lleva rol ni permisos, asi que ninguna guardia de permiso
 *       lo deja pasar como sesion, y no sirve para otra cosa que el expediente de {@code sub}.
 *   <li><b>Credencial de servicio</b> (AMB-F11): el alta CU-01 corre sin sesion y tiene que hablarle a kyc. identidad
 *       no inicia sesion contra si misma: firma un token de vida corta con el rol {@code SERVICIO_IDENTIDAD}, sin
 *       permisos y sin {@code sesion_id} (no hay sesion que revocar; vence solo). Ninguna persona porta ese rol.
 * </ul>
 */
@Component
public class EmisorParaKyc {

    public static final String AUDIENCIA_KYC = "aportaya-kyc";
    public static final String PROPOSITO_ALTA = "alta-expediente";
    public static final String ROL_DE_SERVICIO = "SERVICIO_IDENTIDAD";

    private final EmisorDeAcceso emisor;

    public EmisorParaKyc(EmisorDeAcceso emisor) {
        this.emisor = emisor;
    }

    public EmisorDeAcceso.Emitido tokenDeAlta(UUID usuarioId, Duration vigencia) {
        Instant ahora = Instant.now();
        Instant vence = ahora.plus(vigencia);
        return emisor.firmar(
                new JWTClaimsSet.Builder()
                        .issuer(ReclamosDeIdentidad.EMISOR)
                        .audience(AUDIENCIA_KYC)
                        .subject(usuarioId.toString())
                        .jwtID(UUID.randomUUID().toString())
                        .issueTime(Date.from(ahora))
                        .expirationTime(Date.from(vence))
                        .claim("proposito", PROPOSITO_ALTA)
                        .build(),
                vence);
    }

    public EmisorDeAcceso.Emitido deServicio(UUID proceso, Duration vigencia) {
        Instant ahora = Instant.now();
        Instant vence = ahora.plus(vigencia);
        return emisor.firmar(
                new JWTClaimsSet.Builder()
                        .issuer(ReclamosDeIdentidad.EMISOR)
                        .audience(ReclamosDeIdentidad.AUDIENCIA_DE_CREDENCIAL_DE_SERVICIO_KYC)
                        .subject(proceso.toString())
                        .jwtID(UUID.randomUUID().toString())
                        .issueTime(Date.from(ahora))
                        .expirationTime(Date.from(vence))
                        .claim("rol", ROL_DE_SERVICIO)
                        .claim("permisos", List.of())
                        .claim("dispositivo", "servicio")
                        .build(),
                vence);
    }
}
