package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-12 (EJEC10) · CU-28 y CU-22 con el ROL REAL del servicio ({@code SET LOCAL ROLE svc_entregas}), no como el
 * superusuario de las demas pruebas: R1 (quien autorizo no emite), R2 (el saldo retenido lo decide el servidor),
 * B2/B4 (la segunda orden viva sale con su codigo del contrato y en castellano legible) y B3 (cada transicion deja su
 * fila de historial).
 *
 * <p>Doble declarado (regla 65): solo {@code aportes}, que afirma el recaudo ({@link DoblesDelPozo.Aportes}). Base,
 * permisos, triggers e indices son los reales.
 */
class CU28SeparacionYRetencionTest extends BaseDeEntregas {

    private static final String NOMBRE = "Ana Lucia Mamani";
    private static final String DOCUMENTO = "7123456";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Lo que pide la prueba, en la transaccion del servicio y con su rol. */
    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion operador(UUID id) {
        return ContextoSesion.de(id, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private record Caso(
            UUID entregaId, UUID cuentaId, UUID proveedorId, ContextoSesion fondeador, ContextoSesion autorizador) {}

    /** Cuenta verificada y fuera de enfriamiento, pozo fondeado por un operador y autorizado por otro. */
    private Caso autorizada(String pozoConfirmado) {
        UUID beneficiario = fixtura.usuario();
        var escenario = fixtura.escenario(beneficiario);
        UUID cuenta = cuentaVerificada(beneficiario);
        ContextoSesion fondeador = operador(fixtura.usuario());
        UUID entregaId = fondear(escenario, pozoConfirmado, fondeador);
        ContextoSesion autorizador = operador(fixtura.usuario());
        comoServicio(() -> entregaCU.autorizar(entregaId, null, autorizador));
        return new Caso(entregaId, cuenta, fixtura.proveedor(), fondeador, autorizador);
    }

    private UUID cuentaVerificada(UUID beneficiario) {
        ContextoSesion ctx = operador(beneficiario);
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro("AHORRO", "Banco", "4011122233", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                ctx));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        // El plazo GUARDADO se respeta; esperar 24 h en una prueba no prueba nada.
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
        return cuenta.cuentaId();
    }

    private UUID fondear(FixturaDeEntregas.Escenario e, String confirmado, ContextoSesion fondeador) {
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de(confirmado, Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        return comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        fondeador))
                .entregaId();
    }

    /**
     * Desde EJEC10 el caso de uso ya no recibe {@code saldoRetenido}: lo decide el servidor. El parametro queda para
     * que cada prueba diga que afirmaba el cliente; el controlador lo acepta y lo ignora (ver la prueba web).
     */
    private SalidaOrden emitir(Caso c, String clave, boolean saldoRetenidoDelCliente, ContextoSesion quien) {
        return comoServicio(() -> desembolsoCU.emitir(
                new EntradaOrden(
                        c.entregaId(), c.proveedorId(), c.cuentaId(), "Entrega del turno 1", clave, false, null),
                quien));
    }

    private int ordenesDe(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    @Test
    @DisplayName("rls · R1 · INVALIDO · quien autorizo la entrega no emite su orden: AP-CU22-04 y ninguna orden")
    void quienAutorizoNoEmite() {
        Caso c = autorizada("6000.00");

        assertThatThrownBy(() -> emitir(c, "r1-misma-persona", true, c.autorizador()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-04"));
        assertThat(ordenesDe(c.entregaId())).isZero();
    }

    @Test
    @DisplayName("rls · R1 · CORRECTO · otra persona emite la orden y queda como quien la ejecuto")
    void otraPersonaEmite() {
        Caso c = autorizada("6000.00");
        ContextoSesion tesoreria = operador(fixtura.usuario());

        SalidaOrden orden = emitir(c, "r1-otra-persona", true, tesoreria);

        assertThat(orden.esNueva()).isTrue();
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT ejecutada_por FROM entregas.entrega_fondo WHERE id = ?", c.entregaId()))
                .isEqualTo(tesoreria.usuarioId());
    }

    @Test
    @DisplayName(
            "rls · R1 · LIMITE · la base respalda la regla: ejecutada_por = autorizada_por viola ck_entrega_segregacion")
    void laBaseRespaldaLaSegregacion() {
        Caso c = autorizada("6000.00");

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE entregas.entrega_fondo SET ejecutada_por = autorizada_por WHERE id = ?",
                        c.entregaId())))
                .hasMessageContaining("ck_entrega_segregacion");
    }

    @Test
    @DisplayName(
            "rls · R2 · INVALIDO · entrega sin pozo fondeado: aunque el cliente diga saldoRetenido=true, AP-CU28-04")
    void sinFondeoNoHayRetencionAunqueElClienteLoDiga() {
        // Una entrega del camino anterior (liquidada con importes del pedido, retirado en F1.L2.M09): AUTORIZADA,
        // sin fondeo del pozo. Nada en el servidor afirma que su plata este reservada.
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        UUID cuenta = cuentaVerificada(beneficiario);
        UUID entregaId = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.entrega_fondo
                    (id, grupo_id, periodo_id, turno_id, cupo_id, beneficiario_participante_id, monto_bolsa_bruto,
                     total_deducciones, monto_neto_a_entregar, monto_efectivamente_entregado, moneda, estado,
                     metodo_desembolso, fecha_programada, version)
                VALUES (?, ?, ?, ?, ?, ?, 6000.00, 0, 6000.00, 0, 'BOB', 'PROGRAMADA', 'TRANSFERENCIA_BANCARIA',
                        current_date, 0)
                """,
                entregaId,
                e.grupoId(),
                e.periodoId(),
                e.turnoId(),
                e.cupoId(),
                e.participanteId());
        ContextoSesion autorizador = operador(fixtura.usuario());
        comoServicio(() -> entregaCU.autorizar(entregaId, null, autorizador));
        Caso c = new Caso(entregaId, cuenta, fixtura.proveedor(), null, autorizador);

        assertThatThrownBy(() -> emitir(c, "r2-sin-fondeo", true, operador(fixtura.usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        ex -> assertThat(ex.codigo().valor()).isEqualTo("AP-CU28-04"));
        assertThat(ordenesDe(entregaId)).isZero();
    }

    @Test
    @DisplayName("rls · R2 · CORRECTO · pozo fondeado: la orden sale aunque el cliente mande saldoRetenido=false")
    void elFondeoEsLaRetencion() {
        Caso c = autorizada("6000.00");

        SalidaOrden orden = emitir(c, "r2-fondeado", false, operador(fixtura.usuario()));

        assertThat(orden.esNueva()).isTrue();
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · B2/B4 · INVALIDO · segunda orden viva con otra clave: AP-CU28-09, mensaje legible, una sola orden")
    void segundaOrdenVivaSaleConSuCodigo() {
        Caso c = autorizada("6000.00");
        ContextoSesion tesoreria = operador(fixtura.usuario());
        emitir(c, "b2-primera", true, tesoreria);

        assertThatThrownBy(() -> emitir(c, "b2-segunda", true, tesoreria))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, ex -> {
                    assertThat(ex.codigo().valor()).isEqualTo("AP-CU28-09");
                    assertThat(ex.getMessage()).contains("única").doesNotContain("Ã");
                });
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · B2 · LIMITE · reintento con la MISMA clave: misma orden, esNueva=false, una sola fila")
    void reintentoIdempotente() {
        Caso c = autorizada("6000.00");
        ContextoSesion tesoreria = operador(fixtura.usuario());
        SalidaOrden primera = emitir(c, "b2-misma-clave", true, tesoreria);

        SalidaOrden segunda = emitir(c, "b2-misma-clave", true, tesoreria);

        assertThat(segunda.ordenId()).isEqualTo(primera.ordenId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · B3 · CORRECTO · fondear con faltante, completar y autorizar deja tres filas de historial con su autor")
    void cadaTransicionDejaSuFila() {
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        ContextoSesion fondeador = operador(fixtura.usuario());
        UUID entregaId = fondear(e, "5000.00", fondeador); // nace BLOQUEADA_POR_FONDO_INCOMPLETO
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        comoServicio(() -> pozoCU.refondear(
                entregaId, UUID.randomUUID().toString(), fondeador)); // R4-17: el refondeo explicito la destraba
        ContextoSesion autorizador = operador(fixtura.usuario());
        comoServicio(() -> entregaCU.autorizar(entregaId, null, autorizador));

        var filas = dslFixtura.fetch(
                """
                SELECT estado_anterior, estado_nuevo, ejecutado_por FROM entregas.historial_estado_entrega
                WHERE entrega_id = ? ORDER BY fecha_hora, estado_nuevo""",
                entregaId);
        assertThat(filas).hasSize(3);
        assertThat(filas.get(0).get("estado_anterior", String.class)).isEqualTo("PROGRAMADA");
        assertThat(filas.get(0).get("estado_nuevo", String.class)).isEqualTo("BLOQUEADA_POR_FONDO_INCOMPLETO");
        assertThat(filas.get(1).get("estado_nuevo", String.class)).isEqualTo("PROGRAMADA");
        assertThat(filas.get(2).get("estado_anterior", String.class)).isEqualTo("PROGRAMADA");
        assertThat(filas.get(2).get("estado_nuevo", String.class)).isEqualTo("AUTORIZADA");
        assertThat(filas.get(2).get("ejecutado_por", UUID.class)).isEqualTo(autorizador.usuarioId());
        assertThat(dslFixtura.fetchValue(
                        "SELECT fondeada_por FROM entregas.fondeo_entrega WHERE entrega_id = ?", entregaId))
                .isEqualTo(fondeador.usuarioId());
    }

    @Test
    @DisplayName("rls · B3 · INVALIDO · el historial es append-only para svc_entregas: UPDATE y DELETE rechazados")
    void historialInmutable() {
        Caso c = autorizada("6000.00");

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE entregas.historial_estado_entrega SET motivo = 'otro' WHERE entrega_id = ?",
                        c.entregaId())))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "DELETE FROM entregas.historial_estado_entrega WHERE entrega_id = ?", c.entregaId())))
                .hasMessageContaining("permission denied");
    }
}
