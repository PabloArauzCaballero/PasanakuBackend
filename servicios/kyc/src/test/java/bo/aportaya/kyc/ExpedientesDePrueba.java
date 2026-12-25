package bo.aportaya.kyc;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Expedientes de identidad armados a mano para las pruebas de la revision (CU02*Test):
 * documento, verificacion y las claves de sus fotos. Datos sinteticos.
 *
 * <p>H4.S3.M4: copia de la de identidad sobre el esquema {@code kyc}. Ya no siembra {@code identidad.usuario}: esa fila
 * solo estaba para satisfacer la FK y el JOIN que el corte quito. El titular es un UUID al azar y sus datos de contacto
 * los da el doble {@link TitularesEnMemoria}, como en produccion los da la API de identidad.
 */
final class ExpedientesDePrueba {
    private static DSLContext dsl;

    private ExpedientesDePrueba() {}

    static void usar(DSLContext contexto) {
        dsl = contexto;
    }

    /** Un expediente EN_REVISION con las cinco fotos en su carpeta y el vencimiento dado. */
    static UUID expedienteCompleto(UUID usuario, String vencimiento) {
        UUID verificacion = expediente(usuario, "EN_REVISION", true);
        dsl.execute(
                "UPDATE kyc.documento_identidad SET url_anverso = ?, url_reverso = ? WHERE usuario_id = ?",
                clave(usuario, "anverso"),
                clave(usuario, "reverso"),
                usuario);
        dsl.execute(
                """
                UPDATE kyc.verificacion_kyc
                   SET url_selfie = ?, url_perfil_izquierdo = ?, url_perfil_derecho = ?
                 WHERE id = ?
                """,
                clave(usuario, "selfie"),
                clave(usuario, "perfil-izquierdo"),
                clave(usuario, "perfil-derecho"),
                verificacion);
        if (vencimiento != null) {
            conVencimiento(verificacion, vencimiento);
        }
        return verificacion;
    }

    static void conVencimiento(UUID verificacion, String fecha) {
        dsl.execute(
                """
                UPDATE kyc.documento_identidad d SET fecha_expiracion = ?::date
                  FROM kyc.verificacion_kyc k
                 WHERE k.id = ? AND d.usuario_id = k.usuario_id
                """,
                fecha,
                verificacion);
    }

    /** Un titular: solo un identificador, como lo ve kyc. */
    static UUID usuario() {
        return UUID.randomUUID();
    }

    private static final java.util.concurrent.atomic.AtomicInteger PERSONAS =
            new java.util.concurrent.atomic.AtomicInteger(700_000);

    /**
     * H4.S3.M5 · una persona que existe en {@code identidad.usuario}, solo para las pruebas que pasan por la bitacora
     * de lectura ({@code comun.registro_acceso_datos}, regla 90.2.7). Esa tabla es de {@code comun}, no de kyc, y sus
     * dos FK apuntan a {@code identidad.usuario}: quien lee y de quien se lee tienen que ser personas reales. Es lo
     * mismo que hace {@code FixturaDeEntregas#usuario} en entregas, que escribe la misma bitacora. kyc no lee ni
     * escribe esa tabla en produccion (98.1): la fila la siembra la prueba con el rol dueño. Datos sinteticos.
     */
    static UUID persona() {
        UUID id = UUID.randomUUID();
        int n = PERSONAS.incrementAndGet();
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Kyc', 'Prueba', ?, DATE '1990-01-01', 'ACTIVO', 'NINGUNO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "KYC-" + n,
                "+5917" + n);
        return id;
    }

    static UUID expediente(UUID usuario, String estado, boolean conDocumento) {
        UUID verificacion = UUID.randomUUID();
        UUID documento = null;
        if (conDocumento) {
            documento = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO kyc.documento_identidad
                      (id, usuario_id, tipo, numero_cifrado, version_llave, hash_numero,
                       lugar_expedicion, pais_emision, estado)
                    VALUES (?, ?, 'CI', 'cifrado', 1, ?, 'LP', 'BO', 'EN_REVISION')
                    """,
                    documento,
                    usuario,
                    UUID.randomUUID().toString().replace("-", "").repeat(2));
        }
        dsl.execute(
                """
                INSERT INTO kyc.verificacion_kyc
                  (id, usuario_id, documento_id, nivel_solicitado, estado, iniciada_en)
                VALUES (?, ?, ?, 'BASICO', ?, now())
                """,
                verificacion,
                usuario,
                documento,
                estado);
        return verificacion;
    }

    static String clave(UUID usuario, String cara) {
        return "s3://identidad/" + usuario + "/" + cara + "-" + UUID.randomUUID() + ".jpg";
    }

    static ContextoSesion contexto(UUID revisor) {
        return ContextoSesion.deSistema(revisor, new Traza(UUID.randomUUID().toString()));
    }

    /** Las filas del outbox de kyc de un tipo, para un agregado: el aviso que identidad consume. */
    static int avisos(String tipo, UUID verificacion) {
        return dsl.fetchCount(
                org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("kyc", "evento_dominio")),
                org.jooq
                        .impl
                        .DSL
                        .field("tipo")
                        .eq(tipo)
                        .and(org.jooq.impl.DSL.field("agregado_id").eq(verificacion)));
    }

    /** El contenido del aviso de resolucion que quedo en el outbox. */
    static String aviso(UUID verificacion) {
        return dsl.fetchValue(
                        "SELECT payload::text FROM kyc.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        bo.aportaya.kyc.aplicacion.AvisoDeVerificacionResuelta.TIPO,
                        verificacion)
                .toString();
    }
}
