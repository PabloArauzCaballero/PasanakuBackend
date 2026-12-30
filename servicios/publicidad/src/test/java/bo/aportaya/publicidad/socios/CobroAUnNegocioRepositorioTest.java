package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.consumo.ConsumidorDeCobrosANegociosKafka;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-245 · a quien de un negocio se le avisa un cobro por un pago anulado. Con el rol real. */
class CobroAUnNegocioRepositorioTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "Dado un cobro a un negocio · Cuando llega el pedido, aun repetido · Entonces sale una sola vez hacia quienes manejan su caja")
    void aQuienesManejanLaCaja() {
        var consumidor = new ConsumidorDeCobrosANegociosKafka(
                datos, transacciones, new VinculosDelSocioRepositorio(), new Outbox("publicidad"));
        UUID socio = socioActivoConProducto();
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE socio_comercial_id = ?",
                socio);
        UUID admin = vinculado(socio, "ADMIN");
        vinculado(socio, "ATENCION");
        UUID referencia = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String cuerpo = "{\"referenciaId\":\"%s\",\"socioId\":\"%s\"}".formatted(referencia, socio);

        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isEqualTo(1);
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isZero();

        var publicado = fixtura.fetch(
                "SELECT payload::text FROM publicidad.evento_dominio WHERE tipo = 'publicidad.restitucion_de_negocio_por_avisar' AND agregado_id = ?",
                socio);
        assertThat(publicado).hasSize(1);
        assertThat(publicado.get(0).get(0, String.class)).contains(admin.toString(), referencia.toString());
        assertThatThrownBy(() -> consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), "{}"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
