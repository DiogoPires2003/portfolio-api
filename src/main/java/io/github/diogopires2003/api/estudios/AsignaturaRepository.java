package io.github.diogopires2003.api.estudios;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AsignaturaRepository extends JpaRepository<Asignatura, UUID> {

    List<Asignatura> findAllByOrderByNombreAsc();
}
