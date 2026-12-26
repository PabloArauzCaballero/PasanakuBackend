package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** El hash que encadena las filas de {@link LibroDeBilletera}: alterar una del medio rompe la cadena y se nota. */
final class CadenaDelLibro {

    private CadenaDelLibro() {}

    static String ultimoHash(DSLContext dsl) {
        return dsl.select(DSL.field("hash_registro", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .orderBy(DSL.field("secuencia").desc())
                .limit(1)
                .fetchOne(DSL.field("hash_registro", String.class));
    }

    static String hashDe(UUID id, Dinero monto, String anterior) {
        String material = id + "|" + monto + "|" + (anterior == null ? "" : anterior);
        try {
            byte[] resumen = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(resumen);
        } catch (java.security.NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
