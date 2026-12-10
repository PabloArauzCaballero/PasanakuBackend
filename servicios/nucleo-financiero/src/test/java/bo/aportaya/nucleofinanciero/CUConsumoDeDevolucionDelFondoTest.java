package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeDevolucionDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeDevolucionDelFondo.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.DevolucionDelFondoEvento;
import bo.aportaya.nucleofinanciero.aplicacion.DevolucionDelFondoEvento.Beneficiario;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D24 / mayor H1.S2.M4 · la devolucion del fondo de garantia acredita la billetera de cada beneficiario y DEBITA la del
 * fondo. El productor (garantia) es un doble de CONTRATO: el evento se arma con la forma de {@code CU29DevolverFondo}
 * (`devoluciones` = participante, usuario, monto, moneda). Importes y personas sinteticos.
 */
class CUConsumoDeDevolucionDelFondoTest extends BaseDeRecargo {

    /** D34 · el fondo es de UN grupo: la devolucion sale de su billetera {@code FONDO_GRUPO}. */
    private UUID grupoDelFondo;

    @org.junit.jupiter.api.BeforeEach
    void grupoNuevo() {
        grupoDelFondo = aporte("0.00").grupo();
    }

    private static ConsumoDeDevolucionDelFondo devoluciones;

    @BeforeAll
    static void armarConsumo() {
        devoluciones = new ConsumoDeDevolucionDelFondo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new CuentasDeSistemaRepositorio(),
                libroReal,
                Reloj.delSistema());
    }

    private record Beneficiarios(UUID usuarioA, UUID billeteraA, UUID usuarioB, UUID billeteraB) {}

    private Beneficiarios dosPersonas() {
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        return new Beneficiarios(
                a,
                fixtura.billetera(a, "ESTANDAR", new BigDecimal("10.00")),
                b,
                fixtura.billetera(b, "ESTANDAR", new BigDecimal("0.00")));
    }

    private DevolucionDelFondoEvento evento(UUID fondoId, UUID eventoId, List<Beneficiario> b) {
        return new DevolucionDelFondoEvento(
                eventoId, UUID.randomUUID(), fondoId, grupoDelFondo, b);
    }

    private Beneficiario de(UUID usuario, String monto) {
        return new Beneficiario(UUID.randomUUID(), usuario, Dinero.de(monto, Moneda.BOB));
    }

    private ConsumoDeDevolucionDelFondo.Salida aplicar(DevolucionDelFondoEvento e) {
        return transaccion.execute(t -> devoluciones.procesar(e));
    }

    @Test
    @DisplayName(
            "Correcto + duplicado: el fondo devuelve 120 y 80 -> cada billetera sube lo suyo, la del fondo baja 200 y entregado dos veces (y con otro evento del mismo fondo) no duplica")
    void cadaBilleteraRecibeSuParte() {
        UUID fondo = fondoDe(grupoDelFondo);
        fixtura.acreditar(fondo, new BigDecimal("500.00"));
        var p = dosPersonas();
        BigDecimal fondoAntes = saldoDelLibro(fondo);
        UUID fondoId = UUID.randomUUID();
        var a = new Beneficiario(UUID.randomUUID(), p.usuarioA(), Dinero.de("120.00", Moneda.BOB));
        var b = new Beneficiario(UUID.randomUUID(), p.usuarioB(), Dinero.de("80.00", Moneda.BOB));
        var e = evento(fondoId, UUID.randomUUID(), List.of(a, b));

        var primera = aplicar(e);
        var segunda = aplicar(e);
        var otroEventoMismoFondo = aplicar(evento(fondoId, UUID.randomUUID(), List.of(a, b)));

        assertThat(primera.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(primera.transacciones()).hasSize(2);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(otroEventoMismoFondo.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(otroEventoMismoFondo.transacciones()).isEmpty();
        // El LIBRO (la cache no cuenta): 10 + 120, 0 + 80, y el fondo 200 menos.
        assertThat(saldoDelLibro(p.billeteraA())).isEqualByComparingTo("130.00");
        assertThat(saldoDelLibro(p.billeteraB())).isEqualByComparingTo("80.00");
        assertThat(fondoAntes.subtract(saldoDelLibro(fondo))).isEqualByComparingTo("200.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'DEVOLUCION' AND origen_tipo = 'AJUSTE' AND origen_id = ?",
                        fondoId))
                .isEqualTo(2);
        System.out.println("FONDO-DEVUELTO | beneficiarios 120.00 + 80.00 | libro A=130.00 B=80.00 | fondo -200.00"
                + " | entregado 3 veces -> transacciones DEVOLUCION="
                + contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'DEVOLUCION' AND origen_tipo = 'AJUSTE' AND origen_id = ?",
                        fondoId));
    }

    @Test
    @DisplayName(
            "Limite: devolver exactamente todo el saldo del fondo lo deja en 0; un evento anterior al campo (sin beneficiarios) se marca y no mueve nada")
    void bordes() {
        UUID fondo = fondoDe(grupoDelFondo);
        fixtura.acreditar(fondo, new BigDecimal("50.00"));
        BigDecimal todo = saldoDelLibro(fondo);
        var p = dosPersonas();

        var entero =
                aplicar(evento(UUID.randomUUID(), UUID.randomUUID(), List.of(de(p.usuarioA(), todo.toPlainString()))));

        assertThat(entero.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(p.billeteraA())).isEqualByComparingTo(new BigDecimal("10.00").add(todo));

        UUID antiguo = UUID.randomUUID();
        var sin = aplicar(evento(UUID.randomUUID(), antiguo, List.of()));
        assertThat(sin.resultado()).isEqualTo(Resultado.SIN_BENEFICIARIOS);
        assertThat(marcas(antiguo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Invalido: fondo sin saldo, beneficiario sin billetera, importe cero o monedas mezcladas se rechazan sin escribir ni marcar")
    void invalidos() {
        UUID fondo = fondoDe(grupoDelFondo);
        fixtura.acreditar(fondo, new BigDecimal("100.00"));
        var p = dosPersonas();
        BigDecimal disponible = saldoDelLibro(fondo);

        // Mas de lo que el fondo tiene: no se deja el fondo en negativo; el evento se reintenta cuando haya fondos.
        UUID exceso = UUID.randomUUID();
        var demas = evento(
                UUID.randomUUID(),
                exceso,
                List.of(de(p.usuarioA(), disponible.add(BigDecimal.ONE).toPlainString())));
        assertThatThrownBy(() -> aplicar(demas))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU12-01"));
        assertThat(marcas(exceso)).isZero();

        // Un beneficiario sin billetera: no se acredita a NADIE (todo o nada).
        UUID sinBilletera = UUID.randomUUID();
        var fantasma = evento(
                UUID.randomUUID(), sinBilletera, List.of(de(p.usuarioA(), "5.00"), de(fixtura.usuario(), "5.00")));
        assertThatThrownBy(() -> aplicar(fantasma))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU12-03"));
        assertThat(marcas(sinBilletera)).isZero();

        UUID cero = UUID.randomUUID();
        assertThatThrownBy(() -> aplicar(evento(UUID.randomUUID(), cero, List.of(de(p.usuarioA(), "0.00")))))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));

        UUID mezcla = UUID.randomUUID();
        var usd = new Beneficiario(UUID.randomUUID(), p.usuarioB(), Dinero.de("1.00", Moneda.USD));
        assertThatThrownBy(() -> aplicar(evento(UUID.randomUUID(), mezcla, List.of(de(p.usuarioA(), "1.00"), usd))))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));

        // Nada se movio en ninguno de los rechazos.
        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo(disponible);
        assertThat(saldoDelLibro(p.billeteraA())).isEqualByComparingTo("10.00");
        assertThat(saldoDelLibro(p.billeteraB())).isEqualByComparingTo("0.00");
    }
}
