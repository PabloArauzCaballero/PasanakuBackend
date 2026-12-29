package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona.Resultado;
import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico;
import bo.aportaya.entregas.dominio.OrigenDeSalidas;
import bo.aportaya.entregas.infraestructura.PagosAPersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · el pozo de una persona sin salidas espera, igual que con una medida, y despues sale una sola vez. */
class TurnoRetenidoRepositorioTest extends BaseDeSagaAutomatica {

    private static final OffsetDateTime AYER = OffsetDateTime.now().minusDays(1);

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static Resultado aplicar(UUID evento, UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        return aplicar(evento, OrigenDeSalidas.CUMPLIMIENTO, persona, habilitadas, cuando);
    }

    private static Resultado aplicar(
            UUID evento, OrigenDeSalidas origen, UUID persona, boolean habilitadas, OffsetDateTime cuando) {
        var caso = new AplicarSalidasDePersona(new Datos(dsl), new PagosAPersonaRepositorio(), Reloj.delSistema());
        return comoServicio(() ->
                caso.aplicar(new SalidasActualizadas(evento, UUID.randomUUID(), origen, persona, habilitadas, cuando)));
    }

    private Caso fondeado() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        proveedorElegido = java.util.Optional.empty();
        automatica.recibir(aviso(c, "COMPLETO"));
        proveedorElegido = java.util.Optional.of(fixtura.proveedor());
        return c;
    }

    @Test
    @DisplayName(
            "el turno queda retenido y visible, como con una medida; al levantarse sale una sola orden por el neto")
    void retenidoYLiberado() {
        Caso conMedida = fondeado();
        medidaVigente.set(true);
        assertThat(paso(conMedida)).isEqualTo(DesembolsoAutomatico.Resultado.ESPERA_MEDIDA);
        String estado = estadoDeLaEntrega(conMedida);
        medidaVigente.set(false);

        Caso c = fondeado();
        aplicar(UUID.randomUUID(), c.usuario(), false, AYER);
        for (int vez = 0; vez < 2; vez++) {
            assertThat(paso(c)).isEqualTo(DesembolsoAutomatico.Resultado.ESPERA_MEDIDA);
        }
        assertThat(estadoDeLaEntrega(c)).isEqualTo(estado);
        assertThat(ordenes(c)).isZero();

        aplicar(UUID.randomUUID(), c.usuario(), true, AYER.plusHours(1));
        assertThat(comoServicio(() -> paso(c))).isEqualTo(DesembolsoAutomatico.Resultado.ORDENADA);
        assertThat(paso(c)).isEqualTo(DesembolsoAutomatico.Resultado.YA_ORDENADA);
        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.orden_desembolso o JOIN entregas.entrega_fondo e ON e.id = o.entrega_id
                         WHERE e.id = ? AND o.monto = e.monto_neto_a_entregar
                        """,
                        entregaDe(c)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("la orden que ya esta en el proveedor no se toca")
    void yaEnviada() {
        Caso c = fondeado();
        assertThat(paso(c)).isEqualTo(DesembolsoAutomatico.Resultado.ORDENADA);
        String antes = texto("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenDe(c));
        aplicar(UUID.randomUUID(), c.usuario(), false, AYER);
        assertThat(paso(c))
                .isIn(DesembolsoAutomatico.Resultado.YA_ORDENADA, DesembolsoAutomatico.Resultado.ESPERA_MEDIDA);
        assertThat(texto("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenDe(c)))
                .isEqualTo(antes);
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "aunque se levante la espera entre mirar y emitir, la emision lo vuelve a comprobar, con el texto de una medida")
    void alEmitir() {
        Caso c = fondeado();
        var mensajes = new java.util.ArrayList<String>();
        for (boolean porMedida : new boolean[] {true, false}) {
            aplicar(UUID.randomUUID(), c.usuario(), porMedida, porMedida ? AYER : AYER.plusHours(1));
            comoServicioAutorizada(c);
            var entrada = new EntradaOrden(
                    entregaDe(c),
                    proveedorElegido.orElseThrow(),
                    uuid("SELECT id FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ?", c.usuario()),
                    "prueba",
                    "desembolso-auto-" + c.e().periodoId(),
                    porMedida,
                    null);
            var error = catchThrowableOfType(
                    ErrorDeNegocio.class,
                    () -> desembolsoCU.emitirPorSistema(
                            entrada,
                            bo.aportaya.plataforma.dominio.ContextoSesion.deSistema(
                                    UUID.randomUUID(),
                                    new bo.aportaya.plataforma.dominio.Traza(
                                            UUID.randomUUID().toString()))));
            mensajes.add(error.codigo().valor() + " " + error.getMessage());
        }
        assertThat(mensajes.get(0)).startsWith("AP-CU28-08").isEqualTo(mensajes.get(1));
        assertThat(ordenes(c)).isZero();
    }

    private void comoServicioAutorizada(Caso c) {
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = 'AUTORIZADA' WHERE id = ?", entregaDe(c));
    }

    @Test
    @DisplayName("evento duplicado se aplica una vez, y uno anterior que llega tarde no pisa al nuevo")
    void duplicadoYCruzado() {
        UUID persona = conTurno().usuario();
        UUID evento = UUID.randomUUID();
        assertThat(aplicar(evento, persona, false, AYER)).isEqualTo(Resultado.APLICADO);
        assertThat(aplicar(evento, persona, false, AYER)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aplicar(UUID.randomUUID(), persona, true, AYER.minusHours(1)))
                .isEqualTo(Resultado.ANTERIOR);
        assertThat(comoServicio(() -> PagosAPersonaRepositorio.habilitados(dsl, persona)))
                .isFalse();
    }

    @Test
    @DisplayName("con dos origenes se paga recien cuando ninguno lo impide, y cada uno cuenta con su reloj")
    void dosOrigenes() {
        UUID persona = conTurno().usuario();
        aplicar(UUID.randomUUID(), persona, false, AYER);
        assertThat(aplicar(UUID.randomUUID(), OrigenDeSalidas.IDENTIDAD, persona, false, AYER.minusHours(5)))
                .as("mas vieja que la del otro, pero es la primera suya")
                .isEqualTo(Resultado.APLICADO);
        aplicar(UUID.randomUUID(), persona, true, AYER.plusHours(1));
        assertThat(comoServicio(() -> PagosAPersonaRepositorio.habilitados(dsl, persona)))
                .isFalse();
        aplicar(UUID.randomUUID(), OrigenDeSalidas.IDENTIDAD, persona, true, AYER.minusHours(4));
        assertThat(comoServicio(() -> PagosAPersonaRepositorio.habilitados(dsl, persona)))
                .isTrue();
    }

    @Test
    @DisplayName("reserva: con la sesion de la persona o de quien opera, la fila no se ve")
    void nadieLaVe() {
        UUID persona = conTurno().usuario();
        aplicar(UUID.randomUUID(), persona, false, AYER);
        for (String rol : java.util.List.of("PARTICIPANTE", "BACKOFFICE")) {
            var sesion = bo.aportaya.plataforma.dominio.ContextoSesion.de(
                    persona,
                    rol,
                    new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
            int visibles = comoServicio(() -> new Datos(dsl)
                    .conContexto(sesion, d -> d.fetchOne("SELECT count(*)::int FROM entregas.pagos_a_persona")
                            .get(0, Integer.class)));
            assertThat(visibles).as(rol).isZero();
        }
    }
}
