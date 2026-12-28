package ao.allon.kubata.core.repository;

import ao.allon.kubata.core.domain.MovimentoContaCorrente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface MovimentoContaCorrenteRepository extends JpaRepository<MovimentoContaCorrente, Long> {

    List<MovimentoContaCorrente> findByContaCorrenteIdOrderByDataMovimentoAscIdAsc(Long contaCorrenteId);

    List<MovimentoContaCorrente> findByContaCorrenteIdAndDataMovimentoBetweenOrderByDataMovimentoAscIdAsc(
            Long contaCorrenteId, LocalDate inicio, LocalDate fim);

    @Query("select coalesce(sum(m.valor), 0) from MovimentoContaCorrente m " +
            "where m.contaCorrente.id = :contaId and m.tipo = :tipo")
    BigDecimal sumValorByContaAndTipo(
            @Param("contaId") Long contaId,
            @Param("tipo") MovimentoContaCorrente.TipoMovimentoContaCorrente tipo);
}
