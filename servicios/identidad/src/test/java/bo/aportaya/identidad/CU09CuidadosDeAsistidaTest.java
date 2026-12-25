package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4b · lo que impide abusar del pedido sin sesion, y lo que pasa con las fotos y el autenticador. */
class CU09CuidadosDeAsistidaTest extends BaseDeRecuperacionAsistida {

    @Test
    @DisplayName("rechaza · mas subidas que el tope del pedido no llegan al almacen, y la reemplazada se da de baja")
    void topeDeSubidas() {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        for (int i = 0; i < 5; i++) {
            ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen());
        }
        for (int i = 0; i < 3; i++) {
            rechaza("AP-CU09-15", () -> ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen()));
        }
        verify(almacen, times(5)).guardar(any(), any(), any());
        verify(almacen, times(4)).marcarDeBaja(any(), any());
    }

    @Test
    @DisplayName("concurrencia: veinte subidas a la vez guardan solo las del tope")
    void subidasALaVez() throws Exception {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        var largada = new CyclicBarrier(20);
        Callable<Boolean> subir = () -> {
            largada.await();
            try {
                ayuda.subirFoto(p.id(), p.credencial(), "ANVERSO", foto(), origen());
                return true;
            } catch (ErrorDeNegocio tope) {
                return false;
            }
        };
        try (var hilos = Executors.newFixedThreadPool(20)) {
            var r = hilos.invokeAll(java.util.Collections.nCopies(20, subir));
            int entraron = 0;
            for (var f : r) entraron += f.get() ? 1 : 0;
            assertThat(entraron).isEqualTo(5);
        }
        verify(almacen, times(5)).guardar(any(), any(), any());
    }

    @Test
    @DisplayName("concurrencia: la duena frena mientras se pide el codigo, y ninguna de las dos cae por el cruce")
    void frenarMientrasPideElCodigo() throws Exception {
        for (int vuelta = 0; vuelta < 8; vuelta++) {
            Persona duenia = persona();
            Pedido p = aprobado(duenia);
            avanzar(ESPERA);
            var largada = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                var freno1 = hilos.submit(() -> {
                    largada.await();
                    return frenar(duenia);
                });
                var codigo = hilos.submit(() -> {
                    largada.await();
                    try {
                        return ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
                    } catch (ErrorDeNegocio frenada) {
                        return null;
                    }
                });
                assertThat(freno1.get()).isEqualTo(1);
                var emitido = codigo.get();
                if (emitido != null) {
                    assertThat(confirmar(emitido.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                                    .exito())
                            .as("aunque haya salido, ya no sirve")
                            .isFalse();
                }
            }
        }
    }

    @Test
    @DisplayName(
            "rechaza · las fotos de un pedido terminado se conservan noventa dias y despues se dan de baja, una vez")
    void conservacionDeFotos() {
        Pedido p = enRevision(persona());
        servicio.execute(t -> equipo.rechazar(p.id(), "No es la misma persona", operador(ana)));
        avanzar(Duration.ofDays(89));
        vencer();
        assertThat(deBaja(p.id())).isFalse();
        avanzar(Duration.ofDays(2));
        vencer();
        assertThat(deBaja(p.id())).isTrue();
        org.mockito.Mockito.clearInvocations(almacen);
        vencer();
        verify(almacen, org.mockito.Mockito.never()).marcarDeBaja(any(), any());
    }

    @Test
    @DisplayName("cuadre: quien declaro que perdio el autenticador recupera sin el; quien no lo dijo, lo conserva")
    void autenticadorPerdido() {
        for (boolean perdido : new boolean[] {true, false}) {
            Persona duenia = persona();
            fixtura.factor(duenia.id(), "TOTP", true, true);
            perdioAutenticador = perdido;
            Pedido p = enRevision(duenia);
            assertThat(verificar(p.id(), ana).getPerdioAutenticador())
                    .as("quien firma lo ve")
                    .isEqualTo(perdido);
            aprobar(p.id(), beto);
            avanzar(ESPERA);
            var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
            assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                            .exito())
                    .isTrue();
            assertThat(cuantos(
                            "SELECT count(*) FROM identidad.factor_mfa WHERE usuario_id = ? AND activo", duenia.id()))
                    .isEqualTo(perdido ? 0 : 1);
            assertThat(correo.reemplazados).contains(duenia.correo());
        }
    }

    @Test
    @DisplayName("rechaza · quien firma ve que la duena ya freno uno y que hay otro pedido vivo")
    void loQueVeQuienFirma() {
        Persona duenia = persona();
        aprobado(duenia);
        frenar(duenia);
        Pedido segundo = enRevision(duenia);
        enRevision(duenia);
        var visto = verificar(segundo.id(), ana);
        assertThat(visto.getVecesFrenada()).isEqualTo(1);
        assertThat(visto.getOtrosPedidosVivos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · muchos pedidos desde una misma direccion dejan de mandar correos, con la misma respuesta")
    void topePorOrigen() {
        String ip = "2001:db8::"
                + Integer.toHexString(
                        java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 65535));
        var desde = new bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta.Origen(
                ip, "prueba", new Traza(UUID.randomUUID().toString()));
        dsl.execute(
                """
                INSERT INTO identidad.recuperacion_asistida (id, estado, correo_nuevo, hash_codigo, codigo_expira_en,
                codigo_intentos, fotos_subidas, perdio_autenticador, solicitada_en, ip_origen)
                SELECT gen_random_uuid(), 'CORREO_POR_CONFIRMAR', 'x' || n || '@ejemplo.test', 'h', now(), 0, 0, false,
                       ?::timestamptz, ?::inet FROM generate_series(1, 1000) n
                """,
                ahora(),
                ip);
        int antes = correo.enviados.size();
        var r = ayuda.solicitar(
                new CU09RecuperarConAyuda.Solicitud(
                        UUID.randomUUID(),
                        TelefonosDePrueba.unico(),
                        "otro-" + UUID.randomUUID() + "@ejemplo.test",
                        false),
                desde);
        assertThat(r.vigenciaSegundos()).isEqualTo(900);
        assertThat(correo.enviados).hasSize(antes);
    }

    private void vencer() {
        servicio.execute(t -> freno.vencer(new Traza(UUID.randomUUID().toString())));
    }

    private static boolean deBaja(UUID id) {
        return dsl.fetchValue("SELECT fotos_de_baja_en FROM identidad.recuperacion_asistida WHERE id = ?", id) != null;
    }
}
