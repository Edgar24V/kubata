package ao.allon.kubata.pdvservice.repository;

import ao.allon.kubata.pdvservice.domain.PostoPdv;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PostoPdvRepository extends JpaRepository<PostoPdv, Long> {
    List<PostoPdv> findByActiveTrueOrderByNome();
    Optional<PostoPdv> findByCodigo(String codigo);
}
