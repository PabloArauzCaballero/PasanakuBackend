package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro.Cuenta;
import bo.aportaya.plataforma.datos.Datos;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El espejo en {@code instrumento_fondeo} de la cuenta de cobro de {@code entregas}, con SU mismo identificador.
 *
 * <p>Existe porque {@code orden_retiro} referencia un instrumento y la base vuelve a exigir ahi que este verificado y
 * fuera de enfriamiento (R-BIL-09): asi la ultima barrera mira lo que {@code entregas} acaba de contestar. No es otra
 * fuente de verdad: se reescribe en cada retiro.
 *
 * <p><b>Datos minimos</b> (regla 90.1.8): no se copian el numero, el nombre ni el documento. Esas dos columnas son
 * obligatorias y llevan un texto que dice donde esta el dato; la huella es la del identificador, no la del numero.
 */
@Component
public class DestinoDeCobroRepositorio {

    static final String TITULAR = "Titular verificado en entregas";
    static final String DOCUMENTO = "EN_ENTREGAS";
    static final String METODO = "ENTREGAS";

    /** Falso si ese identificador ya es de OTRA persona: no se pisa y el retiro no sigue. */
    public boolean espejar(DSLContext dsl, UUID usuarioId, Cuenta cuenta, OffsetDateTime ahora) {
        boolean verificada = cuenta.verificada();
        String estado = verificada ? "VERIFICADO" : "RECHAZADA".equals(cuenta.estado()) ? "RECHAZADO" : "PENDIENTE";
        // De a uno por cuenta: la tabla tiene dos unicos y ON CONFLICT solo cubre el id, asi que dos altas simultaneas
        // de la
        // misma cuenta chocaban en el otro (409 de la base).
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", "destino_de_cobro|" + cuenta.id());
        // Como sistema: la fila de otra persona no se ve con la sesion, y la base responde 42501 en vez de «es de
        // otro». Quien
        // es la persona sale de su sesion, y el WHERE no deja pisar la ajena.
        return Datos.comoSistema(
                        dsl,
                        () -> dsl.execute(
                                """
                        INSERT INTO nucleo_financiero.instrumento_fondeo AS i
                            (id, usuario_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre,
                             titular_documento, titular_coincide, moneda, es_principal, estado_verificacion,
                             metodo_verificacion, verificado_en, bloqueado_hasta)
                        VALUES (?, ?, 'CUENTA_BANCARIA', ?, ?, ?, ?, ?, ?, ?, false, ?, ?, ?::timestamptz, ?::timestamptz)
                        ON CONFLICT (id) DO UPDATE
                           SET entidad_financiera = excluded.entidad_financiera, enmascarado = excluded.enmascarado,
                               titular_coincide = excluded.titular_coincide, moneda = excluded.moneda,
                               estado_verificacion = excluded.estado_verificacion,
                               verificado_en = COALESCE(i.verificado_en, excluded.verificado_en),
                               bloqueado_hasta = excluded.bloqueado_hasta
                         WHERE i.usuario_id = excluded.usuario_id AND i.metodo_verificacion = excluded.metodo_verificacion
                        """,
                                cuenta.id(),
                                usuarioId,
                                cuenta.entidadFinanciera(),
                                huella(cuenta.id()),
                                cuenta.enmascarado(),
                                TITULAR,
                                DOCUMENTO,
                                // entregas no registra una cuenta que no sea de la persona (R-SEG-02) y un operador la
                                // verifica.
                                verificada,
                                cuenta.moneda(),
                                estado,
                                METODO,
                                verificada ? ahora : null,
                                cuenta.disponibleDesde().orElse(null)))
                == 1;
    }

    private static String huella(UUID cuentaId) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(("entregas:" + cuentaId).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
