package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * D9 (H7.S5.M2 filas 17 y 18): una fila de rastro por postulante cuya solicitud se lee. La lee quien administra el
 * grupo o el backoffice, no el postulante: el INSERT va con el contexto de sistema, acotado a esa escritura (politica
 * {@code pol_registro_acceso_datos_sistema}). Sin origen de la peticion no se lee.
 */
final class RastroDeAdmisiones {

    static final String HISTORIAL = "CU-68: historial de decisiones de admision";

    private RastroDeAdmisiones() {}

    static List<CU68AceptarIngreso.Solicitud> deLaCola(
            Datos datos, ContextoSesion ctx, List<CU68AceptarIngreso.Solicitud> filas, String ipOrigen) {
        return de(
                datos,
                ctx,
                filas,
                CU68AceptarIngreso.Solicitud::usuarioId,
                ipOrigen,
                "CU-68: solicitudes pendientes del grupo (GRUPO_ADMINISTRAR)");
    }

    static List<CU68AceptarIngreso.FilaDeBandeja> deLaBandeja(
            Datos datos, ContextoSesion ctx, List<CU68AceptarIngreso.FilaDeBandeja> filas, String ipOrigen) {
        return de(
                datos,
                ctx,
                filas,
                CU68AceptarIngreso.FilaDeBandeja::usuarioId,
                ipOrigen,
                "CU-68: bandeja de admisiones (SOLICITUD_INGRESO_VER)");
    }

    static List<CU68AceptarIngreso.FilaDeBandeja> deLasEscaladas(
            Datos datos, ContextoSesion ctx, List<CU68AceptarIngreso.FilaDeBandeja> filas, String ipOrigen) {
        return de(
                datos,
                ctx,
                filas,
                CU68AceptarIngreso.FilaDeBandeja::usuarioId,
                ipOrigen,
                "CU-68: solicitudes escaladas (SOLICITUD_INGRESO_VER)");
    }

    /** Deja el rastro de las personas de {@code filas} (una por postulante) y devuelve las filas tal cual. */
    static <T> List<T> de(
            Datos datos,
            ContextoSesion ctx,
            List<T> filas,
            java.util.function.Function<T, UUID> postulante,
            String ipOrigen,
            String motivo) {
        datos.conContexto(ctx, dsl -> {
            registrar(dsl, ctx, filas.stream().map(postulante).toList(), ipOrigen, motivo);
            return null;
        });
        return filas;
    }

    static void registrar(DSLContext dsl, ContextoSesion ctx, List<UUID> afectados, String ipOrigen, String motivo) {
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        Datos.comoSistema(dsl, () -> {
            afectados.stream()
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl, ctx.usuarioId(), persona, "FICHA_PARTICIPANTE", motivo, ipOrigen, ahora));
            return null;
        });
    }
}
