package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * El permiso de la persona que acaba de darse de alta para completar SU expediente KYC: subir las fotos y consultar el
 * estado de su verificacion antes de tener sesion. Atado a ESE usuario, con un unico proposito y vencimiento corto
 * (regla 90.1.11): el {@code usuarioId} de la URL no autoriza nada.
 *
 * <p><b>H4.S3.M4 (AMB-F4).</b> El expediente se mudo a {@code kyc}. Antes este token era un HMAC con la pimienta de
 * identidad ({@code web/TokenDeAlta}), y para validarlo kyc habria tenido que conocer esa pimienta. Ahora es un JWT
 * firmado con la clave de identidad ({@link EmisorParaKyc#tokenDeAlta}) que kyc valida contra el JWKS publicado:
 * identidad lo EMITE, kyc lo VALIDA, y no se comparte ningun secreto.
 */
@Service
public class EmitirTokenDeAlta {

    private final EmisorParaKyc emisor;
    private final Duration vigencia;

    public EmitirTokenDeAlta(
            EmisorParaKyc emisor, @Value("${identidad.alta.vigencia-token:PT30M}") Duration vigencia) {
        this.emisor = emisor;
        this.vigencia = vigencia;
    }

    public Emitido emitir(UUID usuarioId) {
        var emitido = emisor.tokenDeAlta(usuarioId, vigencia);
        return new Emitido(emitido.token(), emitido.expiraEn());
    }

    public record Emitido(String token, Instant venceEn) {}
}
