package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.IngresoPropioDeReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoPropioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M1 · El ingreso propio desde la app, contra PostgreSQL real: reintentar el mismo envio no
 * abre otro expediente, y otra persona o otro texto si abren el suyo.
 */
class ReclamoPropioReintentoResilienciaTest extends BaseDeCumplimiento {

    private IngresoPropioDeReclamo ingreso;
    private UUID usuario;
    private String punto;
    private ContextoSesion ctx;

    @BeforeEach
    void escenario() {
        ingreso = new IngresoPropioDeReclamo(new Datos(dsl), new ReclamoPropioRepositorio(), reclamoCU);
        usuario = fixtura.usuario();
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private EntradaReclamo reclamo(UUID quien, String texto) {
        return new EntradaReclamo(quien, punto, "SERVICIO", "REPUTACION", null, texto, "APP");
    }

    private int abiertos(UUID quien) {
        return contar("SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE usuario_id = ?", quien);
    }

    @Test
    @DisplayName("correcto: el primer envio abre el expediente con su plazo guardado")
    void primerEnvio() {
        var salida =
                transaccion.execute(t -> ingreso.ingresar(reclamo(usuario, "Mi nivel no refleja mis pagos."), ctx));

        assertThat(salida.repetido()).isFalse();
        assertThat(salida.reclamo().estado()).isEqualTo("INGRESADO");
        assertThat(abiertos(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el mismo envio dos veces devuelve el mismo reclamo y no duplica la fila")
    void mismoEnvioDosVeces() {
        var uno = transaccion.execute(t -> ingreso.ingresar(reclamo(usuario, "Mi nivel no refleja mis pagos."), ctx));
        var dos = transaccion.execute(t -> ingreso.ingresar(reclamo(usuario, "Mi nivel no refleja mis pagos."), ctx));

        assertThat(dos.repetido()).isTrue();
        assertThat(dos.reclamo().reclamoId()).isEqualTo(uno.reclamo().reclamoId());
        assertThat(dos.reclamo().codigo()).isEqualTo(uno.reclamo().codigo());
        assertThat(abiertos(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido por aislamiento: otra persona con el mismo texto abre el suyo, no recibe el ajeno")
    void otraPersonaNoRecibeElAjeno() {
        UUID otra = fixtura.usuario();
        var otraCtx = ContextoSesion.de(
                otra, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        var mio = transaccion.execute(t -> ingreso.ingresar(reclamo(usuario, "Texto igual."), ctx));
        var suyo = transaccion.execute(t -> ingreso.ingresar(reclamo(otra, "Texto igual."), otraCtx));

        assertThat(suyo.repetido()).isFalse();
        assertThat(suyo.reclamo().reclamoId()).isNotEqualTo(mio.reclamo().reclamoId());
        // Y otro texto de la misma persona tambien abre otro reclamo.
        var distinto = transaccion.execute(t -> ingreso.ingresar(reclamo(usuario, "Otro motivo distinto."), ctx));
        assertThat(distinto.repetido()).isFalse();
        assertThat(abiertos(usuario)).isEqualTo(2);
    }
}
