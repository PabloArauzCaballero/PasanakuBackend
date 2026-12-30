package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU114CorregirFactura;
import bo.aportaya.publicidad.consumo.ConsumidorDeCobrosDeErpKafka;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.NotaDeCreditoRepositorio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Lo comun de las pruebas de correccion de facturas: el caso de uso, el consumidor y los avisos de erp. */
abstract class BaseDeCorreccionDeFactura extends EscenarioDeLiquidacion {

    static final String MOTIVO = "se facturo dos veces el mismo mes";
    CU114CorregirFactura correccion;
    ConsumidorDeCobrosDeErpKafka cobros;
    ContextoSesion quienPide;
    ContextoSesion quienAprueba;

    @BeforeEach
    void preparar() {
        var notas = new NotaDeCreditoRepositorio();
        correccion = new CU114CorregirFactura(
                new Datos(dsl), notas, new AnuncianteRepositorio(), new Outbox("publicidad"), Reloj.delSistema(), true);
        cobros = new ConsumidorDeCobrosDeErpKafka(
                new Datos(dsl), notas, Reloj.delSistema(), transaccion.getTransactionManager());
        quienPide = contextoDe(UUID.randomUUID());
        quienAprueba = contextoDe(UUID.randomUUID());
    }

    List<UUID> sinConfirmar(int horas) {
        return comoServicio(() -> consulta.correccionesSinConfirmar(horas, quienAprueba));
    }

    void notaEmitida(UUID factura, UUID cuentaPorCobrar) {
        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.nota_de_publicidad_emitida",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}"
                            .formatted(cuentaPorCobrar, factura));
            return null;
        });
    }

    void cuentaAbierta(UUID factura, UUID cuentaPorCobrar) {
        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.cuenta_de_publicidad_abierta",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}"
                            .formatted(cuentaPorCobrar, factura));
            return null;
        });
    }

    /** Los dos avisos de erp, dos veces cada uno: la entrega es al menos una vez y sin orden entre topicos. */
    void aviso(UUID factura, UUID cuentaPorCobrar, boolean cuentaPrimero) {
        String abierta =
                "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}".formatted(cuentaPorCobrar, factura);
        String cobro = "{\"cuentaPorCobrarId\":\"%s\"}".formatted(cuentaPorCobrar);
        String traza = UUID.randomUUID().toString();
        for (int vez = 0; vez < 2; vez++) {
            for (boolean primero : new boolean[] {cuentaPrimero, !cuentaPrimero}) {
                comoServicio(() -> {
                    cobros.procesar(
                            primero ? "aportaya.erp.cuenta_de_publicidad_abierta" : "aportaya.erp.cobro_registrado",
                            traza,
                            primero ? abierta : cobro);
                    return null;
                });
            }
        }
    }
}
