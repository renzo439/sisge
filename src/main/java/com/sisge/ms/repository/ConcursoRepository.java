package com.sisge.ms.repository;

import com.sisge.ms.entity.Concurso;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ConcursoRepository extends JpaRepository<Concurso, Long>, JpaSpecificationExecutor<Concurso> {
    Optional<Concurso> findByClaveUnica(String claveUnica);

    List<Concurso> findByClaveUnicaIn(Collection<String> claves);
}
