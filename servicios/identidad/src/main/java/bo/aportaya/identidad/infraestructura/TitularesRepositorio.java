package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.USUARIO;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * H4.S3.M4 (AMB-F10) · el nombre y el contacto de los titulares que {@code kyc} necesita para la cola del backoffice y
 * el cotejo de titularidad. kyc no los copia a su base: se los pide al dueno, y cada lectura queda en
 * {@code comun.registro_acceso_datos} (lo escribe {@link ParticipantesRepositorio#registrarLectura}, la misma bitacora
 * de lectura de datos personales que usa CU-134; no se crea otra).
 */
@Repository
public class TitularesRepositorio {

    public record Titular(
            UUID usuarioId,
            String nombres,
            String apellidos,
            String telefono,
            String correo,
            java.time.LocalDate fechaNacimiento) {}

    /** CU-15 · nada mas que el nombre: ni telefono ni correo salen de la base para esto. Vacio si no existe. */
    public Optional<String> nombreCompleto(DSLContext dsl, UUID usuarioId) {
        return dsl.select(USUARIO.NOMBRES, USUARIO.APELLIDOS)
                .from(USUARIO)
                .where(USUARIO.ID.eq(usuarioId))
                .fetchOptional(f -> (f.value1().strip() + " " + f.value2().strip()).strip());
    }

    /** Solo los que existen: lo mismo que la cola mostraba con su JOIN a {@code usuario}. */
    public List<Titular> de(DSLContext dsl, Collection<UUID> usuarioIds) {
        return dsl.select(
                        USUARIO.ID,
                        USUARIO.NOMBRES,
                        USUARIO.APELLIDOS,
                        USUARIO.TELEFONO_E164,
                        USUARIO.CORREO,
                        USUARIO.FECHA_NACIMIENTO)
                .from(USUARIO)
                .where(USUARIO.ID.in(usuarioIds))
                .fetch(f -> new Titular(
                        f.get(USUARIO.ID),
                        f.get(USUARIO.NOMBRES),
                        f.get(USUARIO.APELLIDOS),
                        f.get(USUARIO.TELEFONO_E164),
                        f.get(USUARIO.CORREO),
                        f.get(USUARIO.FECHA_NACIMIENTO)));
    }
}
