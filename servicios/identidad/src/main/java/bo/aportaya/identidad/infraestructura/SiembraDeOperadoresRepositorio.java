package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-197 · Lo que la siembra necesita leer y la cuenta de sistema que figura otorgando los roles. */
@Component
public class SiembraDeOperadoresRepositorio {

    /** Id estable: la segunda corrida y la segunda replica encuentran la misma fila. */
    public static final UUID OTORGANTE = UUID.fromString("00000000-0000-4000-8000-0000000000d7");

    public record Rol(UUID id, String codigo, String nombre, String departamento, boolean raiz) {}

    /** Los roles de fabrica que se le pueden dar a una persona del personal, sin los retirados. */
    public List<Rol> rolesInternos(DSLContext dsl) {
        return dsl
                .fetch(
                        """
                        SELECT id, codigo, nombre, ambito, departamento, clase_catalogo FROM identidad.rol
                         WHERE es_sistema AND retirado_en IS NULL AND ambito = 'GLOBAL' ORDER BY codigo
                        """)
                .stream()
                .filter(f -> RolesParaPersonalInterno.admiteAsignacionNueva(
                        f.get("codigo", String.class), "GLOBAL", f.get("clase_catalogo", String.class)))
                .map(f -> new Rol(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("nombre", String.class),
                        f.get("departamento", String.class),
                        RolesParaPersonalInterno.esRaiz(f.get("clase_catalogo", String.class))))
                .toList();
    }

    /** Una corrida a la vez entre replicas, hasta el fin de la transaccion. */
    public void serializar(DSLContext dsl) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('siembra-de-operadores', 0))");
    }

    public Optional<UUID> porCorreo(DSLContext dsl, String correo) {
        return dsl.fetchOptional("SELECT id FROM identidad.usuario WHERE lower(correo) = ? LIMIT 1", correo)
                .map(f -> f.get(0, UUID.class));
    }

    /**
     * Quien figura en {@code asignacion_rol.otorgada_por}: la base exige a alguien distinto del beneficiario (R-SEG-07).
     * No es una persona: esta suspendida, sin clave, sin correo y sin roles, asi que no puede entrar.
     */
    public void asegurarOtorgante(DSLContext dsl, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, estado, nivel_kyc,
                       idioma, zona_horaria, fecha_registro)
                VALUES (?, 'SYS-SIEMBRA', 'Siembra', 'de operadores', ?, 'SUSPENDIDO', 'NINGUNO', 'ES_BO',
                        'America/La_Paz', ?::timestamptz)
                ON CONFLICT DO NOTHING
                """,
                OTORGANTE,
                telefonoSintetico(dsl),
                ahora);
        dsl.execute(
                """
                INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo)
                SELECT ?, ?, 'SISTEMAS', 'Cuenta de sistema'
                 WHERE NOT EXISTS (SELECT 1 FROM identidad.usuario_interno WHERE usuario_id = ?)
                """,
                OTORGANTE,
                OTORGANTE,
                OTORGANTE);
    }

    /**
     * El modelo exige un telefono unico y la lista no lo trae. {@code +999} no esta asignado a ningun pais (UIT, E.164):
     * no puede ser el numero de nadie y el ingreso, que solo admite {@code +591}, no lo acepta como usuario.
     */
    public String telefonoSintetico(DSLContext dsl) {
        return dsl.fetchSingle(
                        """
                        SELECT '+999' || lpad((coalesce(max(substring(telefono_e164 FROM 5)::bigint), 0) + 1)::text, 9, '0')
                          FROM identidad.usuario WHERE telefono_e164 ~ '^\\+999[0-9]{9}$'
                        """)
                .get(0, String.class);
    }
}
