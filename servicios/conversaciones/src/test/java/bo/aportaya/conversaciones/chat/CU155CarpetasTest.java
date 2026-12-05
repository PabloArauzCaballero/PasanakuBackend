package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-155 contra PostgreSQL real. Los miembros del socio vienen de la REPLICA {@code miembro_socio_chat} sembrada por la
 * prueba: la bandeja queda verificada SOLO contra ese doble (la Ola 2 no publica su evento, L1-A6).
 */
class CU155CarpetasTest extends BaseDelChat {

    UUID socio;
    UUID atencion;
    UUID cliente;
    UUID conversacion;

    void armar() {
        socio = socios.socio("Socio con bandeja", null);
        atencion = usuario();
        cliente = usuario();
        miembro(socio, atencion, RolDeSocio.ATENCION, true);
        conversacion = cu151.iniciar(socio, null, como(cliente)).conversacionId();
    }

    @Test
    @DisplayName(
            "Dado un miembro ATENCION del socio · Cuando crea la carpeta Pedidos dos veces · Entonces la segunda vez"
                    + " recibe 409 AP-CU155-01")
    void duplicada() {
        armar();
        cu155.crear(socio, "Pedidos", 0, como(atencion));

        assertThatThrownBy(() -> cu155.crear(socio, "Pedidos", 1, como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU155-01"));
        assertThat(contar("SELECT count(*) FROM conversaciones.carpeta_chat WHERE socio_comercial_id = ?", socio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza crear o renombrar una carpeta con nombre en blanco: 400 AP-VAL-01, campo nombre (R0 H-6)")
    void nombreEnBlanco() {
        armar();
        UUID pedidos = cu155.crear(socio, "Pedidos", 0, como(atencion)).carpetaId();

        assertThatThrownBy(() -> cu155.crear(socio, "   ", 1, como(atencion)))
                .isInstanceOfSatisfying(ErroresDelChat.EntradaInvalida.class, e -> assertThat(e.campo())
                        .isEqualTo("nombre"));
        assertThatThrownBy(() -> cu155.editar(socio, pedidos, " \t ", null, como(atencion)))
                .isInstanceOf(ErroresDelChat.EntradaInvalida.class);
        assertThat(contar("SELECT count(*) FROM conversaciones.carpeta_chat WHERE socio_comercial_id = ?", socio))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.carpeta_chat WHERE id = ? AND nombre = 'Pedidos'",
                        pedidos))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un miembro VENTAS del socio · Cuando pide la bandeja del socio · Entonces recibe 404")
    void ventasNoVe() {
        armar();
        UUID ventas = usuario();
        UUID inactivo = usuario();
        miembro(socio, ventas, RolDeSocio.VENTAS, true);
        miembro(socio, inactivo, RolDeSocio.ADMIN, false);

        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 20, null, como(ventas)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 20, null, como(inactivo)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu151.ver(conversacion, como(ventas))).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(cu155.bandeja(socio, null, false, 20, null, como(atencion)).elementos())
                .singleElement()
                .satisfies(v -> assertThat(v.conversacionId()).isEqualTo(conversacion));
    }

    @Test
    @DisplayName(
            "Dado un cliente de una conversación · Cuando pide las carpetas del socio · Entonces recibe 404 y no ve"
                    + " ninguna")
    void clienteNoVeCarpetas() {
        armar();
        cu155.crear(socio, "Pedidos", 0, como(atencion));

        assertThatThrownBy(() -> cu155.carpetas(socio, como(cliente))).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu155.mover(conversacion, null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(cu151.ver(conversacion, como(cliente)).carpetaId()).isNull();
    }

    @Test
    @DisplayName(
            "rechaza mover a una carpeta desactivada o de otro socio (AP-CU155-03); mover emite solo hacia el socio")
    void moverYFiltrar() {
        armar();
        UUID pedidos = cu155.crear(socio, "Pedidos", 0, como(atencion)).carpetaId();
        cu155.mover(conversacion, pedidos, como(atencion));
        cu155.mover(conversacion, pedidos, como(atencion));

        assertThat(eventos(conversacion, "CONVERSACION_ACTUALIZADA"))
                .as("mover dos veces: un evento")
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?
                        AND datos->>'audiencia' = 'SOCIO'""",
                        conversacion))
                .isEqualTo(1);
        assertThat(cu155.bandeja(socio, pedidos.toString(), false, 20, null, como(atencion))
                        .elementos())
                .hasSize(1);
        assertThat(cu155.bandeja(socio, "SIN_CARPETA", false, 20, null, como(atencion))
                        .elementos())
                .isEmpty();
        assertThat(cu155.carpetas(socio, como(atencion))).singleElement().satisfies(c -> {
            assertThat(c.nombre()).isEqualTo("Pedidos");
            assertThat(c.noLeidas()).isZero();
        });

        UUID otroSocio = socios.socio("Otro", null);
        UUID otraAtencion = usuario();
        miembro(otroSocio, otraAtencion, RolDeSocio.ADMIN, true);
        UUID ajena = cu155.crear(otroSocio, "Ajena", 0, como(otraAtencion)).carpetaId();
        assertThatThrownBy(() -> cu155.mover(conversacion, ajena, como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU155-03"));
        cu155.borrar(socio, pedidos, como(atencion));
        assertThat(cu151.ver(conversacion, como(atencion)).carpetaId())
                .as("borrar la deja sin carpeta")
                .isNull();
        assertThatThrownBy(() -> cu155.mover(conversacion, pedidos, como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU155-03"));
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.conversacion SET carpeta_chat_id = ? WHERE id = ?", ajena, conversacion))
                .as("R-CHT-06 tambien en la base")
                .hasMessageContaining("R-CHT-06");
    }

    @Test
    @DisplayName("rechaza la carpeta 31 (AP-CU155-02); crear con el nombre de una desactivada la reactiva")
    void limiteYReactivacion() {
        armar();
        for (int i = 0; i < 30; i++) {
            cu155.crear(socio, "Carpeta " + i, i, como(atencion));
        }
        assertThatThrownBy(() -> cu155.crear(socio, "Una mas", 30, como(atencion)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU155-02"));
        UUID cero = cu155.carpetas(socio, como(atencion)).getFirst().carpetaId();
        cu155.borrar(socio, cero, como(atencion));
        assertThat(cu155.crear(socio, "Carpeta 0", 5, como(atencion)).carpetaId())
                .isEqualTo(cero);
        var editada = cu155.editar(socio, cero, "Reclamos", 2, como(atencion));
        assertThat(editada.nombre()).isEqualTo("Reclamos");
        assertThatThrownBy(() -> cu155.editar(socio, cero, "Carpeta 1", null, como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU155-01"));
    }

    @Test
    @DisplayName("rechaza retroceder la lectura de un participante en la base (R-CHT-04)")
    void lecturaMonotona() {
        armar();
        dslFixtura.execute(
                """
                UPDATE conversaciones.participante_conversacion SET ultima_secuencia_leida = 5,
                ultima_secuencia_entregada = 5 WHERE conversacion_id = ?""",
                conversacion);
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE conversaciones.participante_conversacion SET ultima_secuencia_leida = 4
                        WHERE conversacion_id = ?""",
                        conversacion))
                .hasMessageContaining("R-CHT-04");
    }
}
