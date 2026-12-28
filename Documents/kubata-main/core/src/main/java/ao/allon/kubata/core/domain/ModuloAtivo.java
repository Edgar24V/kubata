package ao.allon.kubata.core.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

/**
 * Flag de licenciamento de um módulo para uma dada edição do produto.
 *
 * <p>Permite ativar ou desativar um módulo (e os respetivos listeners de
 * integração automática) por versão do produto — Kubata Starter, Kubata POS e
 * Kubata Professional — sem alterar o código existente. O
 * {@code ModuloLicencaService} consulta esta tabela antes de permitir qualquer
 * efeito colateral de um listener.</p>
 */
@Entity
@Table(name = "adm_modulos_ativos")
@Getter
@Setter
@NoArgsConstructor
@SQLDelete(sql = "UPDATE adm_modulos_ativos SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class ModuloAtivo extends BaseEntity {

    @Column(name = "edicao", nullable = false, length = 20)
    private String edicao;

    @Column(name = "codigo_modulo", nullable = false, length = 30)
    private String codigoModulo;

    /** {@code true} se o módulo está licenciado nesta edição. */
    @Column(name = "ativo", nullable = false)
    private Boolean ativo = true;

    public ModuloAtivo(String edicao, String codigoModulo, Boolean ativo) {
        this.edicao = edicao;
        this.codigoModulo = codigoModulo;
        this.ativo = ativo;
    }
}
