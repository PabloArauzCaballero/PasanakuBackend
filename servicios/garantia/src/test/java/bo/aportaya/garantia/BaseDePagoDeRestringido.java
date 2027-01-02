package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;

/** Lo comun de las pruebas que pagan la deuda de una persona restringida. */
abstract class BaseDePagoDeRestringido extends BaseDeCobranza {

    record Cuota(UUID grupo, UUID obligacion, UUID participante) {}

    ReintegrarAlFondo reintegros() {
        var porCuota = new DeudaDeLaCuotaRepositorio();
        var anotador = new AnotarElAporteAlFondo(
                new Datos(dsl), new FondoRepositorio(), new AporteDelFondoRepositorio(), porCuota, Reloj.delSistema());
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                porCuota,
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                anotador);
    }

    /** La cuota cubierta de esa persona, una por grupo, la mas antigua primero. */
    List<Cuota> cuotas(UUID usuario) {
        return dslFixtura
                .fetch(
                        """
                        SELECT d.grupo_id, c.obligacion_id, d.participante_id
                          FROM garantia.deuda_participante d
                          JOIN garantia.cobertura_incumplimiento c ON c.id = d.cobertura_id
                         WHERE d.usuario_id = ? ORDER BY c.solicitada_en
                        """,
                        usuario)
                .map(f -> new Cuota(f.get(0, UUID.class), f.get(1, UUID.class), f.get(2, UUID.class)));
    }

    static Vuelta vuelta(Cuota c, UUID transaccionId, String monto) {
        return new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                transaccionId,
                c.participante(),
                Dinero.de(monto, Moneda.BOB));
    }

    Resultado pagar(Vuelta v) {
        return transaccion.execute(t -> reintegros().reposicion(v));
    }

    int eventos(Puesta p) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                   AND payload->>'levantadaPor' = 'SISTEMA'
                """,
                p.restriccionId());
    }

    Puesta conDosDeudas() {
        Puesta p = restringido();
        segundaDeuda(p);
        return p;
    }

    /** Otro expediente firme de la misma persona, con su deuda de Bs 250 con el fondo; devuelve el expediente. */
    UUID segundaDeuda(Puesta p) {
        return segundaDeuda(p, "APORTE_IMPAGO");
    }

    UUID segundaDeuda(Puesta p, String tipo) {
        otroExpedienteAbierto(p, tipo);
        UUID otro = dslFixtura
                .fetchOne(
                        "SELECT id FROM garantia.registro_incumplimiento WHERE usuario_id = ? AND monto_involucrado = 250",
                        p.usuario())
                .get(0, UUID.class);
        UUID grupo = dslFixtura
                .fetchOne("SELECT grupo_id FROM garantia.registro_incumplimiento WHERE id = ?", otro)
                .get(0, UUID.class);
        fixtura.fondo(grupo, "50000.00");
        fixturaDeDeudor.cubiertoPorElFondo(otro, "250.00", p.gestor().usuarioId(), true);
        return otro;
    }

    /** Una segunda fila vigente, como las que la tabla admite; con {@code conOrigen} en falso no es de cobranza. */
    UUID otraFila(Puesta p, boolean conOrigen) {
        UUID id = dslFixtura
                .fetchOne(
                        """
                        INSERT INTO garantia.lista_restriccion_interna
                            (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
                        SELECT usuario_id, registro_origen_id, motivo, 'VETADO', monto_adeudado, incluido_en
                          FROM garantia.lista_restriccion_interna WHERE id = ?
                        RETURNING id
                        """,
                        p.restriccionId())
                .get(0, UUID.class);
        if (!conOrigen) {
            dslFixtura.execute(
                    "UPDATE garantia.lista_restriccion_interna SET registro_origen_id = NULL WHERE id = ?", id);
        }
        return id;
    }

    Resultado pagarTodo(UUID usuario) {
        return pagar(vuelta(cuotas(usuario).getFirst(), UUID.randomUUID(), "800.00"));
    }

    int vigentesDe(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ? AND retirado_en IS NULL",
                usuario);
    }

    int levantamientos(UUID restriccionId) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                """,
                restriccionId);
    }
}
