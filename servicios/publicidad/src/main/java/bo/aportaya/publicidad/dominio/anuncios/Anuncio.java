package bo.aportaya.publicidad.dominio.anuncios;

import bo.aportaya.publicidad.dominio.Desempeno;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * El anuncio entero, como lo ve quien lo gestiona.
 *
 * @param noSalePor por que no esta saliendo aunque este aprobado y activo; vacio si puede salir o si su estado ya lo dice
 */
public record Anuncio(
        UUID campanaId,
        String nombre,
        String anunciante,
        String estado,
        Optional<String> noSalePor,
        OffsetDateTime fechaInicio,
        Optional<OffsetDateTime> fechaFin,
        BigDecimal presupuestoTotal,
        BigDecimal presupuestoDiario,
        String moneda,
        String modeloPuja,
        BigDecimal precio,
        Optional<Integer> topePorPersonaDia,
        LugarDeAnuncio lugar,
        String publico,
        UUID piezaId,
        String titulo,
        Optional<String> texto,
        Desempeno desempeno) {}
