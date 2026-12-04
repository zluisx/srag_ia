package br.edu.srag.repository;

import br.edu.srag.entidade.OperacaoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA para a trilha de auditoria. Só é usado para inserir. */
public interface OperacaoJpaRepository extends JpaRepository<OperacaoEntity, Long> {}
