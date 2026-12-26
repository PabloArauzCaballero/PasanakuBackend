package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes.Pendiente;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas de liquidar meses pasados: consumir en un mes, liquidarlo y leer lo pendiente. */
abstract class EscenarioDeLiquidacion extends EscenarioDeCampana {

    static final YearMonth ENERO = YearMonth.of(2026, 1);
    static final YearMonth FEBRERO = YearMonth.of(2026, 2);
    static final YearMonth MARZO = YearMonth.of(2026, 3);

    final ConsultarLiquidacionesPendientes consulta =
            new ConsultarLiquidacionesPendientes(new Datos(dsl), new FacturacionRepositorio(), Reloj.delSistema());

    Entregable enAire;

    @BeforeEach
    void campana() {
        enAire = campanaEnAire("5000.00", "500.00", "20.00", "CPM");
    }

    static <T> T comoServicio(Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return accion.get();
        });
    }

    void consumir(YearMonth mes, String costo, String moneda) {
        dslFixtura.execute(
                "INSERT INTO publicidad.impresion_anuncio (anuncio_id, mostrada_en, costo, moneda) VALUES (?, ?::timestamptz, ?::numeric, ?)",
                enAire.anuncioId(),
                mes.atEndOfMonth().atTime(23, 30).atZone(Reloj.ZONA).toOffsetDateTime(),
                costo,
                moneda);
    }

    CU114LiquidarPublicidad.Salida liquidar(YearMonth mes) {
        return comoServicio(() -> liquidacionCU.liquidar(
                new CU114LiquidarPublicidad.Entrada(cuentaId, mes.toString(), null, null), operaciones));
    }

    List<Pendiente> pendientes() {
        List<Pendiente> todos = new ArrayList<>();
        Optional<Pendiente> ultima = Optional.empty();
        do {
            var desde = ultima;
            var pagina = comoServicio(() -> consulta.pendientes(
                    2, desde.map(p -> p.mes().toString()), desde.map(Pendiente::cuentaId), operaciones));
            todos.addAll(pagina.items());
            ultima = pagina.ultima();
        } while (ultima.isPresent());
        assertThat(todos).as("el cursor no repite ni saltea").doesNotHaveDuplicates();
        return todos.stream().filter(p -> p.cuentaId().equals(cuentaId)).toList();
    }

    /** Una factura como las de antes: sin lineas y emitida sin los controles de hoy. */
    void facturaDeAntes(YearMonth mes, String total) {
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            """
                            INSERT INTO publicidad.factura_publicidad
                                (cuenta_publicitaria_id, periodo, monto_total, moneda, estado, generada_en)
                            VALUES (?, ?, ?::numeric, 'BOB', 'GENERADA', now())
                            """,
                            cuentaId,
                            mes.toString(),
                            total);
        });
    }
}
