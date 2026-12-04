package br.edu.srag.repository;

import br.edu.srag.entidade.UsuarioEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Spring Data JPA para a tabela de usuários. */
public interface UsuarioJpaRepository extends JpaRepository<UsuarioEntity, Long> {
    Optional<UsuarioEntity> findByEmail(String email);

    List<UsuarioEntity> findAllByOrderByIdAsc();

    /** Gestores ativos com bloqueio de escrita: dois pedidos simultâneos não conseguem remover o último. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UsuarioEntity u where u.perfil = 'GESTOR' and u.ativo = true")
    List<UsuarioEntity> gestoresAtivosComBloqueio();
}
