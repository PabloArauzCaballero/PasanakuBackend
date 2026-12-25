package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada.Pedido;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4 · pedir el codigo: la respuesta es una sola, y el cupo de la duena no lo gasta otro. */
class CU09ClaveOlvidadaPedidoTest extends BaseDeClaveOlvidada {

    private static final CU09PedirClaveOlvidada.Recibido LO_MISMO_PARA_TODOS =
            new CU09PedirClaveOlvidada.Recibido(900, 120);

    @Test
    @DisplayName(
            "Dada una persona con su correo confirmado que olvidó la clave · Cuando pide el código con su celular · Entonces le llega un código de ocho dígitos a ese correo · Y en la base solo queda su hash")
    void mandaElCodigoAlCorreoConfirmado() {
        Persona ana = persona();

        UUID pedido = pedirCodigo(ana.telefono(), "telefono-nuevo");

        assertThat(correo.enviados).hasSize(1);
        assertThat(correo.ultimo().destino()).isEqualTo(ana.correo());
        assertThat(correo.ultimo().codigo()).matches("\\d{8}");
        assertThat(correo.ultimo().vigencia()).isEqualTo(Duration.ofMinutes(15));
        assertThat(estadoDelPedido(pedido)).isEqualTo("ENVIADO");
        var fila = dsl.fetchSingle("SELECT * FROM identidad.token_verificacion WHERE id = ?", pedido);
        assertThat(fila.toString()).doesNotContain(correo.ultimo().codigo()).doesNotContain(ana.correo());
    }

    @Test
    @DisplayName(
            "Dada una persona que se acuerda de su correo y no de su celular · Cuando pide el código con el correo, sin importar mayúsculas · Entonces le llega igual")
    void porCorreo() {
        Persona ana = persona();
        pedirCodigo(ana.correo().toUpperCase(java.util.Locale.ROOT), "x");
        assertThat(correo.enviados).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un celular o un correo sin cuenta, sin correo confirmado, de personal interno, dado de baja o con otro freno · Cuando alguien pide el código · Entonces la respuesta es la misma que para una cuenta que sí puede · Y no sale ningún correo")
    void laRespuestaNoDiceNada() {
        Persona sinConfirmar = persona();
        dsl.execute("DELETE FROM identidad.token_verificacion WHERE usuario_id = ?", sinConfirmar.id());
        Persona interna = persona();
        fixtura.asignarRol(
                interna.id(),
                fixtura.rolGlobal("CO" + UUID.randomUUID().toString().substring(0, 8)));
        Persona exInterna = persona();
        dsl.execute(
                """
                INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo, debe_cambiar_contrasena)
                VALUES (gen_random_uuid(), ?, 'Sistemas', 'Analista', false)
                """,
                exInterna.id());
        Persona deBaja = persona();
        dsl.execute("UPDATE identidad.usuario SET estado = 'BAJA_VOLUNTARIA' WHERE id = ?", deBaja.id());
        Persona conFraude = persona();
        dsl.execute(
                """
                INSERT INTO identidad.bloqueo_cuenta (id, usuario_id, motivo, bloqueada_en)
                VALUES (gen_random_uuid(), ?, 'FRAUDE', now())
                """,
                conFraude.id());

        for (String quien : new String[] {
            TelefonosDePrueba.unico(),
            "nadie@ejemplo.test",
            sinConfirmar.telefono(),
            interna.telefono(),
            exInterna.correo(),
            deBaja.telefono(),
            conFraude.telefono()
        }) {
            assertThat(pedir.solicitar(new Pedido(UUID.randomUUID(), quien, "x"), origen()))
                    .isEqualTo(LO_MISMO_PARA_TODOS);
        }
        assertThat(correo.enviados).isEmpty();
    }

    @Test
    @DisplayName("reintento · repetir el mismo pedido no manda otro codigo ni cambia el que hay")
    void elReintentoEsElMismoPedido() {
        Persona ana = persona();
        UUID pedido = UUID.randomUUID();
        var primero = pedir.solicitar(new Pedido(pedido, ana.telefono(), "x"), origen());
        avanzar(Duration.ofMinutes(5));
        var segundo = pedir.solicitar(new Pedido(pedido, ana.telefono(), "x"), origen());

        assertThat(segundo).isEqualTo(primero);
        assertThat(correo.enviados).hasSize(1);
        assertThat(confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA).exito())
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · el pedido de una persona no se puede reusar para otra")
    void unPedidoEsDeUnaPersona() {
        Persona ana = persona();
        Persona beto = persona();
        UUID pedido = UUID.randomUUID();
        pedir.solicitar(new Pedido(pedido, ana.telefono(), "x"), origen());
        pedir.solicitar(new Pedido(pedido, beto.telefono(), "x"), origen());

        assertThat(correo.enviados).hasSize(1);
        assertThat(correo.ultimo().destino()).isEqualTo(ana.correo());
    }

    @Test
    @DisplayName("rechaza · pasada la espera de 120 s, los 3 por hora o los 5 por dia responde igual y no manda")
    void elCupo() {
        Persona ana = persona();
        pedirCodigo(ana.telefono(), "x");
        avanzar(Duration.ofSeconds(119));
        pedirCodigo(ana.telefono(), "x");
        assertThat(correo.enviados).hasSize(1);
        avanzar(Duration.ofSeconds(1));
        pedirCodigo(ana.telefono(), "x");
        assertThat(correo.enviados).hasSize(2);
        avanzar(Duration.ofMinutes(3));
        pedirCodigo(ana.telefono(), "x");
        avanzar(Duration.ofMinutes(3));
        pedirCodigo(ana.telefono(), "x");
        assertThat(correo.enviados).as("tres en la hora").hasSize(3);
        avanzar(Duration.ofHours(1));
        pedirCodigo(ana.telefono(), "x");
        avanzar(Duration.ofHours(1));
        pedirCodigo(ana.telefono(), "x");
        avanzar(Duration.ofHours(1));
        assertThat(pedir.solicitar(new Pedido(UUID.randomUUID(), ana.telefono(), "x"), origen()))
                .isEqualTo(LO_MISMO_PARA_TODOS);
        assertThat(correo.enviados).as("cinco en el dia").hasSize(5);
        avanzar(Duration.ofDays(1));
        pedirCodigo(ana.telefono(), "x");
        assertThat(correo.enviados).as("al otro dia vuelve").hasSize(6);
    }

    @Test
    @DisplayName(
            "Dada una persona para la que otros agotaron el cupo de pedidos · Cuando presenta el código que pidió desde su propio teléfono · Entonces sirve · Y los pedidos ajenos no lo anularon")
    void elCupoDeLaDuenaEsSuyo() {
        Persona ana = persona();
        fixtura.dispositivoConfiable(ana.id(), "telefono-de-ana");
        UUID delaDuena = pedirCodigo(ana.telefono(), "telefono-de-ana");
        String codigoDeLaDuena = correo.ultimo().codigo();
        for (int i = 0; i < 6; i++) {
            pedirCodigo(ana.telefono(), "otro-" + i);
        }
        assertThat(correo.enviados).as("el de ana y uno solo de los otros").hasSize(2);

        assertThat(confirmar(delaDuena, codigoDeLaDuena, CLAVE_NUEVA).exito()).isTrue();
    }

    @Test
    @DisplayName("compensa · si el correo no sale, el codigo muere, no gasta el cupo y la respuesta es la misma")
    void elCorreoNoSale() {
        Persona ana = persona();
        correo.fallar(new IllegalStateException("proveedor caido"));
        UUID pedido = UUID.randomUUID();
        assertThat(pedir.solicitar(new Pedido(pedido, ana.telefono(), "x"), origen()))
                .isEqualTo(LO_MISMO_PARA_TODOS);
        assertThat(estadoDelPedido(pedido)).isEqualTo("INVALIDADO");

        correo.fallar(null);
        pedirCodigo(ana.telefono(), "x");
        assertThat(correo.enviados).hasSize(1);
    }

    @Test
    @DisplayName("compensa · con la cola de envios llena responde igual y descarta el codigo")
    void laColaLlena() {
        Persona ana = persona();
        armar(tarea -> {
            throw new java.util.concurrent.RejectedExecutionException("llena");
        });
        UUID pedido = UUID.randomUUID();
        assertThat(pedir.solicitar(new Pedido(pedido, ana.telefono(), "x"), origen()))
                .isEqualTo(LO_MISMO_PARA_TODOS);
        assertThat(estadoDelPedido(pedido)).isEqualTo("INVALIDADO");
    }
}
