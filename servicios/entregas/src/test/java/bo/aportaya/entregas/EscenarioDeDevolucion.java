package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Entrada;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Salida;
import bo.aportaya.entregas.dominio.FirmaDelAvisoDeDesembolso;
import bo.aportaya.entregas.infraestructura.ProveedorDeDesembolsoSimulado;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.util.UUID;

/** Una entrega emitida y el banco (doble declarado) que avisa, con su firma, que pago o que devolvio la plata. */
abstract class EscenarioDeDevolucion extends EscenarioDeDesembolso {

    protected static final String SECRETO = "secreto-de-prueba-sintetico";

    protected UUID emitida(Caso c) {
        return transaccion
                .execute(t -> desembolsoCU.emitir(orden(c, "dev-" + UUID.randomUUID()), tesoreria))
                .ordenId();
    }

    protected UUID emitidaA(Caso c, UUID cuentaId) {
        return transaccion
                .execute(t -> desembolsoCU.emitir(
                        new EntradaOrden(
                                c.entregaId(),
                                c.proveedorId(),
                                cuentaId,
                                "Entrega de turno 1",
                                "dev-" + UUID.randomUUID(),
                                false,
                                null),
                        tesoreria))
                .ordenId();
    }

    protected Salida pago(UUID orden, String referencia) {
        return pago(orden, referencia, "6000.00");
    }

    protected Salida pago(UUID orden, String referencia, String monto) {
        return avisar(
                """
                {"eventoId":"ev-%s","ordenId":"%s","exitoso":true,"referencia":"%s","monto":"%s","moneda":"BOB"}"""
                        .formatted(UUID.randomUUID(), orden, referencia, monto));
    }

    protected Salida devolucion(UUID orden, String referencia, String codigo, String monto) {
        return avisar(
                """
                {"eventoId":"ev-%s","ordenId":"%s","exitoso":false,"tipo":"DEVOLUCION","referencia":"%s",
                 "codigoError":"%s","mensaje":"texto del banco","monto":"%s","moneda":"BOB"}"""
                        .formatted(UUID.randomUUID(), orden, referencia, codigo, monto));
    }

    /** El proveedor aclara que no ejecuto un pago. {@code evento}: el mismo es el aviso repetido. */
    protected Salida noEjecutada(UUID orden, String evento) {
        return avisar(
                """
                {"eventoId":"%s","ordenId":"%s","exitoso":false,"codigoError":"CUENTA_CERRADA","mensaje":"no ejecutada"}"""
                        .formatted(evento, orden));
    }

    protected void intentoSinDesenlace(UUID orden, int numero) {
        dslFixtura.execute(
                """
                INSERT INTO entregas.intento_desembolso
                    (id, orden_desembolso_id, numero_intento, iniciado_en, finalizado_en, resultado, codigo_error)
                VALUES (gen_random_uuid(), ?, ?, now(), now(), 'TIMEOUT', 'TIMEOUT')""",
                orden,
                numero);
    }

    protected String resultados(UUID orden) {
        return texto(
                "SELECT string_agg(resultado, ',' ORDER BY numero_intento) FROM entregas.intento_desembolso WHERE orden_desembolso_id = ?",
                orden);
    }

    /** El proveedor no dice si pago. */
    protected void noContesta(UUID orden) {
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta(
                        orden, arranco(), false, null, "SIN_RESPUESTA", "sin respuesta"),
                tesoreria));
    }

    private Salida avisar(String cuerpo) {
        var receptor = new CU28RecibirAvisoDelProveedor(
                new ProveedorDeDesembolsoSimulado(SECRETO), desembolsoCU, devolucionCU, Reloj.delSistema());
        String ts = Long.toString(Instant.now().getEpochSecond());
        return transaccion.execute(
                t -> receptor.recibir(new Entrada(ts, cuerpo, FirmaDelAvisoDeDesembolso.firmar(ts, cuerpo, SECRETO))));
    }

    protected String estadoDeLaOrden(UUID orden) {
        return texto("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", orden);
    }

    protected String estadoDeLaEntrega(Caso c) {
        return texto("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", c.entregaId());
    }

    protected int eventos(String tipo) {
        return contar("SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = ?", tipo);
    }

    protected int incidencias(Caso c) {
        return contar(
                "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND severidad = 'CRITICA' AND estado = 'ABIERTA'",
                c.entregaId());
    }

    protected String texto(String sql, Object... parametros) {
        return String.valueOf(dslFixtura.fetchValue(sql, parametros));
    }

    protected int sinDevolver(UUID orden) {
        return contar("SELECT entregas.fn_des_pagos_sin_devolver(?, NULL)", orden);
    }

    protected void liberarEnLaBase(UUID orden, String referencia) {
        dslFixtura.execute(
                """
                UPDATE entregas.orden_desembolso SET estado = 'DEVUELTA_POR_BANCO', devuelta_en = now(),
                       devolucion_ref = ?, motivo_devolucion = 'OTRO' WHERE id = ?""",
                referencia,
                orden);
    }
}
