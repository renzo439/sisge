package com.sisge.ms.repository;

import com.sisge.ms.entity.ConcursoImportacion;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConcursoImportacionRepository extends JpaRepository<ConcursoImportacion, Long> {
    Optional<ConcursoImportacion> findFirstByOrderByFechaImportacionDescIdDesc();
}
