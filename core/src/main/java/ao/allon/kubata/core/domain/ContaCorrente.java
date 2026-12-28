package ao.allon.kubata.core.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

/**
 * Conta corrente de um cliente ou fornecedor.
 *
 * <p>Agrega os movimentos de débito/crédito gerados automaticamente pelos
 * módulos de Vendas, Compras e Recibos através dos respetivos eventos de
 * domínio. Num modelo single-schema, o campo {@code empresaId} distingue as
 * contas das várias empresas.</p>
 */
@Entity
@Table(name = "contas_correntes")
@Getter
@Setter
@NoArgsConstructor
@SQLDelete(sql = "UPDATE contas_correntes SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class ContaCorrente extends BaseEntity {

    @Column(name = "empresa_id")
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoContaCorrente tipo;

    /** Identificador do cliente ou do fornecedor, conforme o {@link #tipo}. */
    @Column(name = "entidade_id", nullable = false)
    private Long entidadeId;

    @Column(name = "descricao", length = 255)
    private String descricao;

    public ContaCorrente(Long empresaId, TipoContaCorrente tipo, Long entidadeId, String descricao) {
        this.empresaId = empresaId;
        this.tipo = tipo;
        this.entidadeId = entidadeId;
        this.descricao = descricao;
    }

    public enum TipoContaCorrente {
        CLIENTE, FORNECEDOR
    }
}
