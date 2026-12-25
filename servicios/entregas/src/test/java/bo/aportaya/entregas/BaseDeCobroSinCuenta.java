package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados;
import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta;
import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta.PeriodoAbierto;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.SeguimientoDelCobroRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Condicion 170: el armado comun del aviso a quien cobra sin cuenta. La hora la mueve cada prueba. */
abstract class BaseDeCobroSinCuenta extends BaseDeSagaAutomatica {

    protected static final String TIPO = "entregas.cobro_sin_cuenta";

    protected AvisarCobroSinCuenta avisar;
    protected Instant hora = Instant.now();

    @BeforeEach
    void armarElAviso() {
        avisar = new AvisarCobroSinCuenta(
                new Datos(dsl),
                transaccion,
                new SeguimientoDelCobroRepositorio(),
                new DesembolsoRepositorio(),
                titularesDoble,
                new Outbox("entregas"),
                () -> hora,
                5,
                3);
    }

    protected PeriodoAbierto abierto(Caso c, int diasHastaElVencimiento) {
        var vence = LocalDate.ofInstant(hora, Reloj.ZONA).plusDays(diasHastaElVencimiento);
        return new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), c.e().periodoId(), "BOB", vence);
    }

    protected Caso conPozoListo() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        avisar.abrir(abierto(c, 10));
        return c;
    }

    protected void pasan(int dias) {
        hora = hora.plus(Duration.ofDays(dias));
    }

    /** Momento y causa de lo publicado para ese periodo, en orden. */
    protected List<String> publicados(Caso c) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload ->> 'momento') || ' ' || (payload ->> 'causa') FROM entregas.evento_dominio
                         WHERE tipo = ? AND agregado_id = ? ORDER BY ocurrido_en, id""",
                        TIPO,
                        c.e().periodoId())
                .getValues(0, String.class);
    }

    protected UUID pasaAOtra(Caso c, int version) {
        var otra = conTurno();
        turnosCU.procesar(new AplicarTurnosAsignados.TurnosAsignados(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.e().grupoId(),
                List.of(new TurnoDelGrupoRepositorio.Turno(
                        c.e().turnoId(),
                        c.e().grupoId(),
                        c.e().periodoId(),
                        c.e().cupoId(),
                        otra.e().participanteId(),
                        version,
                        otra.usuario()))));
        return otra.usuario();
    }

    protected List<String> publicadosA(Caso c, UUID usuario) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload ->> 'momento') || ' ' || (payload ->> 'causa') FROM entregas.evento_dominio
                         WHERE tipo = ? AND agregado_id = ? AND payload ->> 'usuarioId' = ? ORDER BY ocurrido_en, id""",
                        TIPO,
                        c.e().periodoId(),
                        usuario.toString())
                .getValues(0, String.class);
    }
}
