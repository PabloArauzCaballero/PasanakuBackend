package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.CruceDeBanco.Candidato;
import bo.aportaya.erp.dominio.ExtractoCargado;
import bo.aportaya.erp.dominio.ExtractoDeBanco.Linea;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Los extractos del banco de la empresa. Append-only: se cargan y se leen. */
@Component
public class ExtractosDeEmpresaRepositorio {

    /** Vacio si ese archivo ya estaba: lo decide el unico de la huella (R-CTB-62), no una lectura previa. */
    public Optional<UUID> cargar(DSLContext dsl, String moneda, String huella, List<Linea> lineas, UUID cargadoPor) {
        var desde = lineas.stream().map(Linea::fecha).min(LocalDate::compareTo).orElseThrow();
        var hasta = lineas.stream().map(Linea::fecha).max(LocalDate::compareTo).orElseThrow();
        var alta = dsl.fetchOptional(
                """
                INSERT INTO erp.extracto_de_empresa (moneda, desde, hasta, huella, lineas, cargado_por)
                VALUES (?, ?::date, ?::date, ?, ?, ?::uuid)
                ON CONFLICT (huella) DO NOTHING
                RETURNING id
                """,
                moneda,
                desde,
                hasta,
                huella,
                lineas.size(),
                cargadoPor);
        var id = alta.map(f -> f.get("id", UUID.class));
        id.ifPresent(extracto -> lineas.forEach(l -> dsl.execute(
                """
                INSERT INTO erp.linea_de_extracto_de_empresa
                    (extracto_de_empresa_id, orden, fecha, referencia, descripcion, sentido, monto, moneda)
                VALUES (?::uuid, ?, ?::date, ?, ?, ?, ?, ?)
                """,
                extracto,
                l.orden(),
                l.fecha(),
                l.referencia(),
                l.descripcion(),
                l.sentido(),
                l.monto(),
                moneda)));
        return id;
    }

    public List<ExtractoCargado> ultimos(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT id, moneda, desde, hasta, lineas, registrado_en FROM erp.extracto_de_empresa
                         ORDER BY registrado_en DESC, id DESC LIMIT 50
                        """)
                .map(ExtractosDeEmpresaRepositorio::extracto);
    }

    public Optional<ExtractoCargado> uno(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        "SELECT id, moneda, desde, hasta, lineas, registrado_en FROM erp.extracto_de_empresa WHERE id = ?::uuid",
                        id)
                .map(ExtractosDeEmpresaRepositorio::extracto);
    }

    public List<Linea> lineas(DSLContext dsl, UUID extractoId) {
        return dsl.fetch(
                        """
                        SELECT orden, fecha, referencia, descripcion, sentido, monto
                          FROM erp.linea_de_extracto_de_empresa
                         WHERE extracto_de_empresa_id = ?::uuid ORDER BY orden
                        """,
                        extractoId)
                .map(f -> new Linea(
                        f.get("orden", Integer.class),
                        f.get("fecha", LocalDate.class),
                        f.get("referencia", String.class),
                        f.get("descripcion", String.class),
                        f.get("sentido", String.class),
                        f.get("monto", BigDecimal.class)));
    }

    /** Pagos y cobros no anulados que pasan por un banco, de esa moneda y entre esos dias. */
    public List<Candidato> documentos(DSLContext dsl, String moneda, LocalDate desde, LocalDate hasta) {
        return dsl.fetch(
                        """
                SELECT d.* FROM (
                  SELECT 'PAGO_A_PROVEEDOR' AS origen, p.id, (p.fecha_pago AT TIME ZONE 'America/La_Paz')::date AS dia,
                         'EGRESO' AS sentido, p.monto, p.numero_comprobante AS referencia
                    FROM erp.pago_a_proveedor p
                   WHERE p.moneda = ? AND p.forma_pago <> 'EFECTIVO' AND NOT erp.fn_ctb_anulado('PAGO', p.id)
                  UNION ALL
                  SELECT 'COBRO', k.id, (k.fecha_cobro AT TIME ZONE 'America/La_Paz')::date, 'INGRESO', k.monto, NULL
                    FROM erp.cobro_cuenta_por_cobrar k
                   WHERE k.moneda = ? AND k.forma_cobro <> 'EFECTIVO' AND NOT erp.fn_ctb_anulado('COBRO', k.id)) d
                 WHERE d.dia BETWEEN ?::date AND ?::date
                 ORDER BY d.dia, d.id
                """,
                        moneda,
                        moneda,
                        desde,
                        hasta)
                .map(f -> new Candidato(
                        f.get("origen", String.class),
                        f.get("id", UUID.class),
                        f.get("dia", LocalDate.class),
                        f.get("sentido", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("referencia", String.class)));
    }

    private static ExtractoCargado extracto(Record f) {
        return new ExtractoCargado(
                f.get("id", UUID.class),
                f.get("moneda", String.class).strip(),
                f.get("desde", LocalDate.class),
                f.get("hasta", LocalDate.class),
                f.get("lineas", Integer.class),
                f.get("registrado_en", OffsetDateTime.class));
    }
}
