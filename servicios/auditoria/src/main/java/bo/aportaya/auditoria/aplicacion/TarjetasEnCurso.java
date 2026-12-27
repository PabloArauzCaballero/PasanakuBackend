package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.jooq.DSLContext;

/**
 * CU-98 · las tarjetas del mes en curso: la cantidad y nada mas. Sin meta, semaforo, serie ni comparacion, porque el mes
 * no termino. El minimo de personas se vuelve a mirar al leer: si la definicion paso a exigirlo, deja de salir.
 */
final class TarjetasEnCurso {

    private TarjetasEnCurso() {}

    /** Solo mientras el periodo pedido es el mes abierto: cerrado, rige lo definitivo y esas filas no se miran. */
    static List<Indicador> sumar(
            DSLContext dsl,
            IndicadorEnCursoRepositorio enCurso,
            Reloj reloj,
            String periodo,
            Set<String> duenos,
            List<Indicador> cerrados) {
        if (!periodo.equals(PeriodoDeTablero.mesEnCurso(reloj.hoy()).codigo())) {
            return cerrados;
        }
        var filas = enCurso.delPeriodo(dsl, periodo, reloj.ahora().atOffset(ZoneOffset.UTC));
        return Stream.concat(cerrados.stream(), de(filas, duenos).stream().filter(t -> cerrados.stream()
                        .noneMatch(c -> c.codigo().equals(t.codigo()))))
                .sorted(Comparator.comparing(Indicador::codigo))
                .toList();
    }

    private static List<Indicador> de(List<IndicadorEnCursoRepositorio.Fila> filas, Set<String> duenos) {
        return filas.stream()
                .filter(f -> f.minimoCasos() <= 0 && duenos.contains(f.duenoFamilia()))
                .map(f -> new Indicador(
                        f.codigo(),
                        f.nombre(),
                        Optional.of(f.valor()),
                        f.unidad(),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        List.of(),
                        Optional.empty(),
                        Optional.of(f.casos()),
                        f.minimoCasos(),
                        true,
                        f.familia(),
                        f.duenoFamilia(),
                        f.definicionVersion(),
                        false,
                        Optional.empty(),
                        f.calculadoEn()))
                .toList();
    }
}
