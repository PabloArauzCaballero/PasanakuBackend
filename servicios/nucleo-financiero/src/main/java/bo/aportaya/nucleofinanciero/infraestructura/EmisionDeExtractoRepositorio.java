package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import bo.aportaya.nucleofinanciero.dominio.Extracto;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code estado_cuenta_billetera}: la constancia, inmutable, de cada extracto entregado (R-CTB-21). */
@Component
public class EmisionDeExtractoRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /** El rastro no lleva nada que haya escrito el operador: el motivo sale de una lista cerrada. */
    public void registrarDescargaAjena(
            DSLContext dsl,
            UUID operador,
            UUID titular,
            String motivo,
            int movimientos,
            String ip,
            OffsetDateTime ahora) {
        if (ip == null || ip.isBlank()) {
            throw new IllegalArgumentException("El rastro de una descarga ajena exige el origen de la peticion.");
        }
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), operador)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), titular)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "HISTORIAL_PAGOS")
                .set(DSL.field(DSL.name("operacion"), String.class), "EXPORTACION")
                .set(
                        DSL.field(DSL.name("justificacion"), String.class),
                        "CU-15: descarga del extracto de otra persona. Motivo: " + motivo)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), movimientos)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }

    public void registrar(DSLContext dsl, Emision e) {
        Datos.comoSistema(dsl, () -> dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "estado_cuenta_billetera")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("cuenta_billetera_id", UUID.class), e.cuentaId())
                .set(DSL.field("solicitado_por", UUID.class), e.solicitadoPor())
                .set(DSL.field("titular_nombre", String.class), e.titularNombre())
                .set(
                        DSL.field("motivo_tercero", String.class),
                        e.motivoDeTercero().orElse(null))
                .set(DSL.field("periodo_desde", LocalDate.class), e.extracto().desde())
                .set(DSL.field("periodo_hasta", LocalDate.class), e.extracto().hasta())
                .set(DSL.field("moneda", String.class), e.extracto().moneda().name())
                .set(DSL.field("formato", String.class), e.formato())
                .set(DSL.field("huella_codigo", String.class), e.codigo().huella())
                .set(
                        DSL.field("saldo_inicial", BigDecimal.class),
                        e.extracto().saldoInicial().monto())
                .set(
                        DSL.field("total_creditos", BigDecimal.class),
                        e.extracto().totalCreditos().monto())
                .set(
                        DSL.field("total_debitos", BigDecimal.class),
                        e.extracto().totalDebitos().monto())
                .set(
                        DSL.field("saldo_final", BigDecimal.class),
                        e.extracto().saldoFinal().monto())
                .set(
                        DSL.field("cantidad_movimientos", Integer.class),
                        e.extracto().lineas().size())
                .set(DSL.field("hash_archivo", String.class), e.huellaDelArchivo())
                .set(DSL.field("emitido_en", OffsetDateTime.class), e.emitidoEn())
                .set(DSL.field("entregado_en", OffsetDateTime.class), e.emitidoEn())
                .execute());
    }

    /** Lo unico que se le dice a quien trae el codigo: ni de quien es, ni cuanto. */
    public Optional<Comprobado> porCodigo(DSLContext dsl, CodigoDeComprobacion codigo) {
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("emitido_en", OffsetDateTime.class),
                        DSL.field("periodo_desde", LocalDate.class),
                        DSL.field("periodo_hasta", LocalDate.class),
                        DSL.field("hash_archivo", String.class))
                .from(DSL.table(DSL.name(ESQUEMA, "estado_cuenta_billetera")))
                .where(DSL.field("huella_codigo", String.class).eq(codigo.huella()))
                .fetchOptional(f -> new Comprobado(f.value1(), f.value2(), f.value3(), f.value4())));
    }

    public record Emision(
            UUID cuentaId,
            UUID solicitadoPor,
            String titularNombre,
            Optional<String> motivoDeTercero,
            Extracto extracto,
            String formato,
            CodigoDeComprobacion codigo,
            String huellaDelArchivo,
            OffsetDateTime emitidoEn) {}

    public record Comprobado(OffsetDateTime emitidoEn, LocalDate desde, LocalDate hasta, String huellaDelArchivo) {}
}
