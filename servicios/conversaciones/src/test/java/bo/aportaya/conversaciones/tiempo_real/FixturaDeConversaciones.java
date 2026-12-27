package bo.aportaya.conversaciones.tiempo_real;

import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jooq.DSLContext;

/**
 * Filas SINTETICAS del modelo 17 para las pruebas de L2: usuarios, conversaciones y participantes como los deja L1
 * (CU-151). Escribe con el rol dueno de la base de prueba; nunca datos reales (regla 97.6).
 */
final class FixturaDeConversaciones {

    private static final AtomicLong TELEFONO = new AtomicLong(70_000_000L + (System.nanoTime() % 9_000_000L));

    private final DSLContext dsl;

    FixturaDeConversaciones(DSLContext dsl) {
        this.dsl = dsl;
    }

    UUID usuario() {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Chat', 'Sintetico', ?, DATE '1990-01-01', 'ACTIVO', 'COMPLETO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "CHT-" + SufijoUnico.nuevo(),
                "+591" + TELEFONO.incrementAndGet());
        return id;
    }

    /** Una conversacion ACTIVA con su cliente y un miembro del socio como participantes (CU-151 de L1). */
    UUID conversacion(UUID cliente, UUID socio, UUID miembro) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO conversaciones.conversacion
                    (id, cliente_id, socio_comercial_id, nombre_socio, estado, ultima_secuencia, ultima_version)
                VALUES (?, ?, ?, 'Socio sintetico', 'ACTIVA', 0, 0)
                """,
                id,
                cliente,
                socio);
        participante(id, cliente, "CLIENTE");
        if (miembro != null) {
            participante(id, miembro, "SOCIO");
        }
        return id;
    }

    void participante(UUID conversacion, UUID usuario, String lado) {
        dsl.execute(
                """
                INSERT INTO conversaciones.participante_conversacion
                    (id, conversacion_id, usuario_id, lado, ultima_secuencia_entregada, ultima_secuencia_leida,
                     actualizado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, 0, 0, now())
                """,
                conversacion,
                usuario,
                lado);
    }

    /** Un miembro en la replica {@code miembro_socio_chat} (Ola 2; doble declarado hasta que publique). */
    void miembro(UUID socio, UUID usuario, String rol, boolean activo) {
        dsl.execute(
                """
                INSERT INTO conversaciones.miembro_socio_chat
                    (id, socio_comercial_id, usuario_id, rol, activo, version_origen, actualizado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, 1, now())
                ON CONFLICT (socio_comercial_id, usuario_id)
                DO UPDATE SET rol = EXCLUDED.rol, activo = EXCLUDED.activo,
                              version_origen = miembro_socio_chat.version_origen + 1, actualizado_en = now()
                """,
                socio,
                usuario,
                rol,
                activo);
    }

    void apagarVisto(UUID conversacion, UUID usuario) {
        dsl.execute(
                """
                UPDATE conversaciones.participante_conversacion SET visto_desactivado = true, actualizado_en = now()
                WHERE conversacion_id = ? AND usuario_id = ?
                """,
                conversacion,
                usuario);
    }

    void apagarVistoGlobal(UUID usuario) {
        dsl.execute(
                """
                INSERT INTO conversaciones.preferencia_chat (id, usuario_id, visto_desactivado_global, actualizado_en)
                VALUES (gen_random_uuid(), ?, true, now())
                ON CONFLICT (usuario_id) DO UPDATE SET visto_desactivado_global = true, actualizado_en = now()
                """,
                usuario);
    }

    /** Lleva el evento {@code version} de la conversacion fuera de la ventana del feed (sin borrar: append-only). */
    void eventoViejo(UUID conversacion, String tipo, String datos, int diasAtras) {
        long version = dsl.fetchOne(
                        """
                        UPDATE conversaciones.conversacion SET ultima_version = ultima_version + 1 WHERE id = ?
                        RETURNING ultima_version
                        """,
                        conversacion)
                .get(0, Long.class);
        dsl.execute(
                """
                INSERT INTO conversaciones.evento_conversacion (id, conversacion_id, version, tipo, datos, ocurrido_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?::jsonb, now() - make_interval(days => ?))
                """,
                conversacion,
                version,
                tipo,
                datos,
                diasAtras);
    }
}
