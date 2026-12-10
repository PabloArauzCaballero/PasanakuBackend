package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M1 · el ingreso idempotente del reclamo propio (regla 91.1.4) contra PostgreSQL real: la misma clave dos
 * veces —y ocho a la vez— deja UN reclamo y UN evento; la misma clave con otro contenido se rechaza; la clave es de
 * la persona. Datos SINTETICOS.
 */
class CU52ReclamoPropioTest extends BaseDeCumplimiento {

    private UUID usuario;
    private String punto;

    @BeforeEach
    void escenario() {
        usuario = fixtura.usuario();
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
    }

    private static ContextoSesion como(UUID u) {
        return ContextoSesion.de(u, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private EntradaReclamo reclamo(UUID u, String descripcion) {
        return new EntradaReclamo(
                u, punto, "SERVICIO", "REPUTACION", new BigDecimal("0.00"), descripcion, "APP", "BOB");
    }

    private int reclamosDe(UUID u) {
        return contar("SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE usuario_id = ?", u);
    }

    @Test
    @DisplayName("reintento: el mismo pedido dos veces devuelve el mismo reclamo (repetido) y emite un solo evento")
    void mismoPedidoDosVeces() {
        String clave = usuario + ":" + UUID.randomUUID();
        var uno = transaccion.execute(
                t -> reclamoCU.ingresar(reclamo(usuario, "Mi calificacion esta mal"), clave, como(usuario)));
        var dos = transaccion.execute(
                t -> reclamoCU.ingresar(reclamo(usuario, "Mi calificacion esta mal"), clave, como(usuario)));

        assertThat(uno.repetido()).isFalse();
        assertThat(dos.repetido()).isTrue();
        assertThat(dos.salida().reclamoId()).isEqualTo(uno.salida().reclamoId());
        assertThat(dos.salida().codigo()).isEqualTo(uno.salida().codigo());
        assertThat(reclamosDe(usuario)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.reclamo_ingresado' AND agregado_id = ?
                        """,
                        uno.salida().reclamoId()))
                .as("el reintento no emite otro evento")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho pedidos simultaneos con la misma clave dejan un solo reclamo")
    void carrera() throws Exception {
        String clave = usuario + ":" + UUID.randomUUID();
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(8);
        List<Future<UUID>> futuros = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            futuros.add(hilos.submit(() -> {
                largada.await();
                return transaccion
                        .execute(t -> reclamoCU.ingresar(reclamo(usuario, "Carrera"), clave, como(usuario)))
                        .salida()
                        .reclamoId();
            }));
        }
        largada.countDown();
        var ids = new java.util.HashSet<UUID>();
        for (var f : futuros) {
            ids.add(f.get());
        }
        hilos.shutdown();

        assertThat(ids).hasSize(1);
        assertThat(reclamosDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza la misma clave con otro contenido (AP-CU52-08) y no crea otro reclamo")
    void mismaClaveOtroContenido() {
        String clave = usuario + ":" + UUID.randomUUID();
        transaccion.execute(t -> reclamoCU.ingresar(reclamo(usuario, "Uno"), clave, como(usuario)));

        assertThatThrownBy(() ->
                        transaccion.execute(t -> reclamoCU.ingresar(reclamo(usuario, "Otro"), clave, como(usuario))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU52-08"));
        assertThat(reclamosDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento: dos personas con la misma clave de cliente son dos reclamos, la clave es de quien la manda")
    void claveDeCadaPersona() {
        UUID otra = fixtura.usuario();
        String claveDelCliente = UUID.randomUUID().toString();
        var a = transaccion.execute(
                t -> reclamoCU.ingresar(reclamo(usuario, "Igual"), usuario + ":" + claveDelCliente, como(usuario)));
        var b = transaccion.execute(
                t -> reclamoCU.ingresar(reclamo(otra, "Igual"), otra + ":" + claveDelCliente, como(otra)));

        assertThat(b.repetido()).isFalse();
        assertThat(b.salida().reclamoId()).isNotEqualTo(a.salida().reclamoId());
        assertThat(reclamosDe(usuario)).isEqualTo(1);
        assertThat(reclamosDe(otra)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un punto de reclamo apagado (AP-CU52-01) y no deja reclamo")
    void puntoApagado() {
        String apagado = "OFF-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(apagado, "WEB", false);
        var entrada = new EntradaReclamo(usuario, apagado, "SERVICIO", "REPUTACION", null, "x", "WEB");

        assertThatThrownBy(() -> transaccion.execute(t -> reclamoCU.ingresar(entrada, usuario + ":k", como(usuario))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU52-01"));
        assertThat(reclamosDe(usuario)).isZero();
    }
}
