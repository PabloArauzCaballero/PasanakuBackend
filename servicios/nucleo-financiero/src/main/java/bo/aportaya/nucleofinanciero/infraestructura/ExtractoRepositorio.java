package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code saldo_diario_billetera} y {@code certificado_saldo}. */
@Component
public class ExtractoRepositorio {

    public Optional<Cierre> cierreDelDia(DSLContext dsl, UUID cuentaId, LocalDate fecha) {
        Record fila = dsl.select(
                        DSL.field("saldo_disponible", BigDecimal.class),
                        DSL.field("saldo_retenido", BigDecimal.class),
                        DSL.field("cantidad_movimientos", Integer.class),
                        DSL.field("hash_registro", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "saldo_diario_billetera")))
                .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(DSL.field("fecha", LocalDate.class).eq(fecha))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Cierre(
                        Dinero.de(f.get("saldo_disponible", BigDecimal.class), Moneda.BOB),
                        Dinero.de(f.get("saldo_retenido", BigDecimal.class), Moneda.BOB),
                        f.get("cantidad_movimientos", Integer.class),
                        f.get("hash_registro", String.class)));
    }

    /**
     * D9 · rastro de la lectura del extracto de OTRA persona en {@code comun.registro_acceso_datos} (R-SEG-02, regla
     * 90.2.7). Sin contenido: ni importes ni movimientos; la justificacion es fija. Sin IP no hay rastro valido, y sin
     * rastro no se lee.
     */
    public void registrarLecturaAjena(DSLContext dsl, UUID consultor, UUID afectado, String ip, OffsetDateTime ahora) {
        registrarLecturaAjena(
                dsl, consultor, afectado, ip, ahora, "CU-15: extracto de otra persona (BILLETERA_VER_TERCEROS)");
    }

    /**
     * Igual, con la justificacion fija del caso de uso que leyo (CU-13: saldo y movimientos). Es una constante de cada
     * llamador, nunca texto del usuario: el rastro no carga contenido.
     */
    public void registrarLecturaAjena(
            DSLContext dsl, UUID consultor, UUID afectado, String ip, OffsetDateTime ahora, String justificacion) {
        if (ip == null || ip.isBlank()) {
            throw new IllegalArgumentException("El rastro de una lectura ajena exige el origen de la peticion.");
        }
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "HISTORIAL_PAGOS")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(DSL.field(DSL.name("justificacion"), String.class), justificacion)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }

    /** Folio correlativo por año: es lo que un tercero cita al verificar. */
    public String siguienteFolio(DSLContext dsl, int anio) {
        Integer emitidos = (Integer) dsl.fetchOne(
                        "SELECT count(*)::int FROM nucleo_financiero.certificado_saldo WHERE folio LIKE ?", anio + "-%")
                .get(0);
        return "%d-%06d".formatted(anio, (emitidos == null ? 0 : emitidos) + 1);
    }

    public UUID emitirCertificado(
            DSLContext dsl,
            UUID cuentaId,
            UUID solicitadoPor,
            String folio,
            String motivo,
            Dinero saldo,
            LocalDate fechaCorte,
            String hash,
            String url,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "certificado_saldo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_billetera_id", UUID.class), cuentaId)
                .set(DSL.field("solicitado_por", UUID.class), solicitadoPor)
                .set(DSL.field("folio", String.class), folio)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("saldo_certificado", BigDecimal.class), saldo.monto())
                .set(DSL.field("fecha_corte", LocalDate.class), fechaCorte)
                .set(DSL.field("hash_documento", String.class), hash)
                .set(DSL.field("url_documento", String.class), url)
                .set(DSL.field("emitido_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    public boolean coincideFolioYHash(DSLContext dsl, String folio, String hash) {
        return dsl.fetchCount(
                        DSL.table(DSL.name("nucleo_financiero", "certificado_saldo")),
                        DSL.field("folio").eq(folio),
                        DSL.field("hash_documento").eq(hash))
                > 0;
    }

    public record Cierre(Dinero disponible, Dinero retenido, int movimientos, String hash) {}
}
