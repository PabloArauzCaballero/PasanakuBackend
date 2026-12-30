package bo.aportaya.kyc.infraestructura;

import static bo.aportaya.kyc.generado.Tables.DOCUMENTO_IDENTIDAD;
import static bo.aportaya.kyc.generado.Tables.FOTO_EXPEDIENTE;
import static bo.aportaya.kyc.generado.Tables.VERIFICACION_KYC;

import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Donde queda anotada cada foto del expediente.
 *
 * <p>En la columna va la **clave de objeto**, nunca una URL publica (ADR-034). El
 * binario lo entrega el servicio dueño —este— validando sesion y permisos, y esa
 * lectura queda en la bitacora como cualquier otra lectura de dato personal.
 *
 * <p>H4.S3.M4: se mudo de identidad sin cambiar el SQL; las tablas ahora viven en el esquema {@code kyc}.
 *
 * <h2>F1.L4.M20 · la evidencia no se reemplaza</h2>
 *
 * Cada foto es una FILA de {@code foto_expediente} (append-only: el trigger y los permisos del rol impiden
 * {@code UPDATE} y {@code DELETE}), ligada a la verificacion sobre la que se capturo. La foto solo entra si esa
 * verificacion sigue abierta (NO_INICIADA, PENDIENTE o EN_REVISION): la precondicion va en la escritura, no en un SELECT
 * previo. Si ya tiene decision, es {@code 409 AP-CU01-08} y la evidencia anterior queda intacta. Una recaptura no pisa
 * nada: abre una verificacion NUEVA ({@code CU02IniciarVerificacion}) y sus fotos son filas nuevas de ella. Las columnas
 * {@code url_*} de la verificacion y del documento siguen siendo el puntero a la foto vigente que lee la cola de
 * revision; la historia completa es {@code foto_expediente}.
 */
@Repository
public class ExpedienteRepositorio {

    /** AP-CU01-08: el expediente ya fue resuelto (409 en las fotos; 422 en la decision repetida, CU02RevisarExpediente). */
    public static final CodigoError EXPEDIENTE_YA_RESUELTO = CodigoError.de(1, 8);

    /** Estados en los que el expediente todavia no tiene decision: la unica ventana en que acepta fotos. */
    private static final List<String> ABIERTOS = List.of("NO_INICIADA", "PENDIENTE", "EN_REVISION");

    public void anotarAnverso(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        anotar(dsl, usuarioId, "ANVERSO", archivo, true);
    }

    public void anotarReverso(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        anotar(dsl, usuarioId, "REVERSO", archivo, false);
    }

    /**
     * La prueba de vida no es del documento sino de la verificacion: es la cara de
     * quien dice ser, no el papel. La selfie de frente y los dos perfiles son las
     * tres fotos de esa prueba.
     */
    public void anotarSelfie(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        anotar(dsl, usuarioId, "SELFIE", archivo, false);
    }

    public void anotarPerfilIzquierdo(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        anotar(dsl, usuarioId, "PERFIL_IZQUIERDO", archivo, false);
    }

    public void anotarPerfilDerecho(DSLContext dsl, UUID usuarioId, ArchivoGuardado archivo) {
        anotar(dsl, usuarioId, "PERFIL_DERECHO", archivo, false);
    }

    private void anotar(DSLContext dsl, UUID usuarioId, String cara, ArchivoGuardado archivo, boolean guardarHash) {
        boolean delPapel = cara.equals("ANVERSO") || cara.equals("REVERSO");
        var ultima = dsl.select(VERIFICACION_KYC.ID, VERIFICACION_KYC.NIVEL_SOLICITADO)
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId))
                .orderBy(VERIFICACION_KYC.INICIADA_EN.desc())
                .limit(1)
                .fetchOne();
        if (ultima == null) {
            throw new ErrorDeDominio(
                    delPapel
                            ? "Todavia no hay un documento cargado para esa persona"
                            : "Todavia no hay un expediente abierto para esa persona");
        }
        UUID verificacion = ultima.get(VERIFICACION_KYC.ID);
        // El pedido del nivel completo cuelga del documento ya aprobado: solo admite la prueba de vida.
        if (delPapel && "AVANZADO".equals(ultima.get(VERIFICACION_KYC.NIVEL_SOLICITADO))) {
            throw new ConflictoDeEstado(
                    EXPEDIENTE_YA_RESUELTO, "Tu documento ya está aprobado: manda solo la selfie y los perfiles.");
        }
        // La fila de evidencia: INSERT ... SELECT con la precondicion DENTRO de la sentencia. Sin fila devuelta = el
        // expediente ya tiene decision (o la decidieron entre medio): nada se escribio.
        int filas = dsl.insertInto(FOTO_EXPEDIENTE)
                .columns(
                        FOTO_EXPEDIENTE.VERIFICACION_ID,
                        FOTO_EXPEDIENTE.USUARIO_ID,
                        FOTO_EXPEDIENTE.CARA,
                        FOTO_EXPEDIENTE.CLAVE_OBJETO,
                        FOTO_EXPEDIENTE.HASH_SHA256,
                        FOTO_EXPEDIENTE.TIPO_CONTENIDO,
                        FOTO_EXPEDIENTE.TAMANO_BYTES,
                        FOTO_EXPEDIENTE.CAPTURADA_EN)
                .select(dsl.select(
                                VERIFICACION_KYC.ID,
                                DSL.val(usuarioId),
                                DSL.val(cara),
                                DSL.val(archivo.clave().toString()),
                                DSL.val(archivo.hashSha256()),
                                DSL.val(archivo.tipoMime()),
                                DSL.val((int) archivo.bytes()),
                                DSL.currentOffsetDateTime())
                        .from(VERIFICACION_KYC)
                        .where(VERIFICACION_KYC.ID.eq(verificacion).and(VERIFICACION_KYC.ESTADO.in(ABIERTOS))))
                .execute();
        if (filas == 0) {
            throw yaResuelto();
        }
        // El puntero a la foto vigente (lo que lee la cola). Misma precondicion; si la decision llego entre las dos
        // sentencias, ESTA no escribe y la transaccion entera se deshace (la fila de arriba tambien).
        Condition abierta = DSL.exists(DSL.selectOne()
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.ID.eq(verificacion).and(VERIFICACION_KYC.ESTADO.in(ABIERTOS))));
        int puntero;
        if (delPapel) {
            var paso = dsl.update(DOCUMENTO_IDENTIDAD)
                    .set(
                            cara.equals("ANVERSO") ? DOCUMENTO_IDENTIDAD.URL_ANVERSO : DOCUMENTO_IDENTIDAD.URL_REVERSO,
                            archivo.clave().toString());
            // `hash_archivo` es una sola columna para las dos caras: se queda con la del anverso, que es la que lleva
            // la foto y los datos. Inventar una columna para el reverso seria cambiar el modelo desde el codigo.
            var conHash = guardarHash ? paso.set(DOCUMENTO_IDENTIDAD.HASH_ARCHIVO, archivo.hashSha256()) : paso;
            puntero = conHash.where(DOCUMENTO_IDENTIDAD
                            .ID
                            .eq(dsl.select(VERIFICACION_KYC.DOCUMENTO_ID)
                                    .from(VERIFICACION_KYC)
                                    .where(VERIFICACION_KYC.ID.eq(verificacion)))
                            .or(DOCUMENTO_IDENTIDAD
                                    .USUARIO_ID
                                    .eq(usuarioId)
                                    .and(DSL.notExists(dsl.selectOne()
                                            .from(VERIFICACION_KYC)
                                            .where(VERIFICACION_KYC.ID.eq(verificacion))
                                            .and(VERIFICACION_KYC.DOCUMENTO_ID.isNotNull())))))
                    .and(abierta)
                    .execute();
        } else {
            var columna =
                    switch (cara) {
                        case "SELFIE" -> VERIFICACION_KYC.URL_SELFIE;
                        case "PERFIL_IZQUIERDO" -> VERIFICACION_KYC.URL_PERFIL_IZQUIERDO;
                        default -> VERIFICACION_KYC.URL_PERFIL_DERECHO;
                    };
            puntero = dsl.update(VERIFICACION_KYC)
                    .set(columna, archivo.clave().toString())
                    .where(VERIFICACION_KYC.ID.eq(verificacion).and(VERIFICACION_KYC.ESTADO.in(ABIERTOS)))
                    .execute();
        }
        if (puntero == 0) {
            if (delPapel) {
                throw new ErrorDeDominio("Todavia no hay un documento cargado para esa persona");
            }
            throw yaResuelto();
        }
    }

    private static ConflictoDeEstado yaResuelto() {
        return new ConflictoDeEstado(
                EXPEDIENTE_YA_RESUELTO, "Ese expediente ya fue resuelto: la evidencia no se reemplaza.");
    }
}
