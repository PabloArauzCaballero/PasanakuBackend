package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · armar, repetir, rechazar, pausar y medir un anuncio, con el rol real {@code svc_publicidad}. */
class CU183AnuncioTest extends EscenarioDeAnuncios {

    @Test
    @DisplayName("los lugares y los publicos se listan en palabras; los de compras, solo con el interruptor encendido")
    void catalogos() {
        var lugares = comoServicio(() -> gestion.lugares(operadora));
        assertThat(lugares).anySatisfy(l -> {
            assertThat(l.lugar()).isEqualTo(LugarDeAnuncio.INICIO);
            assertThat(l.capacidad()).isEqualTo(2);
            assertThat(l.ocupados()).isZero();
        });
        assertThat(comoServicio(() -> gestion.publicos(operadora)))
                .extracting(p -> p.publico())
                .contains(PublicoDeAnuncio.TODAS)
                .doesNotContain(PublicoDeAnuncio.SIN_COMPRAS, PublicoDeAnuncio.COMPRO_EN_LA_TIENDA);
        assertThat(comoServicio(() -> gestion(true).publicos(operadora)))
                .extracting(p -> p.publico())
                .contains(PublicoDeAnuncio.SIN_COMPRAS);
    }

    @Test
    @DisplayName("crear dos veces con la misma clave deja un solo anuncio; con otro contenido, 409")
    void idempotencia() {
        UUID clave = UUID.randomUUID();
        var pedido = pedido();

        var uno = comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora));
        var otro = comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora));

        assertThat(uno.estado()).isEqualTo("EN_REVISION");
        assertThat(uno.topePorPersonaDia()).contains(3);
        assertThat(otro.campanaId()).isEqualTo(uno.campanaId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isEqualTo(1);
        pedido.total = "900.00";
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora)))
                .isInstanceOf(ConflictoDeEstado.class);
    }

    @Test
    @DisplayName("rechaza: fechas al reves, diario mayor al total, moneda de otra cuenta, precio que se redondea")
    void datosInvalidos() {
        rechaza(p -> p.fin = p.inicio.minusMinutes(1), "posterior al inicio");
        rechaza(p -> p.diario = "500.01", "mas que el total");
        rechaza(p -> p.moneda = "USD", "es en BOB");
        rechaza(p -> p.precio = "0.05", "de a 10 centavos");
        rechaza(p -> p.publico = PublicoDeAnuncio.SIN_COMPRAS, "publico no esta disponible");
        rechaza(
                p -> {
                    p.porToque = true;
                    p.precio = "50.01";
                },
                "no saldria nunca");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: una imagen sin aprobar no sale, y no queda una campana a medio armar")
    void imagenSinAprobar() {
        var pedido = new Pedido(imagenSubida());
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora)))
                .hasMessageContaining("ya este aprobada");
    }

    @Test
    @DisplayName("sin vistas es «sin medicion»; con dos vistas y un toque, 50 % y lo gastado al centavo")
    void desempeno() {
        UUID id = enElAire(pedido());
        assertThat(comoServicio(() -> gestion.ver(id, operadora)).desempeno().sinMedicion())
                .isTrue();

        var ana = contextoDe(fixtura.usuario());
        var vista = comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana))
                .orElseThrow();
        comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), contextoDe(fixtura.usuario())));
        comoServicio(() -> {
            app.tocar(vista.impresionId(), ana);
            return null;
        });

        var medido = comoServicio(() -> gestion.ver(id, operadora)).desempeno();
        assertThat(medido.vistas()).isEqualTo(2);
        assertThat(medido.personas()).isEqualTo(2);
        assertThat(medido.toques()).isEqualTo(1);
        assertThat(medido.porcentajeDeToques().orElseThrow()).isEqualByComparingTo("50.00");
        assertThat(medido.gastado()).isEqualByComparingTo("0.04");
        assertThat(comoServicio(() -> gestion.listar(null, null, 50, operadora)))
                .anySatisfy(a -> assertThat(a.campanaId()).isEqualTo(id));
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 0.04",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("pausado no se muestra; reanudado vuelve; repetir el boton no cambia nada")
    void pausa() {
        UUID id = enElAire(pedido());
        var ana = contextoDe(fixtura.usuario());

        assertThat(comoServicio(() -> gestion.pausar(id, operadora)).estado()).isEqualTo("PAUSADA");
        assertThat(comoServicio(() -> gestion.pausar(id, operadora)).estado()).isEqualTo("PAUSADA");
        assertThat(comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana)))
                .isEmpty();

        comoServicio(() -> gestion.reanudar(id, operadora));
        assertThat(comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana)))
                .isPresent();
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.evento_dominio WHERE agregado_id = ? AND tipo = 'publicidad.campana_pausada'",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: un anuncio en revision no se reanuda a escondidas de quien aprueba")
    void reanudarNoAprueba() {
        var pedido = pedido();
        UUID id = comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora))
                .campanaId();
        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, operadora)))
                .isInstanceOf(ConflictoDeEstado.class);
    }

    private void rechaza(Consumer<Pedido> cambio, String porque) {
        var pedido = pedido();
        cambio.accept(pedido);
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora)))
                .hasMessageContaining(porque);
    }
}
