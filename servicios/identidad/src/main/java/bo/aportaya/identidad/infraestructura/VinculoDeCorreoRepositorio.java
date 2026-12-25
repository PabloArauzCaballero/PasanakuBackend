package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El correo de la cuenta cuando lo cambia una recuperacion asistida (CU-09 §4b). */
@Component
public class VinculoDeCorreoRepositorio {

    /** Un codigo ligado a un expediente, este en el estado que este. */
    public boolean esDeUnaAsistida(DSLContext dsl, UUID token) {
        return dsl.fetchExists(
                dsl.selectOne().from("identidad.recuperacion_asistida").where("token_id = ?", token));
    }

    public boolean esDeOtraCuenta(DSLContext dsl, String correo, UUID usuario) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.usuario")
                .where("lower(correo) = lower(?) AND id <> ?", correo, usuario));
    }

    public java.util.Optional<String> actual(DSLContext dsl, UUID usuario) {
        return dsl.fetchOptional("SELECT correo FROM identidad.usuario WHERE id = ?", usuario)
                .map(f -> f.get("correo", String.class));
    }

    public void quitarAutenticador(DSLContext dsl, UUID usuario) {
        dsl.execute(
                """
                UPDATE identidad.factor_mfa SET activo = false, es_principal = false
                WHERE usuario_id = ? AND tipo = 'TOTP' AND activo
                """,
                usuario);
    }

    /** La prueba de que se confirmo es la misma que deja el alta: un token de verificacion consumido con la huella. */
    public void reemplazar(DSLContext dsl, UUID usuario, String correo, String huella, OffsetDateTime ahora) {
        dsl.execute(
                "UPDATE identidad.usuario SET correo = ?, correo_verificado_en = ?::timestamptz WHERE id = ?",
                correo,
                ahora,
                usuario);
        dsl.execute(
                """
                INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito, hash_token,
                algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en, expira_en, consumido_en,
                intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario, correlation_id, clave_idempotencia,
                firma_hmac)
                SELECT gen_random_uuid(), ?, p.id, 'OTP', 'VERIFICACION_CORREO', gen_random_uuid()::text, 'HMAC-SHA256',
                       'CORREO', ?, 'CONSUMIDO', ?::timestamptz, ?::timestamptz, ?::timestamptz, 0, 1, 0,
                       '0.0.0.0'::inet, 'recuperacion-asistida', gen_random_uuid(), gen_random_uuid()::text, ?
                  FROM identidad.politica_token p
                 WHERE p.proposito = 'VERIFICACION_CORREO' AND p.vigente_desde <= ?::timestamptz
                 ORDER BY p.vigente_desde DESC LIMIT 1
                """,
                usuario,
                TextoDeVerificacion.enmascarar(correo),
                ahora,
                ahora,
                ahora,
                huella,
                ahora);
    }
}
