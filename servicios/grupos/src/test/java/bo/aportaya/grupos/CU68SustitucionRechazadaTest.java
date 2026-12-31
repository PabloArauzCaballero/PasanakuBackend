package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.SustituirAdministrador.Entrada;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · R-GRP-27: la segunda persona tambien puede decir que no, y la lista de lo que espera. */
class CU68SustitucionRechazadaTest extends BaseDeSustitucion {

    @Test
    void laListaDejaDeMostrarLoAplicadoYLoQueYaNoSirve() {
        var uno = pedido();
        var dos = pedir(UUID.randomUUID(), usuarioDe(tercero), quien);
        assertThat(pendientes()).containsExactlyInAnyOrder(uno.id(), dos.id());

        aprobar(uno.id(), otra);

        assertThat(pendientes()).isEmpty();
    }

    @Test
    void laListaDiceQuienSaleYQuienEntraYSigueDondeQuedo() {
        var uno = pedido();
        var dos = pedir(UUID.randomUUID(), usuarioDe(tercero), quien);

        var desdeUno = transaccion.execute(tx -> pedidos.pendientes(uno.solicitadaEn(), uno.id(), 1000, otra));

        assertThat(desdeUno).extracting(p -> p.pedido().id()).contains(dos.id()).doesNotContain(uno.id());
        assertThat(desdeUno)
                .filteredOn(p -> p.pedido().id().equals(dos.id()))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.salienteUsuarioId()).isEqualTo(usuarioDe(saliente));
                    assertThat(p.entranteUsuarioId()).isEqualTo(usuarioDe(tercero));
                    assertThat(p.grupoNombre()).isNotBlank();
                });
    }

    @Test
    @DisplayName(
            "rechaza un pedido viejo aunque haya vuelto el administrador de antes: ni en la lista, ni al aprobarlo, ni en la base")
    void unPedidoViejoNoRevive() {
        var viejo = pedido();
        idaYVuelta();
        assertThat(administrador()).isEqualTo(saliente);

        assertThat(pendientes()).isEmpty();
        rechazaCon("AP-CU68-19", () -> aprobar(viejo.id(), otra));
        assertThatThrownBy(() -> insertarDirecto(viejo.id(), entrante, otra.usuarioId()))
                .hasStackTraceContaining("R-GRP-27");
        assertThat(administrador()).isEqualTo(saliente);

        var nuevo = pedido();
        assertThat(pendientes()).containsExactly(nuevo.id());
        aprobar(nuevo.id(), otra);
        assertThat(administrador()).isEqualTo(entrante);
    }

    private PedidoDeSustitucion rechazar(UUID pedido, ContextoSesion ctx) {
        return transaccion.execute(tx -> pedidos.rechazar(grupo, pedido, "Ya volvió a responder", ctx));
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambiar al administrador · Cuando otra persona lo rechaza con su motivo · Entonces el grupo sigue como estaba y ese pedido ya no se puede aprobar")
    void rechazado() {
        var pedido = pedido();
        rechazaCon("AP-CU68-13", () -> rechazar(pedido.id(), delPersonal(entranteUsuario)));

        rechazar(pedido.id(), otra);
        rechazar(pedido.id(), otra);

        assertThat(pendientes()).isEmpty();
        rechazaCon("AP-CU68-19", () -> aprobar(pedido.id(), otra));
        assertThat(administrador()).isEqualTo(saliente);
        assertThat(contar(
                        "SELECT count(*)::int FROM grupos.solicitud_sustitucion WHERE id=? AND rechazada_por=? AND motivo_rechazo='Ya volvió a responder'",
                        pedido.id(),
                        otra.usuarioId()))
                .isEqualTo(1);
        assertThatThrownBy(() -> insertarDirecto(pedido.id(), entrante, otra.usuarioId()))
                .hasStackTraceContaining("R-GRP-27");
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambiar al administrador · Cuando quien lo pidió lo retira, con un teléfono en los textos · Entonces deja de esperar y el teléfono no queda guardado")
    void retirado() {
        var pedido = transaccion.execute(tx -> pedidos.dejar(
                new Entrada(grupo, entranteUsuario, UUID.randomUUID(), "Llamar al 70012345"), quien));
        assertThat(pedido.motivo()).isEqualTo("Llamar al " + TextoSinDatosPersonales.TAPADO);

        rechazar(pedido.id(), quien);

        assertThat(pendientes()).doesNotContain(pedido.id());
        rechazaCon("AP-CU68-19", () -> aprobar(pedido.id(), otra));
        assertThat(sustituciones()).isZero();
    }

    @Test
    @DisplayName("rechaza decir que no a uno ya aprobado (AP-CU68-19)")
    void yaAprobado() {
        var pedido = pedido();
        aprobar(pedido.id(), otra);

        rechazaCon("AP-CU68-19", () -> rechazar(pedido.id(), otra));

        assertThat(administrador()).isEqualTo(entrante);
    }

    @Test
    @DisplayName("rechaza por R-GRP-27: lo pedido no se modifica ni se borra")
    void loPedidoNoSeToca() {
        pedido();
        for (String cambio : List.of(
                "UPDATE grupos.solicitud_sustitucion SET motivo='otro'",
                "UPDATE grupos.solicitud_sustitucion SET rechazada_por=gen_random_uuid(), rechazada_en=now()",
                "DELETE FROM grupos.solicitud_sustitucion")) {
            assertThat(rechazaLaBase(cambio)).as(cambio).contains("R-GRP-27");
        }
    }
}
