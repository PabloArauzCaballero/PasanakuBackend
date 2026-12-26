package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-113 y CU-114 con el rol de produccion ({@code svc_publicidad}). {@code impresion_anuncio} y {@code clic_anuncio}
 * tienen politica de fila por el espectador: bajo el contexto de quien opera, la base rechazaba la impresion y, peor,
 * escondia lo gastado y lo facturable. Como dueño de la base —asi corren las demas pruebas— no se veia.
 */
class CU113CU114RolRealTest extends EscenarioDeCampana {

    private <T> T comoServicio(Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return accion.get();
        });
    }

    @Test
    @DisplayName("rls · CU-113 · correcto: la impresion de un espectador se registra y se cobra una sola vez por clave")
    void entrega() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPM");
        UUID espectador = fixtura.usuario();
        var entrada = new Entrada(espacioId, espectador, "clave-" + UUID.randomUUID());

        var una = comoServicio(() -> entregaCU.entregar(entrada, operaciones));
        var reintento = comoServicio(() -> entregaCU.entregar(entrada, operaciones));

        assertThat(una.anuncioId()).isEqualTo(enAire.anuncioId());
        assertThat(reintento.impresionId()).isEqualTo(una.impresionId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.impresion_anuncio WHERE anuncio_id = ? AND usuario_id = ?",
                        enAire.anuncioId(),
                        espectador))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 0.0200",
                        enAire.campanaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls · CU-113 · limite: el tope diario cuenta lo que gastaron OTROS espectadores")
    void topeDiario() {
        campanaEnAire("500.00", "0.03", "20.00", "CPM");
        comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        var segunda = comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        assertThat(segunda.anuncioId()).isNull();
        assertThat(segunda.motivo()).isEqualTo("SIN_ANUNCIO_ELEGIBLE");
    }

    @Test
    @DisplayName("rls · CU-113 · el clic y la conversion sobre la impresion de otra persona se registran")
    void clicYConversion() {
        campanaEnAire("500.00", "50.00", "3.00", "CPC");
        var impresion = comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));

        var clic = comoServicio(
                () -> entregaCU.registrarClic(impresion.impresionId(), "c-" + UUID.randomUUID(), operaciones));
        UUID conversion =
                comoServicio(() -> entregaCU.registrarConversion(clic.clicId(), null, "REGISTRO", null, operaciones));

        assertThat(clic.costo()).isEqualByComparingTo("3.0000");
        assertThat(conversion).isNotNull();
    }

    @Test
    @DisplayName("rls · CU-114 · el consumo del periodo suma las impresiones de los espectadores, no cero")
    void consumo() {
        campanaEnAire("500.00", "50.00", "20.00", "CPM");
        comoServicio(() -> entregaDelMesCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));
        String periodo = MES_TERMINADO.toString();

        var total = comoServicio(() -> liquidacionCU.consumoDelPeriodo(cuentaId, periodo, operaciones));

        assertThat(total.total()).isEqualByComparingTo("0.02");
    }

    @Test
    @DisplayName(
            "rls · CU-114 · liquidar factura lo consumido y cuadra con las impresiones; repetir el periodo no factura dos veces")
    void liquidacion() {
        campanaEnAire("500.00", "50.00", "20.00", "CPM");
        for (int i = 0; i < 3; i++) {
            comoServicio(() -> entregaDelMesCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));
        }
        var pedido = new CU114LiquidarPublicidad.Entrada(cuentaId, MES_TERMINADO.toString(), null, null);

        var factura = comoServicio(() -> liquidacionCU.liquidar(pedido, operaciones));

        assertThat(factura.montoTotal()).isEqualByComparingTo("0.06");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM publicidad.factura_publicidad f
                         WHERE f.id = ? AND f.monto_total = (
                               SELECT ROUND(SUM(i.costo), 2) FROM publicidad.impresion_anuncio i
                                 JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                                 JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                                 JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                                WHERE c.cuenta_publicitaria_id = f.cuenta_publicitaria_id)
                        """,
                        factura.facturaPublicidadId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.linea_factura_publicidad WHERE factura_publicidad_id = ? AND monto = 0.06",
                        factura.facturaPublicidadId()))
                .isEqualTo(1);
        assertThatThrownBy(() -> comoServicio(() -> liquidacionCU.liquidar(pedido, operaciones)))
                .hasMessageContaining("ya esta liquidado");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · CU-114 · con tres campanas hay una linea por cada una, la suma es el total al centavo y el evento lleva la moneda")
    void lineasPorCampana() {
        // 0.0250 cada una: 0.0750 → 0.08. Por piso da 0.02 a cada una y sobran dos centavos.
        for (int i = 0; i < 3; i++) {
            campanaEnAire("500.00", "0.025", "25.00", "CPM");
            comoServicio(() -> entregaDelMesCU.entregar(new Entrada(espacioId, fixtura.usuario()), operaciones));
        }
        var factura = comoServicio(() -> liquidacionCU.liquidar(
                new CU114LiquidarPublicidad.Entrada(cuentaId, MES_TERMINADO.toString(), null, null), operaciones));

        assertThat(factura.montoTotal()).isEqualByComparingTo("0.08");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM publicidad.factura_publicidad f
                         WHERE f.id = ?
                           AND (SELECT count(*) FROM publicidad.linea_factura_publicidad l WHERE l.factura_publicidad_id = f.id) = 3
                           AND (SELECT SUM(l.monto) FROM publicidad.linea_factura_publicidad l
                                 WHERE l.factura_publicidad_id = f.id) = f.monto_total
                        """,
                        factura.facturaPublicidadId()))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM publicidad.evento_dominio
                         WHERE tipo = 'publicidad.factura_publicidad_generada' AND payload->>'facturaPublicidadId' = ?
                           AND payload->>'moneda' = 'BOB' AND payload->>'montoTotal' = '0.08'
                           AND payload->>'conCuentaPorCobrar' IS NULL
                        """,
                        factura.facturaPublicidadId().toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls · CU-114 · las vistas y los clics solo los ve el sistema: ni el espectador ni otra persona")
    void soloElSistemaVeLasVistas() {
        campanaEnAire("500.00", "50.00", "3.00", "CPC");
        UUID espectador = fixtura.usuario();
        var vista = comoServicio(() -> entregaCU.entregar(new Entrada(espacioId, espectador), operaciones));
        comoServicio(() -> entregaCU.registrarClic(vista.impresionId(), "c-" + UUID.randomUUID(), operaciones));

        for (UUID quien : new UUID[] {espectador, fixtura.usuario()}) {
            assertThat(comoServicio(() -> vistasYClics(quien.toString(), "PARTICIPANTE")))
                    .isZero();
        }
        assertThat(comoServicio(() -> vistasYClics("", ""))).as("sin sesion").isZero();
        assertThat(comoServicio(() -> vistasYClics(espectador.toString(), "sistema")))
                .isPositive();
    }

    private int vistasYClics(String usuario, String rol) {
        dsl.execute("SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', ?, true)", usuario, rol);
        // Con el rol del servicio: `contar` usa el del dueno, al que la politica de fila no alcanza.
        return dsl.fetchOne(
                        "SELECT ((SELECT count(*) FROM publicidad.impresion_anuncio) + (SELECT count(*) FROM publicidad.clic_anuncio))::int")
                .get(0, Integer.class);
    }
}
