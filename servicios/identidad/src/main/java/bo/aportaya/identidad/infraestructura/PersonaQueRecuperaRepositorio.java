package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que hay que saber de una persona para dejarla recuperar su clave por su cuenta (CU-09 §4), y levantarle el freno. */
@Component
public class PersonaQueRecuperaRepositorio {

    /**
     * El dispositivo de esa persona con esa huella, si ya lo uso con su clave (la fila nace despues de acertarla). Los
     * pedidos hechos desde el tienen su propio cupo: quien pide desde otro lado no se lo gasta.
     */
    public Optional<UUID> dispositivoConocido(DSLContext dsl, UUID usuarioId, String huella) {
        return dsl.fetchOptional(
                        """
                        SELECT id FROM identidad.dispositivo
                        WHERE usuario_id = ? AND huella = ? AND revocado_en IS NULL
                        """,
                        usuarioId,
                        huella)
                .map(fila -> fila.get("id", UUID.class));
    }

    /** Una ficha de personal interno o de cuenta de servicio, aunque hoy no tenga ningun rol vigente. */
    public boolean esPersonalInternoODeServicio(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.usuario u")
                .where(
                        """
                        u.id = ? AND (EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id)
                                   OR EXISTS (SELECT 1 FROM identidad.cuenta_servicio c WHERE c.usuario_id = u.id))
                        """,
                        usuarioId));
    }

    /** Un freno que no es el de los intentos (fraude, orden, pedido de la persona): por autoservicio no se recupera. */
    public boolean tieneOtroBloqueo(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.bloqueo_cuenta")
                .where(
                        """
                        usuario_id = ? AND motivo <> 'INTENTOS_FALLIDOS' AND liberada_en IS NULL
                        AND (desbloquea_en IS NULL OR desbloquea_en > ?::timestamptz)
                        """,
                        usuarioId,
                        ahora));
    }

    /** Probo que controla su correo: el freno por intentos deja de tener sentido. Los demas frenos no se tocan. */
    public void levantarFrenoPorIntentos(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.bloqueo_cuenta SET liberada_en = ?::timestamptz
                WHERE usuario_id = ? AND motivo = 'INTENTOS_FALLIDOS' AND liberada_en IS NULL
                """,
                ahora,
                usuarioId);
    }
}
