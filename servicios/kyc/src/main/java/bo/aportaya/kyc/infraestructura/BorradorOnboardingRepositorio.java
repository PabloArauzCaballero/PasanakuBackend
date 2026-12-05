package bo.aportaya.kyc.infraestructura;

import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * Persistencia del borrador de onboarding.
 *
 * <p>H4.S3.M4 (AMB-F5, opcion a): es la mitad de kyc del {@code BorradorOnboardingRepositorio} de identidad, con el
 * mismo SQL sobre {@code kyc.borrador_onboarding}. Lo que leia tablas de identidad se fue: la validacion del token de
 * correo ({@code identidad.token_verificacion}) ahora la contesta identidad por su API antes de llegar aca, y la cuenta
 * incompleta ({@code identidad.usuario}) la arma identidad con el documento que kyc le devuelve.
 */
@Repository
public class BorradorOnboardingRepositorio {

    /** Cuanto vive un borrador sin tocarse. */
    static final int DIAS_DE_VIGENCIA = 7;

    /** El borrador vigente de ese correo, si hay uno. */
    public Optional<BorradorOnboardingDatos> vigente(DSLContext dsl, String correo, OffsetDateTime ahora) {
        Record fila = dsl.fetchOne(
                """
                SELECT correo, telefono_e164, nombres, apellidos, fecha_nacimiento, tipo_documento,
                       numero_documento, lugar_expedicion, fecha_expiracion, actividad_economica,
                       detalle_actividad, origen_de_fondos, detalle_del_origen, monto_mensual_estimado,
                       paso_pendiente
                  FROM kyc.borrador_onboarding
                 WHERE correo = ? AND expira_en > ?::timestamptz
                """,
                correo,
                ahora);
        return Optional.ofNullable(fila).map(BorradorOnboardingRepositorio::mapearBorrador);
    }

    /** Idempotente: borrar un borrador que no existe no es un error. */
    public void eliminar(DSLContext dsl, String correo) {
        dsl.execute("DELETE FROM kyc.borrador_onboarding WHERE correo = ?", correo);
    }

    public BorradorOnboardingDatos guardar(
            DSLContext dsl, BorradorOnboardingDatos datosBorrador, OffsetDateTime ahora) {
        OffsetDateTime expira = ahora.plusDays(DIAS_DE_VIGENCIA);
        dsl.execute(
                """
                INSERT INTO kyc.borrador_onboarding
                (correo, telefono_e164, nombres, apellidos, fecha_nacimiento, tipo_documento,
                 numero_documento, lugar_expedicion, fecha_expiracion, actividad_economica,
                 detalle_actividad, origen_de_fondos, detalle_del_origen, monto_mensual_estimado,
                 paso_pendiente, actualizado_en, expira_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz)
                ON CONFLICT (correo) DO UPDATE
                SET telefono_e164 = EXCLUDED.telefono_e164,
                    nombres = EXCLUDED.nombres,
                    apellidos = EXCLUDED.apellidos,
                    fecha_nacimiento = EXCLUDED.fecha_nacimiento,
                    tipo_documento = EXCLUDED.tipo_documento,
                    numero_documento = EXCLUDED.numero_documento,
                    lugar_expedicion = EXCLUDED.lugar_expedicion,
                    fecha_expiracion = EXCLUDED.fecha_expiracion,
                    actividad_economica = EXCLUDED.actividad_economica,
                    detalle_actividad = EXCLUDED.detalle_actividad,
                    origen_de_fondos = EXCLUDED.origen_de_fondos,
                    detalle_del_origen = EXCLUDED.detalle_del_origen,
                    monto_mensual_estimado = EXCLUDED.monto_mensual_estimado,
                    paso_pendiente = EXCLUDED.paso_pendiente,
                    actualizado_en = EXCLUDED.actualizado_en,
                    expira_en = EXCLUDED.expira_en
                """,
                datosBorrador.correo(),
                datosBorrador.telefonoE164(),
                datosBorrador.nombres(),
                datosBorrador.apellidos(),
                datosBorrador.fechaNacimiento(),
                datosBorrador.tipoDocumento(),
                datosBorrador.numeroDocumento(),
                datosBorrador.lugarExpedicion(),
                datosBorrador.fechaExpiracion(),
                datosBorrador.actividadEconomica(),
                datosBorrador.detalleActividad(),
                datosBorrador.origenDeFondos(),
                datosBorrador.detalleOrigen(),
                datosBorrador.montoMensualEstimado(),
                datosBorrador.pasoPendiente() != null ? datosBorrador.pasoPendiente() : "datos",
                ahora,
                expira);
        return datosBorrador;
    }

    private static BorradorOnboardingDatos mapearBorrador(Record fila) {
        return new BorradorOnboardingDatos(
                fila.get("correo", String.class),
                fila.get("telefono_e164", String.class),
                fila.get("nombres", String.class),
                fila.get("apellidos", String.class),
                fila.get("fecha_nacimiento", LocalDate.class),
                fila.get("tipo_documento", String.class),
                fila.get("numero_documento", String.class),
                fila.get("lugar_expedicion", String.class),
                fila.get("fecha_expiracion", LocalDate.class),
                fila.get("actividad_economica", String.class),
                fila.get("detalle_actividad", String.class),
                fila.get("origen_de_fondos", String.class),
                fila.get("detalle_del_origen", String.class),
                fila.get("monto_mensual_estimado", String.class),
                fila.get("paso_pendiente", String.class));
    }
}
