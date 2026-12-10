package bo.aportaya.kyc.infraestructura;

import static bo.aportaya.kyc.generado.Tables.DOCUMENTO_IDENTIDAD;
import static bo.aportaya.kyc.generado.Tables.VERIFICACION_KYC;

import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Donde queda anotada cada foto del expediente.
 *
 * <p>En la columna va la **clave de objeto**, nunca una URL publica (ADR-034). El
 * binario lo entrega el servicio dueño —este— validando sesion y permisos, y esa
 * lectura queda en la bitacora como cualquier otra lectura de dato personal.
 *
 * <p>H4.S3.M4: se mudo de identidad sin cambiar el SQL; las tablas ahora viven en el esquema {@code kyc}.
 */
@Repository
public class ExpedienteRepositorio {

    public void anotarAnverso(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        actualizarDocumento(dsl, usuarioId, DOCUMENTO_IDENTIDAD.URL_ANVERSO, archivo, true);
    }

    public void anotarReverso(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        actualizarDocumento(dsl, usuarioId, DOCUMENTO_IDENTIDAD.URL_REVERSO, archivo, false);
    }

    /**
     * La prueba de vida no es del documento sino de la verificacion: es la cara de
     * quien dice ser, no el papel. La selfie de frente y los dos perfiles son las
     * tres fotos de esa prueba.
     */
    public void anotarSelfie(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        actualizarVerificacion(dsl, usuarioId, VERIFICACION_KYC.URL_SELFIE, archivo);
    }

    public void anotarPerfilIzquierdo(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        actualizarVerificacion(dsl, usuarioId, VERIFICACION_KYC.URL_PERFIL_IZQUIERDO, archivo);
    }

    public void anotarPerfilDerecho(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        actualizarVerificacion(dsl, usuarioId, VERIFICACION_KYC.URL_PERFIL_DERECHO, archivo);
    }

    private void actualizarVerificacion(
            DSLContext dsl, UUID usuarioId, org.jooq.TableField<?, String> columna, ArchivoGuardado archivo) {
        int filas = dsl.update(VERIFICACION_KYC)
                .set(columna, archivo.clave().toString())
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId).and(sinDecisionTomada(usuarioId)))
                .execute();
        if (filas == 0) {
            rechazarSiYaSeDecidio(dsl, usuarioId);
            throw new ErrorDeDominio("Todavia no hay un expediente abierto para esa persona");
        }
    }

    private void actualizarDocumento(
            DSLContext dsl,
            UUID usuarioId,
            org.jooq.TableField<?, String> columna,
            ArchivoGuardado archivo,
            boolean guardarHash) {
        var paso = dsl.update(DOCUMENTO_IDENTIDAD).set(columna, archivo.clave().toString());
        // `hash_archivo` es una sola columna para las dos caras: se queda con la del
        // anverso, que es la que lleva la foto y los datos. Inventar una columna para
        // el reverso seria cambiar el modelo desde el codigo.
        if (guardarHash) {
            paso = paso.set(DOCUMENTO_IDENTIDAD.HASH_ARCHIVO, archivo.hashSha256());
        }
        int filas = paso.where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId).and(sinDecisionTomada(usuarioId)))
                .execute();
        if (filas == 0) {
            rechazarSiYaSeDecidio(dsl, usuarioId);
            throw new ErrorDeDominio("Todavia no hay un documento cargado para esa persona");
        }
    }

    /** Estados en los que el expediente ya tiene decision: la evidencia deja de aceptar fotos. */
    private static final java.util.List<String> DECIDIDOS = java.util.List.of("APROBADA", "RECHAZADA", "VENCIDA");

    /**
     * IDCU-SEG-086 (F1.L4.M20): la precondicion va en el UPDATE, no en un SELECT previo — una foto no
     * reemplaza la evidencia de un expediente ya decidido. Una recaptura abre una verificacion nueva.
     */
    private static org.jooq.Condition sinDecisionTomada(UUID usuarioId) {
        return org.jooq.impl.DSL.notExists(org.jooq
                .impl
                .DSL
                .selectOne()
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId).and(VERIFICACION_KYC.ESTADO.in(DECIDIDOS))));
    }

    private static void rechazarSiYaSeDecidio(DSLContext dsl, UUID usuarioId) {
        boolean decidido = dsl.fetchExists(
                VERIFICACION_KYC, VERIFICACION_KYC.USUARIO_ID.eq(usuarioId).and(VERIFICACION_KYC.ESTADO.in(DECIDIDOS)));
        if (decidido) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                    bo.aportaya.plataforma.dominio.CodigoError.de(1, 8),
                    "Ese expediente ya fue resuelto: la evidencia no se reemplaza.");
        }
    }
}
