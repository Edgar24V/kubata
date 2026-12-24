package ao.allon.kubata.core.repository;

import ao.allon.kubata.core.domain.ModuloAtivo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ModuloAtivoRepository extends JpaRepository<ModuloAtivo, Long> {

    Optional<ModuloAtivo> findByEdicaoAndCodigoModuloIgnoreCase(String edicao, String codigoModulo);

    List<ModuloAtivo> findByEdicaoOrderByCodigoModuloAsc(String edicao);
}
