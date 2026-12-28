package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CasoDeOrigen;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 · el caso desde el que se pide un reembolso (R-BIL-58) y el aviso de su rechazo, contra el pacto. */
class CU19CasoDeOrigenTest extends BaseDeAportes {

    private static final String MOTIVO = "El pago estaba bien hecho: no corresponde devolverlo.";

    private final CU19RechazarReembolso rechazo = new CU19RechazarReembolso(
            new Datos(dsl),
            new PagoRepositorio(),
            new ObligacionRepositorio(),
            new RechazoDeReembolsoRepositorio(),
            new AuditoriaRepositorio(),
            Reloj.delSistema(),
            interesCU,
            transaccion.getTransactionManager());

    private final CasoDeOrigen.Origen reclamo = new CasoDeOrigen.Origen("RECLAMO", UUID.randomUUID());

    @AfterEach
    void limpiar() {
        reembolsoCU.conCasos(null);
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID pagoDe(UUID usuario) {
        var obligacion = fixtura.obligacion(usuario, "100.00", 10);
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacion.id(),
                                bob("100.00"),
                                bob("0.00"),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(usuario)))
                .pagoId();
    }

    private UUID pide(UUID quien, UUID pago, String clave, CasoDeOrigen.Origen origen) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(pago, bob("40.00"), "DUPLICADO", clave, origen), contextoDe(quien)))
                .reembolsoId();
    }

    private void retira(UUID quien, UUID reembolso) {
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            rechazo.rechazar(reembolso, MOTIVO, false, contextoDe(quien));
        });
    }

    private int avisos(UUID reembolso) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_rechazado' AND agregado_id = ?",
                reembolso);
    }

    @Test
    @DisplayName(
            "Dado un reembolso pedido desde un caso · Cuando se rechaza · Entonces sale un solo aviso con los campos del pacto y sin importe")
    void avisaConElPacto() throws Exception {
        UUID duena = fixtura.usuario();
        UUID reembolso = pide(duena, pagoDe(duena), "c-1", reclamo);

        retira(duena, reembolso);
        retira(duena, reembolso); // el mismo pedido otra vez

        assertThat(avisos(reembolso)).isEqualTo(1);
        var carga = new ObjectMapper()
                .readTree(dsl.fetchValue(
                                "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_rechazado' AND agregado_id = ?",
                                reembolso)
                        .toString());
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var pacto = new ObjectMapper()
                .readTree(Files.readString(p.resolve("contratos/pactos/aportes-casos-reembolso-rechazado.json")));
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
        assertThat(carga.path("origenClase").asText()).isEqualTo("RECLAMO");
        assertThat(carga.path("origenId").asText()).isEqualTo(reclamo.id().toString());
        assertThat(carga.path("retirada").asText()).isEqualTo("true");
        assertThat(carga.toString()).doesNotContain("40.00").doesNotContain(MOTIVO);
    }

    @Test
    @DisplayName(
            "Dado un reembolso pedido sin caso · Cuando se rechaza o se repite su clave con otro caso · Entonces no hay aviso y el pedido con otro caso no cuenta como reintento")
    void sinCasoYClaveReusada() {
        UUID duena = fixtura.usuario();
        UUID pago = pagoDe(duena);
        UUID sin = pide(duena, pago, "c-2", null);
        retira(duena, sin);
        assertThat(avisos(sin)).isZero();

        UUID con = pide(duena, pago, "c-3", reclamo);
        assertThat(pide(duena, pago, "c-3", reclamo)).isEqualTo(con);
        assertThatThrownBy(() -> pide(duena, pago, "c-3", null)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.reembolso WHERE origen_clase = 'RECLAMO' AND origen_id = ?",
                        reclamo.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · un caso ajeno o inexistente (AP-CU19-10), y sin respuesta de su dueño no se pide")
    void casoAjeno() {
        UUID duena = fixtura.usuario();
        var respuesta = new AtomicReference<Optional<Boolean>>(Optional.of(true));
        reembolsoCU.conCasos((origen, usuario) -> respuesta.get());
        ContextoSesion ctx = ContextoSesion.de(
                duena, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

        reembolsoCU.exigirCasoPropio(reclamo, ctx);
        respuesta.set(Optional.of(false));
        assertThatThrownBy(() -> reembolsoCU.exigirCasoPropio(reclamo, ctx))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU19-10"));
        respuesta.set(Optional.empty());
        assertThatThrownBy(() -> reembolsoCU.exigirCasoPropio(reclamo, ctx)).isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    @DisplayName("rechaza · la base tampoco admite medio caso (R-BIL-58)")
    void medioCaso() {
        UUID duena = fixtura.usuario();
        UUID pago = pagoDe(duena);
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO aportes.reembolso
                            (id, pago_id, monto, moneda, motivo, estado, solicitado_por, fecha_solicitud, origen_clase)
                        VALUES (gen_random_uuid(), ?, 1.00, 'BOB', 'DUPLICADO', 'SOLICITADO', ?, now(), 'RECLAMO')
                        """,
                        pago,
                        duena))
                .hasMessageContaining("ck_reembolso_origen_entero");
    }
}
