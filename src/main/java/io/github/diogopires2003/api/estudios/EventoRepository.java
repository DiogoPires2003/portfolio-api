package io.github.diogopires2003.api.estudios;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventoRepository extends JpaRepository<Evento, UUID> {

    @Query("""
            SELECT e FROM Evento e
            WHERE e.inicio < :hasta AND COALESCE(e.fin, e.inicio) >= :desde
            ORDER BY e.inicio
            """)
    List<Evento> findInRange(@Param("desde") Instant desde, @Param("hasta") Instant hasta);
}
