package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad.Correccion;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad.NotaQueNoEntra;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.erp.infraestructura.NotasDeCreditoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-104 · una factura de publicidad corregida no se cobra dos veces (R-CTB-59), con {@code svc_erp} y PostgreSQL real. */
class CU104CorreccionDePublicidadTest extends EscenarioDeAnulacion {

    private static final BigDecimal TOTAL = new BigDecimal("125.50");
    private static final String POR_CORREGIR = "AP-CU104-10";

    private final NotaDeCreditoDePublicidad notas = new NotaDeCreditoDePublicidad(
            new Datos(dsl),
            new CobranzasRepositorio(),
            new NotasDeCreditoRepositorio(),
            new Outbox("erp"),
            Reloj.delSistema());
    private final UUID factura = fixtura.facturaDePublicidad(UUID.randomUUID(), "125.50", "BOB");
    private final Correccion correccion = new Correccion(UUID.randomUUID(), factura, TOTAL, Moneda.BOB);

    private static <T> T conSuRol(Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return accion.get();
        });
    }

    private UUID abrir(UUID deLaFactura) {
        return conSuRol(() -> cobroCU.abrir(
                new EntradaCuenta("FACTURA_PUBLICIDAD", deLaFactura, null, TOTAL, "BOB", LocalDate.of(2670, 6, 1)),
                cargador));
    }

    private UUID cobrar(UUID cuenta, String monto) {
        return conSuRol(() -> cobroCU.cobrar(
                        new EntradaCobro(cuenta, new BigDecimal(monto), "TRANSFERENCIA", UUID.randomUUID()), aprobador)
                .cobroId());
    }

    /** Lo que hace el consumidor con cada mensaje: la anota en una transaccion y emite la nota en otra. */
    private NotaDeCreditoDePublicidad.Resultado llega() {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        conSuRol(() -> {
            notas.anotar(correccion, sistema);
            return true;
        });
        return conSuRol(() -> notas.emitir(correccion, sistema));
    }

    private BigDecimal porCobrar(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        "SELECT monto - erp.fn_ctb_saldado('CUENTA_POR_COBRAR', id) FROM erp.cuenta_por_cobrar WHERE id = ?",
                        cuenta)
                .get(0, BigDecimal.class);
    }

    private void noSeCobra(UUID cuenta) {
        rechazaCon(POR_CORREGIR, () -> cobrar(cuenta, "1.00"));
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.cobro_cuenta_por_cobrar (id, cuenta_por_cobrar_id, monto, moneda, fecha_cobro,
                               forma_cobro, registrado_por, clave_idempotencia)
                        VALUES (gen_random_uuid(), ?, 1.00, 'BOB', now(), 'TRANSFERENCIA', ?, gen_random_uuid())
                        """,
                        cuenta,
                        aprobador.usuarioId()))
                .contains("R-CTB-59");
    }

    private int avisos(UUID cuenta, String tipo) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM erp.evento_dominio
                         WHERE agregado_id = ? AND tipo = ? AND payload->>'cuentaPorCobrarId' = agregado_id::text
                           AND payload->>'facturaPublicidadId' = ?
                        """,
                        cuenta,
                        tipo,
                        factura.toString())
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "Dada la cuenta de una factura de publicidad · Cuando se confirma su anulación · Entonces publicidad recibe el aviso; pedida y sin confirmar, no")
    void anulada() {
        UUID cuenta = abrir(factura);
        pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide);
        assertThat(avisos(cuenta, "erp.cuenta_de_publicidad_anulada")).isZero();
        resolver(Tipo.CUENTA_POR_COBRAR, cuenta, Resultado.CONFIRMADA, confirma);
        assertThat(dsl.fetchOne(
                                "SELECT payload->>'facturaPublicidadId' FROM erp.evento_dominio WHERE agregado_id = ? AND tipo = 'erp.cuenta_de_publicidad_anulada'",
                                cuenta)
                        .get(0, String.class))
                .isEqualTo(factura.toString());
    }

    @Test
    @DisplayName(
            "Dada una cuenta ya anulada · Cuando llega la nota de su corrección · Entonces queda atendida sin emitirla y el aviso se repite")
    void notaSobreCuentaAnulada() {
        UUID cuenta = abrir(factura);
        anular(Tipo.CUENTA_POR_COBRAR, cuenta);

        assertThat(llega()).isEqualTo(NotaDeCreditoDePublicidad.Resultado.SIN_EFECTO);
        assertThat(avisos(cuenta, "erp.cuenta_de_publicidad_anulada")).isEqualTo(2);
        assertThat(avisos(cuenta, "erp.nota_de_publicidad_emitida")).isZero();
    }

    @Test
    @DisplayName("cuadre: factura, corrección y nueva liquidación dejan el total por cobrar una sola vez")
    void unaSolaVez() {
        UUID vieja = abrir(factura);
        assertThat(llega()).isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
        assertThat(avisos(vieja, "erp.nota_de_publicidad_emitida"))
                .as("publicidad espera este aviso para volver a facturar")
                .isEqualTo(1);
        UUID nueva = abrir(fixtura.facturaDePublicidad(UUID.randomUUID(), "125.50", "BOB"));
        assertThat(llega()).as("repetida").isEqualTo(NotaDeCreditoDePublicidad.Resultado.YA_EMITIDA);
        assertThat(avisos(vieja, "erp.nota_de_publicidad_emitida"))
                .as("el aviso se repite")
                .isEqualTo(2);

        assertThat(porCobrar(vieja).add(porCobrar(nueva))).isEqualByComparingTo(TOTAL);
        assertThatThrownBy(() -> cobrar(vieja, "0.01")).hasMessageContaining("excede el saldo pendiente (0.00)");
        cobrar(nueva, "125.50");
        assertThat(porCobrar(vieja).add(porCobrar(nueva))).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName(
            "Dada una corrección cuya nota todavía no entró · Cuando Tesorería quiere cobrar la cuenta vieja · Entonces el sistema"
                    + " devuelve CUENTA_POR_CORREGIR; con la nota adentro ya no queda nada que cobrar")
    void cobradaEnParte() {
        UUID cuenta = abrir(factura);
        UUID cobro = cobrar(cuenta, "25.50");
        assertThatThrownBy(this::llega).isInstanceOf(NotaQueNoEntra.class);
        noSeCobra(cuenta);

        anular(Tipo.COBRO, cobro);
        assertThat(avisos(cuenta, "erp.cuenta_de_publicidad_sin_cobros")).isEqualTo(1);
        noSeCobra(cuenta);
        assertThat(llega()).as("el mismo mensaje, reprocesado").isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
        assertThat(porCobrar(cuenta)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("compensa: una cuenta cobrada entera no recibe la nota, y si se anula su cobro no se vuelve a cobrar")
    void cobradaEntera() {
        UUID cuenta = abrir(factura);
        UUID cobro = cobrar(cuenta, "125.50");
        assertThatThrownBy(this::llega).isInstanceOf(NotaQueNoEntra.class);
        assertThat(porCobrar(cuenta)).isEqualByComparingTo("0");
        anular(Tipo.COBRO, cobro);
        noSeCobra(cuenta);
        assertThat(llega()).isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
    }

    @Test
    @DisplayName(
            "fuera de orden: la corrección que llega antes que su cuenta la deja sin cobrar, y entra al reintentar")
    void antesQueLaCuenta() {
        assertThatThrownBy(this::llega).isExactlyInstanceOf(IllegalStateException.class);
        UUID cuenta = abrir(factura);
        noSeCobra(cuenta);
        assertThat(llega()).isEqualTo(NotaDeCreditoDePublicidad.Resultado.EMITIDA);
        assertThat(porCobrar(cuenta)).isEqualByComparingTo("0");
    }
}
