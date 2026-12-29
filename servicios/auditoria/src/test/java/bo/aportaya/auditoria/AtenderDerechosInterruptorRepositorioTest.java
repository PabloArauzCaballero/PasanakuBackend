package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos;
import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.infraestructura.AnonimizacionRepositorio;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.PoliticaRetencionRepositorio;
import bo.aportaya.auditoria.infraestructura.SolicitudDatosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-07 · la segunda firma apagada, un borrado repetido y el rastro de quien descarta o carga por otro. */
class AtenderDerechosInterruptorRepositorioTest extends BaseDeDerechos {

    private static final LocalDate AYER = LocalDate.now().minusDays(1);

    private AtenderDerechosDeDatos apagado() {
        return new AtenderDerechosDeDatos(
                new Datos(dsl),
                new SolicitudDatosRepositorio(),
                new PoliticaRetencionRepositorio(),
                new AnonimizacionRepositorio(),
                new BitacoraRepositorio(),
                new Outbox("auditoria"),
                Reloj.delSistema(),
                false);
    }

    private List<String> rastro(UUID solicitudId) {
        return dslFixtura
                .fetch(
                        "SELECT accion || ' ' || actor_usuario_id FROM comun.bitacora_evento WHERE entidad_id = ?",
                        solicitudId)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("rechaza confirmar un borrado con el interruptor apagado y no toca nada (AP-CU07-08)")
    void apagadoNoAprueba() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        var servicio = apagado();
        assertThat(codigoDe(() -> hacer(() -> servicio.confirmarBorrado(s.id(), otra))))
                .isEqualTo("AP-CU07-08");
        assertThat(plan(s.id())).isEqualTo("[]");
        var como = hacer(() -> servicio.abrir(s.id(), otra, "127.0.0.1"));
        assertThat(como.solicitud().borradoConfirmado()).isFalse();
        assertThat(como.borradoHabilitado()).isFalse();
        hacer(() -> servicio.descartarBorrado(s.id(), otra));
        assertThat(hacer(() -> servicio.responder(
                                s.id(), RespuestaFija.CUENTA_CON_PENDIENTES, java.util.Optional.empty(), otra))
                        .estado())
                .isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName("el interruptor nace apagado")
    void naceApagado() throws Exception {
        assertThat(Files.readString(Path.of("src/main/resources/application.yml")))
                .contains("borrado-habilitado: ${BORRADO_DE_DATOS_HABILITADO:false}");
    }

    @Test
    @DisplayName("rechaza un segundo borrado de la misma persona con el error del contrato (AP-CU07-09)")
    void borradoRepetido() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        dslFixtura.execute(
                """
                INSERT INTO auditoria.proceso_anonimizacion
                    (id, usuario_id, estrategia, entidades_afectadas, datos_retenidos_por_ley, estado)
                VALUES (?, ?, 'SEUDONIMIZACION', '[]', '[]', 'PLANIFICADO')
                """,
                UUID.randomUUID(),
                persona.usuarioId());
        assertThat(codigoDe(() -> confirmar(s.id(), otra))).isEqualTo("AP-CU07-09");
        assertThat(hacer(() -> atenderCU.abrir(s.id(), otra, "127.0.0.1"))
                        .solicitud()
                        .borradoConfirmado())
                .isFalse();
    }

    @Test
    @DisplayName("descartar una propuesta deja en la bitacora quien la descarto")
    void rastroDelDescarte() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        hacer(() -> atenderCU.descartarBorrado(s.id(), otra));
        assertThat(rastro(s.id())).containsExactly("ANULACION " + otra.usuarioId());
    }

    @Test
    @DisplayName("un pedido cargado por otra persona deja quien lo cargo; el propio no")
    void rastroDeLaCarga() {
        var propio = pedir("ACCESO");
        assertThat(rastro(propio.id())).isEmpty();
        var ajeno = hacer(() -> derechosCU.ejecutar(
                new bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos.EntradaDerechos(
                        persona.usuarioId(), "OPOSICION", "Pedido recibido por otro canal", java.util.Optional.empty()),
                UUID.randomUUID(),
                una));
        assertThat(rastro(ajeno.id())).containsExactly("CREACION " + una.usuarioId());
    }
}
