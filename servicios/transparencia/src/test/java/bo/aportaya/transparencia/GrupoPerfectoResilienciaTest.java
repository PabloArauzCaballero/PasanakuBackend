package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto.FondoCerrado;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto.Resultado;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import bo.aportaya.transparencia.dominio.puertos.PuntualidadDelCiclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · «Grupo perfecto» una vez por ciclo, idempotente. La puntualidad viene de un DOBLE declarado del puerto
 * {@link PuntualidadDelCiclo} (regla 65): pendiente de verificar contra el productor real cuando exista.
 */
class GrupoPerfectoResilienciaTest extends BaseDeTransparencia {

    private static final int MINIMO = 3;

    private final AtomicReference<Optional<Map<UUID, List<Periodo>>>> respuesta = new AtomicReference<>();
    private final PuntualidadDelCiclo doble = grupoId -> respuesta.get();
    private final LogroDeGrupoRepositorio logros = new LogroDeGrupoRepositorio();

    private static org.springframework.beans.factory.ObjectProvider<PuntualidadDelCiclo> proveedor(
            PuntualidadDelCiclo doble) {
        var fabrica = new org.springframework.beans.factory.support.StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("puntualidad", doble);
        }
        return fabrica.getBeanProvider(PuntualidadDelCiclo.class);
    }

    private OtorgarGrupoPerfecto servicio() {
        return new OtorgarGrupoPerfecto(
                new Datos(dsl),
                transaccion,
                proveedor(doble),
                logros,
                new Outbox("transparencia"),
                Reloj.delSistema(),
                MINIMO);
    }

    private static Map<UUID, List<Periodo>> todos(Periodo... deLaTercera) {
        return Map.of(
                UUID.randomUUID(), List.of(Periodo.PUNTUAL, Periodo.PUNTUAL, Periodo.PUNTUAL),
                UUID.randomUUID(), List.of(Periodo.PUNTUAL, Periodo.ATRASO_RECUPERADO, Periodo.PUNTUAL),
                UUID.randomUUID(), List.of(deLaTercera));
    }

    private FondoCerrado fondoCerrado(UUID grupo) {
        return new FondoCerrado(UUID.randomUUID(), UUID.randomUUID(), grupo);
    }

    private int logrosDe(UUID grupo) {
        return transaccion.execute(t -> logros.contar(dsl, grupo, "GRUPO_PERFECTO"));
    }

    private int eventosDe(UUID grupo) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM transparencia.evento_dominio WHERE tipo = 'transparencia.grupo_perfecto_otorgado' AND agregado_id = ?",
                        grupo)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "correcto: el ciclo cerro sin atrasos firmes ni en proceso -> se otorga el logro y se avisa por el outbox")
    void correcto() {
        UUID grupo = UUID.randomUUID();
        respuesta.set(Optional.of(todos(Periodo.PUNTUAL, Periodo.PUNTUAL, Periodo.PUNTUAL)));

        var resultado = servicio().procesar(fondoCerrado(grupo));

        assertThat(resultado).isEqualTo(Resultado.OTORGADO);
        assertThat(logrosDe(grupo)).isEqualTo(1);
        assertThat(eventosDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el mismo evento dos veces, y otro evento del mismo grupo, otorgan UNA sola vez")
    void idempotente() {
        UUID grupo = UUID.randomUUID();
        respuesta.set(Optional.of(todos(Periodo.PUNTUAL, Periodo.PUNTUAL, Periodo.PUNTUAL)));
        var evento = fondoCerrado(grupo);

        assertThat(servicio().procesar(evento)).isEqualTo(Resultado.OTORGADO);
        assertThat(servicio().procesar(evento)).isEqualTo(Resultado.DUPLICADO);
        // Un reintento con otro identificador de evento llega a la clave unica: tampoco duplica.
        assertThat(servicio().procesar(fondoCerrado(grupo))).isEqualTo(Resultado.YA_OTORGADO);

        assertThat(logrosDe(grupo)).isEqualTo(1);
        assertThat(eventosDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: justo el minimo de participantes alcanza; uno menos no es un grupo")
    void minimoDeParticipantes() {
        UUID justo = UUID.randomUUID();
        respuesta.set(Optional.of(Map.of(
                UUID.randomUUID(), List.of(Periodo.PUNTUAL),
                UUID.randomUUID(), List.of(Periodo.PUNTUAL),
                UUID.randomUUID(), List.of(Periodo.PUNTUAL))));
        assertThat(servicio().procesar(fondoCerrado(justo))).isEqualTo(Resultado.OTORGADO);

        UUID chico = UUID.randomUUID();
        respuesta.set(Optional.of(Map.of(
                UUID.randomUUID(), List.of(Periodo.PUNTUAL),
                UUID.randomUUID(), List.of(Periodo.PUNTUAL))));
        assertThat(servicio().procesar(fondoCerrado(chico))).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(logrosDe(chico)).isZero();
    }

    @Test
    @DisplayName(
            "invalido: un atraso firme -> no corresponde; uno en proceso -> pendiente y sin consumir; sin datos -> falla cerrado")
    void invalido() {
        UUID firme = UUID.randomUUID();
        respuesta.set(Optional.of(todos(Periodo.PUNTUAL, Periodo.ATRASO_FIRME, Periodo.PUNTUAL)));
        assertThat(servicio().procesar(fondoCerrado(firme))).isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(logrosDe(firme)).isZero();

        UUID enProceso = UUID.randomUUID();
        var evento = fondoCerrado(enProceso);
        respuesta.set(Optional.of(todos(Periodo.PUNTUAL, Periodo.ATRASO_EN_PROCESO, Periodo.PUNTUAL)));
        assertThat(servicio().procesar(evento)).isEqualTo(Resultado.PENDIENTE_DE_EXPEDIENTES);
        assertThat(logrosDe(enProceso)).isZero();

        // El expediente se resuelve a favor: el MISMO evento reintentado ya otorga (no quedo consumido).
        respuesta.set(Optional.of(todos(Periodo.PUNTUAL, Periodo.ATRASO_RECUPERADO, Periodo.PUNTUAL)));
        assertThat(servicio().procesar(evento)).isEqualTo(Resultado.OTORGADO);

        UUID sinDatos = UUID.randomUUID();
        respuesta.set(Optional.empty());
        assertThat(servicio().procesar(fondoCerrado(sinDatos))).isEqualTo(Resultado.SIN_DATOS_DE_PUNTUALIDAD);
        assertThat(logrosDe(sinDatos)).isZero();

        // Sin adaptador (hoy no existe el productor real) tampoco se decide: se reintenta.
        var sinAdaptador = new OtorgarGrupoPerfecto(
                new Datos(dsl),
                transaccion,
                proveedor(null),
                logros,
                new Outbox("transparencia"),
                Reloj.delSistema(),
                MINIMO);
        assertThat(sinAdaptador.procesar(fondoCerrado(sinDatos))).isEqualTo(Resultado.SIN_DATOS_DE_PUNTUALIDAD);
    }
}
