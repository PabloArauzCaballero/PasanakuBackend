package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.ArmarExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Archivo;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Motivo;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Pedido;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DibujanteDeQrZxing;
import bo.aportaya.nucleofinanciero.infraestructura.EmisionDeExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoDelLibroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El extracto con el rol real de la base; la siembra y la mirada, con el dueño. */
abstract class BaseDeExtracto {

    /** Las de application.yml. */
    private static final int PAGINAS = 100;

    protected static final String IP = "10.0.0.9";

    protected static DSLContext dueno;
    protected static FixturaDeBilletera fixtura;
    protected static TransactionTemplate transaccion;
    protected static ArmarExtracto armar;
    protected static CU15DescargarExtracto descarga;
    /** Doble de identidad: lo que contesta sobre cualquiera. El cliente real lo prueba NombreDelTitularPactoContratoTest. */
    protected static final String TITULAR = "Ana Sintética Prueba";

    protected static volatile Optional<String> nombreEnIdentidad = Optional.of(TITULAR);
    private static UUID puente;

    @BeforeAll
    static void armarExtracto() {
        dueno = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        fixtura = new FixturaDeBilletera(dueno);
        puente = fixtura.puenteDeCustodia();
        // Los movimientos de estas pruebas son de meses pasados: R-UIF-04 pide una cotizacion anterior a cada uno.
        dueno.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', DATE '2026-01-01', 6.96, 'MANUAL', now()) ON CONFLICT DO NOTHING
                """);

        DataSource fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        var dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        var manager = new DataSourceTransactionManager(fuente);
        transaccion = new TransactionTemplate(manager);
        transaccion.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        var enTransaccion = new ArmarExtracto(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new ExtractoDelLibroRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                366,
                50_000);
        // Sin Spring no hay quien lea @Transactional: se le pone la misma transaccion a mano.
        armar = new ArmarExtracto(null, null, null, null, null, 0, 0) {
            @Override
            public Armado armar(UUID cuenta, LocalDate desde, LocalDate hasta, boolean delegado, ContextoSesion ctx) {
                return transaccion.execute(t -> enTransaccion.armar(cuenta, desde, hasta, delegado, ctx));
            }
        };
        descarga = new CU15DescargarExtracto(
                new Datos(dsl),
                manager,
                armar,
                new EmisionDeExtractoRepositorio(),
                new DibujanteDeQrZxing("https://sitio.example/comprobar-extracto"),
                usuario -> nombreEnIdentidad,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                PAGINAS);
    }

    protected record Persona(UUID id, UUID cuenta, ContextoSesion ctx) {}

    protected static Persona persona() {
        UUID id = fixtura.usuario();
        return new Persona(id, fixtura.billetera(id, "ESTANDAR", BigDecimal.ZERO), sesion(id, "PARTICIPANTE"));
    }

    protected static ContextoSesion sesion(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    /** La hora de Bolivia, sin horario de verano: UTC-4. */
    protected static OffsetDateTime enLaPaz(String fechaYHora) {
        return OffsetDateTime.parse(fechaYHora + "-04:00");
    }

    protected static void entra(UUID cuenta, String monto, OffsetDateTime cuando) {
        mover(cuenta, "RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), true, monto, "Recarga acreditada", cuando);
    }

    protected static void sale(UUID cuenta, String monto, OffsetDateTime cuando) {
        mover(cuenta, "RETIRO", "ORDEN_RETIRO", UUID.randomUUID(), false, monto, "Retiro pagado", cuando);
    }

    protected static UUID mover(
            UUID cuenta,
            String tipo,
            String origenTipo,
            UUID origenId,
            boolean credito,
            String monto,
            String glosa,
            OffsetDateTime cuando) {
        UUID id = UUID.randomUUID();
        dueno.transaction(c -> {
            var tx = DSL.using(c);
            UUID asiento = "TRANSFERENCIA_P2P".equals(tipo) ? asientoDe(tx, id, new BigDecimal(monto), cuando) : null;
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en, asiento_contable_id)
                    VALUES (?, ?, 'APLICADA', 'BOB', ?, ?, ?, 'API', ?, repeat('a', 64), CAST(? AS timestamptz),
                            CAST(? AS timestamptz), CAST(? AS uuid))
                    """,
                    id,
                    tipo,
                    new BigDecimal(monto),
                    origenTipo,
                    origenId,
                    "extracto-" + id,
                    cuando,
                    cuando,
                    asiento);
            for (boolean propia : List.of(true, false)) {
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_billetera
                            (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto, glosa, registrado_en)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, CAST(? AS timestamptz))
                        """,
                        id,
                        propia ? cuenta : puente,
                        propia ? 1 : 2,
                        propia == credito ? "CREDITO" : "DEBITO",
                        new BigDecimal(monto),
                        glosa,
                        cuando);
            }
            if ("REVERSO".equals(tipo)) {
                // R-BIL-51: un reverso dice de que movimiento sale, en la misma transaccion.
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.devolucion_de_movimiento
                            (transaccion_original_id, via, monto, moneda, transaccion_id)
                        VALUES (?, 'REVERSO', ?, 'BOB', ?)
                        """,
                        origenId,
                        new BigDecimal(monto),
                        id);
            }
        });
        return id;
    }

    /** R-CTB-19: una transferencia no entra sin su asiento. SINTETICO, con una cuenta propia en los dos lados. */
    private static UUID asientoDe(DSLContext tx, UUID transaccion, BigDecimal monto, OffsetDateTime cuando) {
        tx.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_contable
                    (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                VALUES (gen_random_uuid(), 'T270-EXT', 'Cuenta sintetica de prueba', 'PASIVO', 'ACREEDORA', 'BOB', 1, true, 0)
                ON CONFLICT (codigo) DO NOTHING
                """);
        UUID asiento = UUID.randomUUID();
        tx.execute(
                """
                INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                VALUES (?, CAST(? AS timestamptz), 'prueba', 'BILLETERA', ?, 'CONFIRMADO')
                """,
                asiento,
                cuando,
                transaccion);
        tx.execute(
                """
                INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                SELECT ?, c.id, l.debe * CAST(? AS numeric), (1 - l.debe) * CAST(? AS numeric), 'BOB', 'prueba'
                  FROM nucleo_financiero.cuenta_contable c, (VALUES (1), (0)) AS l(debe) WHERE c.codigo = 'T270-EXT'
                """,
                asiento,
                monto,
                monto);
        return asiento;
    }

    protected static Archivo bajar(Persona p, String desde, String hasta, Formato formato) {
        return descarga.descargar(pedido(p.cuenta(), desde, hasta, formato, Optional.empty(), false), p.ctx());
    }

    protected static Pedido pedido(
            UUID cuenta, String desde, String hasta, Formato formato, Optional<Motivo> motivo, boolean delegado) {
        return new Pedido(cuenta, LocalDate.parse(desde), LocalDate.parse(hasta), formato, motivo, delegado, IP);
    }

    protected static List<String> renglones(Archivo csv) {
        return Arrays.asList(new String(csv.contenido(), StandardCharsets.UTF_8).split("\r\n"));
    }

    protected static String codigoDe(Archivo csv) {
        return renglones(csv).stream()
                .filter(r -> r.startsWith("Código de verificación;"))
                .findFirst()
                .orElseThrow()
                .split(";")[1];
    }

    protected static int contar(String sql, Object... parametros) {
        return ((Number) dueno.fetchValue(sql, parametros)).intValue();
    }
}
