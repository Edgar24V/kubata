package ao.allon.kubata.core.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDate;

/**
 * Licença da instalação: define a edição ativa do produto
 * (STARTER / POS / PROFESSIONAL) e respetiva validade.
 *
 * <p>A edição ativa determina, em conjunto com {@link ModuloAtivo}, quais os
 * módulos e listeners de integração automática que ficam operacionais.</p>
 */
@Entity
@Table(name = "adm_licenca")
@Getter
@Setter
@NoArgsConstructor
@SQLDelete(sql = "UPDATE adm_licenca SET active = false WHERE id = ?")
@SQLRestriction("active = true")
public class LicencaEdicao extends BaseEntity {

    @Column(name = "edicao", nullable = false, length = 20)
    private String edicao;

    @Column(name = "chave_licenca", length = 500)
    private String chaveLicenca;

    @Column(name = "titular", length = 200)
    private String titular;

    @Column(name = "validade")
    private LocalDate validade;

    @Column(name = "ativa", nullable = false)
    private Boolean ativa = true;
}
