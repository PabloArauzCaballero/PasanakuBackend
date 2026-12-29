package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4b · las dos firmas del equipo, contra PostgreSQL real y con el rol {@code svc_identidad}. Los dobles estan en {@link BaseDeRecuperacionAsistida}. */
class CU09FirmasDeRecuperacionTest extends BaseDeRecuperacionAsistida {

    @Test
    @DisplayName(
            "Dada la persona del equipo que verificó la identidad · Cuando intenta aprobar el mismo pedido · Entonces se rechaza con VERIFICO_Y_APRUEBA_LA_MISMA_PERSONA · Y la base también lo rechaza")
    void dosPersonas() {
        Pedido p = enRevision(persona());
        verificar(p.id(), ana);
        rechaza("AP-CU09-17", () -> aprobar(p.id(), ana));
        assertThatThrownBy(() -> siembra.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'APROBADA', aprobada_por = verificada_por,
                        aprobada_en = now(), motivo_aprobacion = 'x', espera_hasta = now() + interval '1 day' WHERE id = ?
                        """,
                        p.id()))
                .hasMessageContaining("ck_recuperacion_asistida_dos_personas");
    }

    @Test
    @DisplayName(
            "rechaza · la escritura de la aprobacion no toma a quien verifico: cero filas, sin apoyarse en el servicio")
    void laEscrituraExigeOtraPersona() {
        Pedido p = enRevision(persona());
        verificar(p.id(), ana);

        assertThat(escribirAprobacion(p.id(), ana)).isFalse();
        assertThat(escribirAprobacion(p.id(), beto)).isTrue();
    }

    /** La escritura sola, con el mismo contexto con que la llama el servicio. */
    private boolean escribirAprobacion(UUID pedido, UUID quien) {
        var firmas = new bo.aportaya.identidad.infraestructura.FirmasDeRecuperacionRepositorio();
        var ahora = java.time.OffsetDateTime.now();
        return servicio.execute(t -> new bo.aportaya.plataforma.datos.Datos(dsl)
                .conContexto(
                        operador(quien),
                        d -> bo.aportaya.plataforma.datos.Datos.comoSistema(
                                d, () -> firmas.aprobar(d, pedido, quien, "x", false, ahora, ahora.plusDays(1)))));
    }

    @Test
    @DisplayName("rechaza R-SEG-30 · la duena no decide la suya, ni en el servicio ni en la base")
    void niLaDuena() {
        Persona duenia = persona();
        Pedido p = enRevision(duenia);
        rechaza("AP-CU09-09", () -> verificar(p.id(), duenia.id()));
        verificar(p.id(), ana);
        rechaza("AP-CU09-09", () -> aprobar(p.id(), duenia.id()));
        assertThatThrownBy(() -> siembra.execute(
                        "UPDATE identidad.recuperacion_asistida SET verificada_por = usuario_id WHERE id = ?", p.id()))
                .hasMessageContaining("ck_recuperacion_asistida_dos_personas");
    }

    @Test
    @DisplayName("rechaza · la base no deja aprobar sin verificar ni emitir antes de que termine la espera")
    void laBaseExigeElOrden() {
        Pedido p = enRevision(persona());
        rechaza("AP-CU09-12", () -> aprobar(p.id(), beto));
        assertThatThrownBy(() -> siembra.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'APROBADA', aprobada_por = ?, aprobada_en = now(),
                        motivo_aprobacion = 'x', espera_hasta = now() + interval '1 day' WHERE id = ?
                        """,
                        beto,
                        p.id()))
                .hasMessageContaining("ck_recuperacion_asistida_firmas_completas");
    }

    @Test
    @DisplayName("rechaza · un correo nuevo que ya es de otra cuenta no se verifica")
    void correoDeOtraCuenta() {
        Persona otra = persona();
        Pedido p = enRevision(persona().telefono(), otra.correo());
        rechaza("AP-CU09-18", () -> verificar(p.id(), ana));
    }

    @Test
    @DisplayName("concurrencia: dos personas aprueban a la vez el mismo pedido y queda UNA aprobacion con un aviso")
    void dosAprobacionesALaVez() throws Exception {
        Persona duenia = persona();
        Pedido p = enRevision(duenia);
        verificar(p.id(), ana);
        UUID carla = persona().id();
        var largada = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var r = hilos.invokeAll(List.of(beto, carla).stream()
                    .map(quien -> (Callable<Boolean>) () -> {
                        largada.await();
                        try {
                            aprobar(p.id(), quien);
                            return true;
                        } catch (ErrorDeNegocio perdio) {
                            return false;
                        }
                    })
                    .toList());
            assertThat(r.get(0).get() ^ r.get(1).get()).isTrue();
        }
        assertThat(avisosDeEspera(duenia.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento · repetir la verificacion o la aprobacion propia responde lo mismo, sin otro aviso")
    void repetirLaFirma() {
        Persona duenia = persona();
        Pedido p = aprobado(duenia);
        var otraVez = aprobar(p.id(), beto);
        assertThat(otraVez.getEstado()).isEqualTo(RecuperacionAsistida.EstadoEnum.APROBADA);
        assertThat(avisosDeEspera(duenia.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · el rechazo cierra el pedido y las fotos son solo las de ese pedido; lo ajeno no se encuentra")
    void rechazarYVerFotos() {
        Pedido p = enRevision(persona());
        when(almacen.leer(any()))
                .thenReturn(new bo.aportaya.plataforma.archivos.ContenidoAlmacenado(
                        new ByteArrayInputStream(new byte[3]), 3, "image/jpeg"));
        var foto = servicio.execute(t -> equipo.foto(p.id(), "SELFIE", operador(ana), "127.0.0.1"));
        assertThat(foto.bytes()).isEqualTo(3);
        rechaza(
                "AP-CU09-11",
                () -> servicio.execute(t -> equipo.foto(UUID.randomUUID(), "SELFIE", operador(ana), "127.0.0.1")));
        rechaza(
                "AP-CU09-11",
                () -> servicio.execute(t -> equipo.rechazar(UUID.randomUUID(), "No es la persona", operador(ana))));

        var cerrado = servicio.execute(t -> equipo.rechazar(p.id(), "No es la persona", operador(ana)));
        assertThat(cerrado.getEstado()).isEqualTo(RecuperacionAsistida.EstadoEnum.RECHAZADA);
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).estado()).isEqualTo("RECHAZADA");
        rechaza("AP-CU09-12", () -> verificar(p.id(), beto));
    }
}
