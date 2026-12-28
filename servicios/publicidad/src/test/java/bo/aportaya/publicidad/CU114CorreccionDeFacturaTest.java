package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU114CorregirFactura;
import bo.aportaya.publicidad.consumo.ConsumidorDeCobrosDeErpKafka;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.NotaDeCreditoRepositorio;
import bo.aportaya.publicidad.trabajos.MedidorDeCorreccionesSinConfirmar;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · corregir una factura no cobrada: nota por el total, dos personas, la original no se toca. */
class CU114CorreccionDeFacturaTest extends EscenarioDeLiquidacion {

    static final String MOTIVO = "se facturo dos veces el mismo mes";
    CU114CorregirFactura correccion;
    ConsumidorDeCobrosDeErpKafka cobros;
    ContextoSesion quienPide;
    ContextoSesion quienAprueba;

    @BeforeEach
    void preparar() {
        var notas = new NotaDeCreditoRepositorio();
        correccion = new CU114CorregirFactura(
                new Datos(dsl), notas, new AnuncianteRepositorio(), new Outbox("publicidad"), Reloj.delSistema(), true);
        cobros = new ConsumidorDeCobrosDeErpKafka(
                new Datos(dsl), notas, Reloj.delSistema(), transaccion.getTransactionManager());
        quienPide = contextoDe(UUID.randomUUID());
        quienAprueba = contextoDe(UUID.randomUUID());
    }

    @Test
    @DisplayName(
            "Dada una factura sin cobros con una corrección pedida · Cuando la aprueba otra persona y erp confirma la nota · Entonces la factura no cambia y su consumo vuelve a entrar en la siguiente")
    void aprobada() {
        consumir(ENERO, "100", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        UUID cuenta = UUID.randomUUID();
        cuentaAbierta(factura, cuenta);
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));
        assertThat(nota.estado()).isEqualTo("PENDIENTE");
        assertThat(nota.monto()).isEqualByComparingTo("100.00");
        assertThat(pendientes()).as("pendiente no cambia lo facturado").isEmpty();

        assertThat(comoServicio(() -> correccion.resolver(nota.id(), true, quienAprueba))
                        .estado())
                .isEqualTo("APROBADA");

        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE id = ? AND monto_total = 100",
                        factura))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM publicidad.evento_dominio WHERE agregado_id = ? AND tipo = 'publicidad.factura_publicidad_corregida'""",
                        nota.id()))
                .isEqualTo(1);
        assertThat(pendientes())
                .as("sin la confirmacion de erp no se vuelve a facturar")
                .isEmpty();
        assertThat(sinConfirmar(24)).as("recien aprobada").doesNotContain(nota.id());
        assertThat(sinConfirmar(0)).contains(nota.id());
        notaEmitida(factura, cuenta);
        assertThat(sinConfirmar(0)).as("confirmada").doesNotContain(nota.id());
        assertThat(liquidar(FEBRERO).montoTotal()).isEqualByComparingTo("100.00");
        assertThat(pendientes()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dada una factura con una corrección pendiente · Cuando se pide otra o se resuelve dos veces · Entonces se rechaza, y solo tras un rechazo se puede pedir de nuevo")
    void sinDuplicar() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));

        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienAprueba)))
                .hasMessageContaining("ya tiene una correccion");
        comoServicio(() -> correccion.resolver(nota.id(), false, quienAprueba));
        assertThatThrownBy(() -> comoServicio(() -> correccion.resolver(nota.id(), true, quienAprueba)))
                .hasMessageContaining("No hay una correccion pendiente");
        assertThat(comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide))
                        .id())
                .isNotEqualTo(nota.id());
    }

    @Test
    @DisplayName(
            "Dada una corrección pedida · Cuando quien la pidió intenta aprobarla · Entonces la aplicación y la base la rechazan")
    void mismaPersona() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));

        assertThatThrownBy(() -> comoServicio(() -> correccion.resolver(nota.id(), true, quienPide)))
                .hasMessageContaining("persona distinta");
        assertThat(rechazaLaBase(
                        """
                        UPDATE publicidad.nota_credito_publicidad SET estado = 'APROBADA', resuelta_por = solicitada_por, resuelta_en = now() WHERE id = ?""",
                        nota.id()))
                .contains("ck_nota_credito_publicidad_segregacion");
        assertThat(rechazaLaBase("UPDATE publicidad.nota_credito_publicidad SET monto = 1 WHERE id = ?", nota.id()))
                .contains("R-PUB-53");
    }

    @Test
    @DisplayName(
            "Dada una factura con un cobro registrado · Cuando se pide o se aprueba su corrección · Entonces se rechaza porque ya tiene cobros")
    void cobrada() {
        consumir(ENERO, "10", "BOB");
        consumir(FEBRERO, "20", "BOB");
        UUID enero = liquidar(ENERO).facturaPublicidadId();
        UUID febrero = liquidar(FEBRERO).facturaPublicidadId();
        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(febrero, MOTIVO, quienPide)))
                .as("sin el aviso de erp no se sabe si se cobro")
                .hasMessageContaining("Todavia no se sabe");
        UUID cuentaDeFebrero = UUID.randomUUID();
        cuentaAbierta(febrero, cuentaDeFebrero);
        var pedidaAntesDelCobro = comoServicio(() -> correccion.solicitar(febrero, MOTIVO, quienPide));

        aviso(enero, UUID.randomUUID(), false);
        aviso(febrero, cuentaDeFebrero, true);

        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(enero, MOTIVO, quienPide)))
                .hasMessageContaining("ya tiene cobros");
        assertThatThrownBy(() -> comoServicio(() -> correccion.resolver(pedidaAntesDelCobro.id(), true, quienAprueba)))
                .hasMessageContaining("ya tiene cobros");
        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(UUID.randomUUID(), MOTIVO, quienPide)))
                .hasMessageContaining("no existe");
    }

    @Test
    @DisplayName("rechaza · la lista no muestra como corregible una factura con cobros, y pagina por cursor")
    void lista() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        aviso(factura, UUID.randomUUID(), true);

        var pagina = comoServicio(() -> correccion.facturas(null, 100, quienPide));
        var fila =
                pagina.stream().filter(f -> f.id().equals(factura)).findFirst().orElseThrow();
        assertThat(fila.conCobros()).isTrue();
        assertThat(fila.monto()).isEqualByComparingTo("10.00");
        assertThat(comoServicio(() -> correccion.facturas(factura, 100, quienPide)))
                .noneMatch(f -> f.id().equals(factura));
    }

    @Test
    @DisplayName("rechaza · aprobada con el aviso del cobro atrasado: sin la nota en erp no se vuelve a facturar")
    void avisoAtrasado() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        UUID cuenta = UUID.randomUUID();
        cuentaAbierta(factura, cuenta);
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));
        comoServicio(() -> correccion.resolver(nota.id(), true, quienAprueba));

        // erp ya la habia cobrado, rechaza la nota y nunca la confirma; el aviso del cobro llega despues.
        aviso(factura, cuenta, true);

        assertThat(pendientes()).isEmpty();
        assertThat(comoServicio(() -> correccion.facturas(null, 100, quienPide)).stream()
                        .filter(f -> f.id().equals(factura))
                        .findFirst()
                        .orElseThrow()
                        .acreditada())
                .isFalse();
    }

    @Test
    @DisplayName(
            "Dada una factura con comprobante fiscal · Cuando se pide corregirla · Entonces se rechaza y la resuelve Contabilidad")
    void conComprobanteFiscal() {
        consumir(ENERO, "10", "BOB");
        UUID factura = comoServicio(() -> liquidacionCU.liquidar(
                        new CU114LiquidarPublicidad.Entrada(cuentaId, ENERO.toString(), UUID.randomUUID(), null),
                        operaciones))
                .facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());

        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide)))
                .hasMessageContaining("comprobante fiscal");
    }

    @Test
    @DisplayName(
            "Dada una factura cobrada · Cuando erp avisa que se anuló el cobro · Entonces se puede volver a pedir su corrección")
    void sinCobrosDeNuevo() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        UUID cuenta = UUID.randomUUID();
        aviso(factura, cuenta, true);
        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide)))
                .hasMessageContaining("ya tiene cobros");

        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.cuenta_de_publicidad_sin_cobros",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}".formatted(cuenta, factura));
            return null;
        });

        assertThat(comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide))
                        .estado())
                .isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "la medida de correcciones sin confirmar sale de la base: un proceso recien arrancado la informa igual")
    void medidaSinConfirmar() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));
        comoServicio(() -> correccion.resolver(nota.id(), true, quienAprueba));
        var metricas = new SimpleMeterRegistry();

        new MedidorDeCorreccionesSinConfirmar(consulta, metricas, -1).medir();

        assertThat(metricas.get("aportaya.publicidad.correcciones.sin_confirmar")
                        .gauge()
                        .value())
                .isGreaterThanOrEqualTo(1);
    }

    private List<UUID> sinConfirmar(int horas) {
        return comoServicio(() -> consulta.correccionesSinConfirmar(horas, quienAprueba));
    }

    private void notaEmitida(UUID factura, UUID cuentaPorCobrar) {
        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.nota_de_publicidad_emitida",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}"
                            .formatted(cuentaPorCobrar, factura));
            return null;
        });
    }

    private void cuentaAbierta(UUID factura, UUID cuentaPorCobrar) {
        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.cuenta_de_publicidad_abierta",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}"
                            .formatted(cuentaPorCobrar, factura));
            return null;
        });
    }

    @Test
    @DisplayName("rechaza · con la aprobacion apagada no aprueba ni toca nada, y rechazar sigue andando")
    void apagada() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());
        var apagada = new CU114CorregirFactura(
                new Datos(dsl),
                new NotaDeCreditoRepositorio(),
                new AnuncianteRepositorio(),
                new Outbox("publicidad"),
                Reloj.delSistema(),
                false);
        var nota = comoServicio(() -> apagada.solicitar(factura, MOTIVO, quienPide));

        assertThatThrownBy(() -> comoServicio(() -> apagada.resolver(nota.id(), true, quienAprueba)))
                .hasMessageContaining("apagado");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.nota_credito_publicidad WHERE id = ? AND estado = 'PENDIENTE'",
                        nota.id()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM publicidad.evento_dominio WHERE agregado_id = ?", nota.id()))
                .isZero();
        assertThat(pendientes()).as("no vuelve a facturarse nada").isEmpty();
        assertThat(comoServicio(() -> apagada.resolver(nota.id(), false, quienAprueba))
                        .estado())
                .isEqualTo("RECHAZADA");
    }

    /** Los dos avisos de erp, dos veces cada uno: la entrega es al menos una vez y sin orden entre topicos. */
    private void aviso(UUID factura, UUID cuentaPorCobrar, boolean cuentaPrimero) {
        String abierta =
                "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}".formatted(cuentaPorCobrar, factura);
        String cobro = "{\"cuentaPorCobrarId\":\"%s\"}".formatted(cuentaPorCobrar);
        String traza = UUID.randomUUID().toString();
        for (int vez = 0; vez < 2; vez++) {
            for (boolean primero : new boolean[] {cuentaPrimero, !cuentaPrimero}) {
                comoServicio(() -> {
                    cobros.procesar(
                            primero ? "aportaya.erp.cuenta_de_publicidad_abierta" : "aportaya.erp.cobro_registrado",
                            traza,
                            primero ? abierta : cobro);
                    return null;
                });
            }
        }
    }
}
