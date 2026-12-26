package bo.aportaya.publicidad.dominio.anuncios;

import bo.aportaya.publicidad.dominio.Desempeno;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * El anuncio entero, como lo ve quien lo gestiona.
 *
 * @param noSalePor por que no esta saliendo aunque este aprobado y activo; vacio si puede salir o si su estado ya lo dice
 * @param pausadoPorLaPlataforma esta en pausa y no lo pauso quien anuncia: solo la plataforma lo vuelve a mostrar
 * @param sinAutor no guardo quien la creo: no se aprueba ni se reanuda, se duplica (R-PUB-43)
 */
public record Anuncio(
        UUID campanaId,
        UUID cuentaPublicitariaId,
        boolean sinAutor,
        String nombre,
        String anunciante,
        String estado,
        boolean pausadoPorLaPlataforma,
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
        Optional<PublicoDeAnuncio> codigoDePublico,
        UUID piezaId,
        String titulo,
        Optional<String> texto,
        Desempeno desempeno) {}
