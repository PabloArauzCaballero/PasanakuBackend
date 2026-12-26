package bo.aportaya.identidad.infraestructura;

import java.time.LocalDate;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Tableros · altas por dia de La Paz (los KYC aprobados los cuenta kyc desde H4.S3.M4). Solo conteos: ningun dato de la persona sale de aca (regla 90.2).
 */
@Repository
public class IndicadoresDeIdentidadRepositorio {

    public long registrados(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM identidad.usuario
                         WHERE (fecha_registro AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }

    /**
     * Personal activo con un cargo de administracion o seguridad al que no le llega ningun aviso por correo: nunca lo confirmo,
     * o la llave de contacto no esta cargada ({@code correo_verificado_en} lo marca {@code CorreoDeContacto} al registrarlo).
     */
    public long administradoresSinCorreo(DSLContext dsl) {
        return dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT u.id) FROM identidad.usuario u
                          JOIN identidad.asignacion_rol a ON a.usuario_id = u.id
                          JOIN identidad.rol r ON r.id = a.rol_id
                         WHERE u.estado = 'ACTIVO' AND u.correo_verificado_en IS NULL AND a.revocada_en IS NULL
                           AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
                           AND r.codigo IN ('SUPER_ADMIN', 'ADMIN_PLATAFORMA', 'SYSTEMS_ADMIN', 'RESPONSABLE_SEGURIDAD')
                        """)
                .get(0, Long.class);
    }

    /**
     * Personas distintas con una sesion usada en el rango: una sesion cuenta si estuvo activa en algun momento del rango
     * (empezo antes de que termine y su ultima actividad es posterior a que empiece). Sale de las sesiones de identidad,
     * nunca de la telemetria: un identificador de persona no va a una metrica (regla 90.2.1).
     */
    public long activos(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        SELECT count(DISTINCT usuario_id) FROM identidad.sesion
                         WHERE iniciada_en < ((?::date + 1)::timestamp AT TIME ZONE 'America/La_Paz')
                           AND ultima_actividad_en >= (?::date::timestamp AT TIME ZONE 'America/La_Paz')
                        """,
                        hasta,
                        desde)
                .get(0, Long.class);
    }
}
