package bo.aportaya.kyc.infraestructura;

import static bo.aportaya.kyc.generado.Tables.DOCUMENTO_IDENTIDAD;
import static bo.aportaya.kyc.generado.Tables.FOTO_EXPEDIENTE;
import static bo.aportaya.kyc.generado.Tables.VERIFICACION_KYC;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectField;
import org.jooq.SelectJoinStep;
import org.springframework.stereotype.Repository;

/**
 * La cola de expedientes que espera una decision humana.
 *
 * <p>H4.S3.M4: se mudo de identidad y lee SOLO tablas de kyc. El JOIN con {@code identidad.usuario} (nombre, telefono,
 * correo) se quito: esos datos son de identidad y el caso de uso los pide a su API ({@code TitularesDeIdentidad},
 * AMB-F10). La decision tampoco esta aca: la escribe {@link ResolucionRepositorio}, sin activar la cuenta. Las cuatro
 * lecturas comparten la misma proyeccion, que antes se repetia en cada una.
 */
@Repository
public class RevisionRepositorio {

    public List<ExpedienteDeIdentidad> enEstado(DSLContext dsl, String estado) {
        var consulta = expedientes(dsl);
        var filas = estado == null
                ? consulta.orderBy(VERIFICACION_KYC.INICIADA_EN).fetch()
                : consulta.where(VERIFICACION_KYC.ESTADO.eq(estado))
                        .orderBy(VERIFICACION_KYC.INICIADA_EN)
                        .fetch();
        return filas.map(FilaDeExpediente::aExpedienteDeIdentidad);
    }

    /**
     * El expediente mas reciente de una persona, para que ella misma pueda
     * consultar su propio estado (CU-02) sin esperar a tener sesion todavia.
     */
    public Optional<ExpedienteDeIdentidad> deUsuario(DSLContext dsl, UUID usuarioId) {
        return expedientes(dsl)
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId))
                // El pedido de nivel mas alto tiene su consulta: aqui no tapa que la persona ya esta verificada.
                .and(VERIFICACION_KYC.NIVEL_SOLICITADO.ne("AVANZADO"))
                .orderBy(VERIFICACION_KYC.INICIADA_EN.desc())
                .limit(1)
                .fetchOptional(FilaDeExpediente::aExpedienteDeIdentidad);
    }

    /** Un expediente por su id, sin bloquearlo: lo que devuelve la decision despues de escribirse. */
    public Optional<ExpedienteDeIdentidad> porId(DSLContext dsl, UUID verificacionId) {
        return expedientes(dsl)
                .where(VERIFICACION_KYC.ID.eq(verificacionId))
                .fetchOptional(FilaDeExpediente::aExpedienteDeIdentidad);
    }

    /**
     * El expediente que se va a decidir, con su fila BLOQUEADA hasta el fin de la
     * transaccion: dos operadores que deciden a la vez el mismo expediente se encolan
     * en vez de pisarse.
     */
    public Optional<ExpedienteDeIdentidad> paraDecidir(DSLContext dsl, UUID verificacionId) {
        return expedientes(dsl)
                .where(VERIFICACION_KYC.ID.eq(verificacionId))
                .forUpdate()
                .of(VERIFICACION_KYC)
                .fetchOptional(FilaDeExpediente::aExpedienteDeIdentidad);
    }

    /** La clave del objeto de una cara, para pedirle al almacen su enlace temporal. */
    public String claveDeFoto(DSLContext dsl, UUID verificacionId, String cara) {
        UUID usuario = dsl.select(VERIFICACION_KYC.USUARIO_ID)
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.ID.eq(verificacionId))
                .fetchOne(VERIFICACION_KYC.USUARIO_ID);
        if (usuario == null) {
            throw new ErrorDeDominio("Ese expediente no existe");
        }
        // F1.L4.M20: la evidencia de ESA verificacion es su ultima fila de foto_expediente (append-only); si todavia no
        // tiene (expedientes anteriores a la tabla), se lee el puntero de siempre.
        String clave = dsl.select(FOTO_EXPEDIENTE.CLAVE_OBJETO)
                .from(FOTO_EXPEDIENTE)
                .where(FOTO_EXPEDIENTE.VERIFICACION_ID.eq(verificacionId).and(FOTO_EXPEDIENTE.CARA.eq(cara)))
                .orderBy(FOTO_EXPEDIENTE.CAPTURADA_EN.desc(), FOTO_EXPEDIENTE.ID.desc())
                .limit(1)
                .fetchOne(FOTO_EXPEDIENTE.CLAVE_OBJETO);
        if (clave == null)
            clave = switch (cara) {
                case "SELFIE" ->
                    dsl.select(VERIFICACION_KYC.URL_SELFIE)
                            .from(VERIFICACION_KYC)
                            .where(VERIFICACION_KYC.ID.eq(verificacionId))
                            .fetchOne(VERIFICACION_KYC.URL_SELFIE);
                case "ANVERSO" ->
                    dsl.select(DOCUMENTO_IDENTIDAD.URL_ANVERSO)
                            .from(DOCUMENTO_IDENTIDAD)
                            .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuario))
                            .fetchOne(DOCUMENTO_IDENTIDAD.URL_ANVERSO);
                case "REVERSO" ->
                    dsl.select(DOCUMENTO_IDENTIDAD.URL_REVERSO)
                            .from(DOCUMENTO_IDENTIDAD)
                            .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuario))
                            .fetchOne(DOCUMENTO_IDENTIDAD.URL_REVERSO);
                case "PERFIL_IZQUIERDO" ->
                    dsl.select(VERIFICACION_KYC.URL_PERFIL_IZQUIERDO)
                            .from(VERIFICACION_KYC)
                            .where(VERIFICACION_KYC.ID.eq(verificacionId))
                            .fetchOne(VERIFICACION_KYC.URL_PERFIL_IZQUIERDO);
                case "PERFIL_DERECHO" ->
                    dsl.select(VERIFICACION_KYC.URL_PERFIL_DERECHO)
                            .from(VERIFICACION_KYC)
                            .where(VERIFICACION_KYC.ID.eq(verificacionId))
                            .fetchOne(VERIFICACION_KYC.URL_PERFIL_DERECHO);
                default -> throw new ErrorDeDominio("Esa cara no existe: " + cara);
            };
        // La misma regla que la cola: una clave de relleno no es una foto. Sin esto se
        // le pedia al almacen un objeto que nunca existio y salia un error de almacen
        // donde correspondia decir «todavia no esta cargada».
        if (!FilaDeExpediente.estaCargada(clave, usuario)) {
            throw new ErrorDeDominio("Esa foto todavia no esta cargada");
        }
        return clave;
    }

    /** La verificacion con su documento: todo lo que la cola muestra, sin datos del titular. */
    private static SelectJoinStep<Record> expedientes(DSLContext dsl) {
        return dsl.select(List.<SelectField<?>>of(
                        VERIFICACION_KYC.ID,
                        VERIFICACION_KYC.USUARIO_ID,
                        DOCUMENTO_IDENTIDAD.TIPO,
                        DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION,
                        DOCUMENTO_IDENTIDAD.URL_ANVERSO,
                        DOCUMENTO_IDENTIDAD.URL_REVERSO,
                        DOCUMENTO_IDENTIDAD.FECHA_EXPIRACION,
                        VERIFICACION_KYC.URL_SELFIE,
                        VERIFICACION_KYC.URL_PERFIL_IZQUIERDO,
                        VERIFICACION_KYC.URL_PERFIL_DERECHO,
                        VERIFICACION_KYC.ESTADO,
                        VERIFICACION_KYC.INICIADA_EN,
                        VERIFICACION_KYC.RESUELTA_EN,
                        VERIFICACION_KYC.MOTIVO_RECHAZO))
                .from(VERIFICACION_KYC)
                .leftJoin(DOCUMENTO_IDENTIDAD)
                .on(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(VERIFICACION_KYC.USUARIO_ID));
    }
}
