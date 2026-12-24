package ao.allon.kubata.core.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Movimento de uma conta corrente (débito ou crédito).
 *
 * <p>Cada movimento guarda obrigatoriamente o documento de origem
 * ({@code documentoOrigem} + {@code tipoDocumento}) para efeitos de
 * rastreabilidade, seguindo o padrão do Cegid Primavera.</p>
 */
@Entity
@Table(name = "movimentos_conta_corrente")
@Getter
@Setter
@NoArgsConstructor
@SQLDelete(sql = "UPDATE movimentos_conta_corrente SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class MovimentoContaCorrente extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_corrente_id", nullable = false)
    private ContaCorrente contaCorrente;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoMovimentoContaCorrente tipo;

    @Column(name = "valor", nullable = false, precision = 19, scale = 2)
    private BigDecimal valor;

    @Column(name = "documento_origem", length = 60)
    private String documentoOrigem;

    @Column(name = "tipo_documento", length = 30)
    private String tipoDocumento;

    @Column(name = "descricao", length = 255)
    private String descricao;

    @Column(name = "data_movimento", nullable = false)
    private LocalDate dataMovimento;

    @Column(name = "usuario_id")
    private Long usuarioId;

    public MovimentoContaCorrente(ContaCorrente contaCorrente, TipoMovimentoContaCorrente tipo,
                                  BigDecimal valor, String documentoOrigem, String tipoDocumento,
                                  String descricao, LocalDate dataMovimento, Long usuarioId) {
        this.contaCorrente = contaCorrente;
        this.tipo = tipo;
        this.valor = valor;
        this.documentoOrigem = documentoOrigem;
        this.tipoDocumento = tipoDocumento;
        this.descricao = descricao;
        this.dataMovimento = dataMovimento;
        this.usuarioId = usuarioId;
    }

    public enum TipoMovimentoContaCorrente {
        /** Aumenta o valor a receber do cliente / a pagar ao fornecedor. */
        DEBITO,
        /** Reduz o valor a receber / a pagar (pagamentos e recebimentos). */
        CREDITO
    }
}
