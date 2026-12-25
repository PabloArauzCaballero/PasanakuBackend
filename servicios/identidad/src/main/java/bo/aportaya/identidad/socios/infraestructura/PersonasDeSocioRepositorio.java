package bo.aportaya.identidad.socios.infraestructura;

import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio.EstadoDeAcceso;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * CU-143, CU-145 (E7) · la persona detras del usuario de un socio: quien es, su nivel de KYC y en que esta su acceso al
 * portal. El acceso se deduce de lo que ya se guarda (rol vigente, segundo factor confirmado y credencial, y la ultima
 * invitacion); no hay una columna de estado que pueda quedar vieja.
 */
@Repository
public class PersonasDeSocioRepositorio {

    private static final String PERSONA =
            """
            SELECT u.id, u.nombres, u.apellidos, u.correo, u.nivel_kyc,
                   EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                            WHERE a.usuario_id = u.id AND r.codigo = 'ANUNCIANTE' AND a.revocada_en IS NULL) AS con_rol,
                   EXISTS (SELECT 1 FROM identidad.factor_mfa f
                            WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL)
                   AND EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id) AS puede_entrar,
                   (SELECT max(t.expira_en) FROM identidad.token_verificacion t
                     WHERE t.usuario_id = u.id AND t.proposito = 'INVITACION_SOCIO' AND t.estado IN ('EMITIDO', 'ENVIADO')
                       AND t.expira_en > ?::timestamptz) AS vence_en,
                   EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id) AS interno
              FROM identidad.usuario u
             WHERE u.eliminado_en IS NULL
            """;

    public List<PersonaDeSocio> porIds(DSLContext dsl, Collection<UUID> ids, OffsetDateTime ahora) {
        String lista = ids.stream().map(UUID::toString).collect(Collectors.joining(","));
        return dsl.fetch(PERSONA + " AND u.id::text = ANY (string_to_array(?, ','))", ahora, lista)
                .map(PersonasDeSocioRepositorio::persona);
    }

    /** Solo participantes: el correo de alguien del equipo interno no se confirma. */
    public Optional<PersonaDeSocio> porCorreo(DSLContext dsl, String correo, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        PERSONA
                                + " AND lower(u.correo) = ? AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno i"
                                + " WHERE i.usuario_id = u.id)",
                        ahora,
                        correo)
                .map(PersonasDeSocioRepositorio::persona);
    }

    public boolean telefonoOcupado(DSLContext dsl, String telefono) {
        return dsl.fetchExists(dsl.selectOne().from("identidad.usuario").where("telefono_e164 = ?", telefono));
    }

    /**
     * La cuenta de quien solo usa el portal: PRE_REGISTRO y sin KYC. No es cliente de la app ni ocupa lugar en el piloto;
     * si un dia abre su cuenta con ese correo, retoma esta misma (una persona, una cuenta).
     */
    public UUID crear(
            DSLContext dsl,
            String nombres,
            String apellidos,
            String correo,
            String telefono,
            LocalDate fechaNacimiento,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc,
                     idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, ?, ?, ?, ?, ?::date, 'PRE_REGISTRO', 'NINGUNO', 'es', 'America/La_Paz', ?::timestamptz)
                """,
                id,
                "SC-" + id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT),
                nombres,
                apellidos,
                telefono,
                correo,
                fechaNacimiento,
                ahora);
        return id;
    }

    private static PersonaDeSocio persona(Record f) {
        OffsetDateTime vence = f.get("vence_en", OffsetDateTime.class);
        String correo = f.get("correo", String.class);
        EstadoDeAcceso acceso;
        if (!f.get("con_rol", Boolean.class)) {
            acceso = EstadoDeAcceso.SIN_ACCESO;
        } else if (f.get("puede_entrar", Boolean.class)) {
            acceso = EstadoDeAcceso.ACTIVO;
        } else {
            acceso = vence == null ? EstadoDeAcceso.INVITACION_VENCIDA : EstadoDeAcceso.INVITACION_PENDIENTE;
        }
        return new PersonaDeSocio(
                f.get("id", UUID.class),
                f.get("nombres", String.class),
                f.get("apellidos", String.class),
                correo == null ? null : TokensDeCuentaRepositorio.enmascarar(correo),
                f.get("nivel_kyc", String.class),
                acceso,
                acceso == EstadoDeAcceso.INVITACION_PENDIENTE ? vence : null,
                f.get("interno", Boolean.class));
    }
}
