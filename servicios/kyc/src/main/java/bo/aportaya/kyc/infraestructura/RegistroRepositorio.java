package bo.aportaya.kyc.infraestructura;

import static bo.aportaya.kyc.generado.Tables.DOCUMENTO_IDENTIDAD;
import static bo.aportaya.kyc.generado.Tables.VERIFICACION_KYC;

import bo.aportaya.kyc.dominio.AprobadaVigente;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.dominio.HechosDeVerificacion;
import bo.aportaya.kyc.dominio.ResumenDeDocumento;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * El documento y la verificacion que abren un expediente.
 *
 * <p>H4.S3.M4: es la mitad de kyc del {@code RegistroRepositorio} de identidad (el documento y la verificacion; la
 * cuenta, la credencial y los consentimientos se quedaron alla). Lo que cambio por el corte:
 *
 * <ul>
 *   <li>La precondicion de «una sola verificacion por persona» ya no puede ir en el UPDATE de
 *       {@code identidad.usuario}. {@code documento_identidad.usuario_id} no es UNIQUE en el modelo, asi que la
 *       escritura se serializa por titular con un candado de transaccion ({@link #bloquearExpedienteDe}) y se mira
 *       {@link #tieneExpediente} con el candado tomado.
 *   <li>El documento repetido de OTRA persona lo decide el indice UNIQUE de kyc
 *       ({@code uq_documento_identidad_lugar_expedicion_hash_numero}, NULLS NOT DISTINCT, AMB-F2), con
 *       {@code ON CONFLICT DO NOTHING}: dos altas que se cruzan no terminan en un 500, la segunda no inserta.
 * </ul>
 */
@Repository
public class RegistroRepositorio {

    public boolean documentoYaRegistradoPorOtro(
            DSLContext dsl, String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        var query = dsl.selectFrom(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.HASH_NUMERO.eq(hashNumero))
                .and(
                        lugarExpedicion == null
                                ? DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.isNull()
                                : DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.eq(lugarExpedicion));
        if (exceptoUsuarioId != null) {
            query = query.and(DOCUMENTO_IDENTIDAD.USUARIO_ID.ne(exceptoUsuarioId));
        }
        return dsl.fetchExists(query);
    }

    /** Quien tiene ese documento (ignorando la cuenta que se retoma), para avisarle del intento de alta ajena (F1.L4.M13). */
    public java.util.Optional<UUID> titularDelDocumento(
            DSLContext dsl, String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        var query = dsl.select(DOCUMENTO_IDENTIDAD.USUARIO_ID)
                .from(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.HASH_NUMERO.eq(hashNumero))
                .and(
                        lugarExpedicion == null
                                ? DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.isNull()
                                : DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.eq(lugarExpedicion));
        if (exceptoUsuarioId != null) {
            query = query.and(DOCUMENTO_IDENTIDAD.USUARIO_ID.ne(exceptoUsuarioId));
        }
        return query.limit(1).fetchOptional(DOCUMENTO_IDENTIDAD.USUARIO_ID);
    }

    /**
     * El duplicado se mide por numero Y lugar de expedicion: el mismo numero de CI
     * existe en dos departamentos y pertenece a dos personas distintas. Preguntar
     * solo por el numero le negaba la cuenta a la segunda.
     */
    public boolean documentoYaRegistrado(DSLContext dsl, String hashNumero, String lugarExpedicion) {
        return documentoYaRegistradoPorOtro(dsl, hashNumero, lugarExpedicion, null);
    }

    /**
     * Serializa todo lo que abre el expediente de ESTA persona hasta el fin de la transaccion. Es un candado de
     * transaccion de PostgreSQL ({@code pg_advisory_xact_lock}): se suelta solo en el COMMIT o el ROLLBACK, no bloquea
     * filas de nadie mas y no hace falta una fila previa que bloquear (la cuenta vive en identidad).
     */
    public void bloquearExpedienteDe(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "kyc.expediente:" + usuarioId);
    }

    /** Ya tiene un documento cargado o una verificacion abierta: no se abre otra. */
    public boolean tieneExpediente(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectFrom(DOCUMENTO_IDENTIDAD).where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId)))
                || dsl.fetchExists(dsl.selectFrom(VERIFICACION_KYC)
                        .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId))
                        .and(VERIFICACION_KYC.ESTADO.in("PENDIENTE", "EN_REVISION")));
    }

    /**
     * F1.L4.M20: una RECAPTURA. La persona ya tuvo una verificacion y la mas reciente termino mal (RECHAZADA o VENCIDA),
     * sin ninguna abierta: puede abrir una NUEVA con sus fotos nuevas. La APROBADA no se recaptura (no hay nada que
     * rehacer) y la abierta se sigue su curso.
     */
    public boolean puedeRecapturar(DSLContext dsl, UUID usuarioId) {
        var ultima = dsl.select(VERIFICACION_KYC.ESTADO)
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId))
                .and(VERIFICACION_KYC.NIVEL_SOLICITADO.ne("AVANZADO"))
                .orderBy(VERIFICACION_KYC.INICIADA_EN.desc())
                .limit(1)
                .fetchOptional(VERIFICACION_KYC.ESTADO);
        return ultima.map(e -> e.equals("RECHAZADA") || e.equals("VENCIDA")).orElse(false);
    }

    /** El documento de ESTA persona con ese numero (hash) y lugar, si ya lo tiene: la recaptura lo reutiliza. */
    public Optional<UUID> documentoPropio(DSLContext dsl, UUID usuarioId, String hashNumero, String lugarExpedicion) {
        return dsl.select(DOCUMENTO_IDENTIDAD.ID)
                .from(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId))
                .and(DOCUMENTO_IDENTIDAD.HASH_NUMERO.eq(hashNumero))
                .and(
                        lugarExpedicion == null
                                ? DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.isNull()
                                : DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.eq(lugarExpedicion))
                .limit(1)
                .fetchOptional(DOCUMENTO_IDENTIDAD.ID);
    }

    /**
     * La recaptura con el MISMO documento: vuelve a EN_REVISION y se limpian los punteros a las fotos vigentes (las
     * anteriores siguen enteras en {@code foto_expediente}, ligadas a la verificacion que las uso).
     */
    public void reabrirDocumento(
            DSLContext dsl, UUID documentoId, DocumentoDeIdentidad documento, String numeroCifrado) {
        dsl.update(DOCUMENTO_IDENTIDAD)
                .set(DOCUMENTO_IDENTIDAD.ESTADO, "EN_REVISION")
                .set(DOCUMENTO_IDENTIDAD.NUMERO_CIFRADO, numeroCifrado)
                .set(DOCUMENTO_IDENTIDAD.FECHA_EXPIRACION, documento.fechaExpiracion())
                .set(huellaDe(documento))
                .setNull(DOCUMENTO_IDENTIDAD.URL_ANVERSO)
                .setNull(DOCUMENTO_IDENTIDAD.URL_REVERSO)
                .setNull(DOCUMENTO_IDENTIDAD.HASH_ARCHIVO)
                .where(DOCUMENTO_IDENTIDAD.ID.eq(documentoId))
                .execute();
    }

    /** Las tres o ninguna. Sin clave el documento se guarda igual y queda sin comparar en el cribado (condicion 125). */
    private static Map<Field<String>, String> huellaDe(DocumentoDeIdentidad documento) {
        var huella = documento.huella();
        if (huella == null) {
            return Map.of();
        }
        var columnas = new HashMap<Field<String>, String>();
        columnas.put(DOCUMENTO_IDENTIDAD.HUELLA_NUMERO, huella.numero());
        columnas.put(DOCUMENTO_IDENTIDAD.HUELLA_COMPLETA, huella.completa());
        columnas.put(DOCUMENTO_IDENTIDAD.HUELLA_CLAVE, huella.claveId());
        return columnas;
    }

    /** La verificacion mas reciente de la persona, si su documento es ESE: el reintento del alta la reencuentra. */
    public Optional<UUID> verificacionDelMismoDocumento(
            DSLContext dsl, UUID usuarioId, String hashNumero, String lugarExpedicion) {
        if (!dsl.fetchExists(dsl.selectFrom(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId))
                .and(DOCUMENTO_IDENTIDAD.HASH_NUMERO.eq(hashNumero))
                .and(
                        lugarExpedicion == null
                                ? DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.isNull()
                                : DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION.eq(lugarExpedicion)))) {
            return Optional.empty();
        }
        return dsl.select(VERIFICACION_KYC.ID)
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.USUARIO_ID.eq(usuarioId))
                .orderBy(VERIFICACION_KYC.INICIADA_EN.desc())
                .limit(1)
                .fetchOptional(VERIFICACION_KYC.ID);
    }

    /**
     * El numero va cifrado; lo que se indexa es su hash. Nunca el numero en claro.
     *
     * <p><b>Sin foto y sin hash de archivo.</b> Esta fila nace con lo que la persona
     * escribio; el anverso llega despues, por {@code CU02GuardarFotoDelExpediente}, que
     * es quien escribe {@code url_anverso} y {@code hash_archivo} con el objeto ya
     * subido.
     *
     * @return el id del documento, o vacio si el indice UNIQUE dice que ese documento ya es de otra persona
     */
    public Optional<UUID> guardarDocumento(
            DSLContext dsl, UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado) {
        return dsl.insertInto(DOCUMENTO_IDENTIDAD)
                .set(DOCUMENTO_IDENTIDAD.USUARIO_ID, usuarioId)
                .set(DOCUMENTO_IDENTIDAD.TIPO, documento.tipo().name())
                .set(DOCUMENTO_IDENTIDAD.NUMERO_CIFRADO, numeroCifrado)
                .set(DOCUMENTO_IDENTIDAD.VERSION_LLAVE, (short) 1)
                .set(DOCUMENTO_IDENTIDAD.HASH_NUMERO, documento.hashNumero())
                .set(DOCUMENTO_IDENTIDAD.FECHA_EXPIRACION, documento.fechaExpiracion())
                .set(DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION, documento.lugarExpedicion())
                .set(DOCUMENTO_IDENTIDAD.PAIS_EMISION, documento.paisEmision())
                .set(DOCUMENTO_IDENTIDAD.ESTADO, "EN_REVISION")
                .set(huellaDe(documento))
                .onConflict(DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION, DOCUMENTO_IDENTIDAD.HASH_NUMERO)
                .doNothing()
                .returning(DOCUMENTO_IDENTIDAD.ID)
                .fetchOptional(DOCUMENTO_IDENTIDAD.ID);
    }

    public UUID iniciarVerificacion(
            DSLContext dsl, UUID usuarioId, UUID documentoId, String nivel, OffsetDateTime ahora) {
        return dsl.insertInto(VERIFICACION_KYC)
                .set(VERIFICACION_KYC.USUARIO_ID, usuarioId)
                .set(VERIFICACION_KYC.DOCUMENTO_ID, documentoId)
                .set(VERIFICACION_KYC.NIVEL_SOLICITADO, nivel)
                .set(VERIFICACION_KYC.ESTADO, "EN_REVISION")
                .set(VERIFICACION_KYC.INICIADA_EN, ahora)
                .returning(VERIFICACION_KYC.ID)
                .fetchOne(VERIFICACION_KYC.ID);
    }

    /** El hash del numero (con pimienta) del documento de la persona: lo que compara el cotejo de titularidad. */
    public Optional<String> hashDelDocumento(DSLContext dsl, UUID usuarioId) {
        // F1.L4.M18: «declaro un documento» no es «documento verificado»: solo cuenta el APROBADO y vigente. Pendiente,
        // en revision, rechazado, vencido o con fecha de expiracion pasada no se cotejan (denegar por omision).
        return dsl.select(DOCUMENTO_IDENTIDAD.HASH_NUMERO)
                .from(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId))
                .and(DOCUMENTO_IDENTIDAD.ESTADO.eq("APROBADA"))
                .and(DOCUMENTO_IDENTIDAD
                        .FECHA_EXPIRACION
                        .isNull()
                        .or(DOCUMENTO_IDENTIDAD.FECHA_EXPIRACION.ge(DSL.currentLocalDate())))
                .limit(1)
                .fetchOptional(DOCUMENTO_IDENTIDAD.HASH_NUMERO);
    }

    /** Tipo, lugar y vencimiento del documento de la persona; el numero no sale. */
    public Optional<ResumenDeDocumento> resumenDelDocumento(DSLContext dsl, UUID usuarioId) {
        return dsl.select(
                        DOCUMENTO_IDENTIDAD.TIPO,
                        DOCUMENTO_IDENTIDAD.LUGAR_EXPEDICION,
                        DOCUMENTO_IDENTIDAD.FECHA_EXPIRACION)
                .from(DOCUMENTO_IDENTIDAD)
                .where(DOCUMENTO_IDENTIDAD.USUARIO_ID.eq(usuarioId))
                .limit(1)
                .fetchOptional(f -> new ResumenDeDocumento(f.value1(), f.value2(), f.value3()));
    }

    /** R-UIF-09: titular, estado y nivel de una verificacion por su id; vacio si no existe. */
    public Optional<HechosDeVerificacion> hechosDe(DSLContext dsl, UUID verificacionId) {
        return dsl.select(VERIFICACION_KYC.USUARIO_ID, VERIFICACION_KYC.ESTADO, VERIFICACION_KYC.NIVEL_SOLICITADO)
                .from(VERIFICACION_KYC)
                .where(VERIFICACION_KYC.ID.eq(verificacionId))
                .fetchOptional(f -> new HechosDeVerificacion(f.value1(), f.value2(), f.value3()));
    }

    /**
     * De esas personas, las que tienen HOY la identidad aprobada: su ULTIMA verificacion esta APROBADA y vigente, y su
     * documento esta aprobado y con fecha sin pasar. Una rechazada, vencida o reabierta despues deja afuera a la persona.
     */
    public List<AprobadaVigente> aprobadasVigentes(DSLContext dsl, Collection<UUID> usuarios, LocalDate hoy) {
        return dsl.fetch(
                        """
                        SELECT v.usuario_id, v.id, v.nivel_solicitado, v.revisada_por
                          FROM (SELECT DISTINCT ON (k.usuario_id) k.*
                                  FROM kyc.verificacion_kyc k
                                 WHERE k.usuario_id = ANY (?::uuid[])
                                   AND (k.nivel_solicitado <> 'AVANZADO' OR k.estado = 'APROBADA')
                                 ORDER BY k.usuario_id, k.iniciada_en DESC, k.id DESC) v
                         WHERE v.estado = 'APROBADA' AND v.revisada_por IS NOT NULL
                           AND v.nivel_solicitado <> 'NINGUNO'
                           AND (v.vigente_hasta IS NULL OR v.vigente_hasta >= ?::date)
                           AND EXISTS (SELECT 1 FROM kyc.documento_identidad d
                                        WHERE d.usuario_id = v.usuario_id AND d.estado = 'APROBADA'
                                          AND d.fecha_expiracion >= ?::date)
                         ORDER BY v.usuario_id
                        """,
                        usuarios.toArray(UUID[]::new),
                        hoy,
                        hoy)
                .map(f -> new AprobadaVigente(
                        f.get("usuario_id", UUID.class),
                        f.get("id", UUID.class),
                        f.get("nivel_solicitado", String.class),
                        f.get("revisada_por", UUID.class)));
    }
}
