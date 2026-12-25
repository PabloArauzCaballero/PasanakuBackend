package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.LecturaDeMiCobro;
import bo.aportaya.entregas.dominio.OrigenDeSalidas;
import bo.aportaya.entregas.dominio.puertos.ParticipacionEnGrupo;
import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.PagosAPersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 125 · un turno que espera se ve igual sea cual sea la causa: sin cuenta de cobro, sin proveedor, con una medida o sin
 * salidas. Lo comparan la persona, el grupo (que solo sabe de la entrega por sus avisos) y el estado que lee quien opera.
 */
class ReservaDelCribadoRepositorioTest extends BaseDeSagaAutomatica {

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private Caso fondeado(boolean conCuenta) {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        if (conCuenta) {
            cuentaDelBeneficiario(c, true);
        }
        var elegido = proveedorElegido;
        proveedorElegido = Optional.empty();
        automatica.recibir(aviso(c, "COMPLETO"));
        proveedorElegido = elegido;
        return c;
    }

    /** Todo lo que se puede llegar a ver de esa entrega, sin sus identificadores. */
    private List<String> loQueSeVe(Caso c) {
        for (int vez = 0; vez < 2; vez++) {
            paso(c);
        }
        var cobro = new ConsultarMiCobro(
                grupo -> Optional.of(new ParticipacionEnGrupo.Respuesta(true, c.e().participanteId())),
                new LecturaDeMiCobro(
                        new Datos(dsl),
                        new LecturaDelBeneficiarioRepositorio(),
                        new LecturaDeEntregasRepositorio(),
                        Reloj.delSistema()));
        var suyo = comoServicio(() -> cobro.ver(
                c.e().grupoId(),
                "127.0.0.1",
                ContextoSesion.de(
                        c.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));
        String avisos = dslFixtura
                .fetch(
                        """
                        SELECT tipo FROM entregas.evento_dominio
                         WHERE (agregado_id IN (?, ?, ?) OR payload::text LIKE ? OR payload::text LIKE ?)
                           AND tipo NOT LIKE 'entregas.cuenta%' ORDER BY tipo
                        """,
                        entregaDe(c),
                        c.e().periodoId(),
                        c.e().grupoId(),
                        "%" + entregaDe(c) + "%",
                        "%" + c.e().periodoId() + "%")
                .getValues(0, String.class)
                .toString();
        var entrega = suyo.entrega().orElseThrow();
        String fila = texto(
                """
                SELECT (to_jsonb(e) - 'id' - 'creado_en' - 'actualizado_en' - 'creada_en' - 'actualizada_en' - 'calculada_en'
                        - 'liquidada_en' - 'codigo' - 'version')::text
                  FROM entregas.entrega_fondo e WHERE id = ?
                """,
                entregaDe(c));
        return java.util.stream.Stream.of(
                        entrega.toString(),
                        suyo.deducciones().toString(),
                        avisos,
                        fila,
                        String.valueOf(ordenes(c)),
                        estadoDeLaSaga(c))
                .map(v -> v.replaceAll("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", "un-id"))
                .toList();
    }

    @Test
    @DisplayName("la persona, el grupo y quien opera ven lo mismo sea cual sea la causa de la espera")
    void mismaEspera() {
        var sinCuenta = loQueSeVe(fondeado(false));
        assertThat(sinCuenta.get(4)).as("ninguna orden de pago").isEqualTo("0");
        assertThat(sinCuenta.get(2)).as("lo unico que se aviso").isEqualTo("[entregas.pozo_fondeado]");

        Caso conMedida = fondeado(true);
        medidaVigente.set(true);
        assertThat(loQueSeVe(conMedida)).isEqualTo(sinCuenta);
        medidaVigente.set(false);

        Caso sinSalidas = fondeado(true);
        var caso = new AplicarSalidasDePersona(new Datos(dsl), new PagosAPersonaRepositorio(), Reloj.delSistema());
        comoServicio(() -> caso.aplicar(new SalidasActualizadas(
                UUID.randomUUID(),
                UUID.randomUUID(),
                OrigenDeSalidas.CUMPLIMIENTO,
                sinSalidas.usuario(),
                false,
                OffsetDateTime.now().minusDays(1))));
        assertThat(loQueSeVe(sinSalidas)).isEqualTo(sinCuenta);

        Caso sinProveedor = fondeado(true);
        proveedorElegido = Optional.empty();
        assertThat(loQueSeVe(sinProveedor)).isEqualTo(sinCuenta);
    }
}
