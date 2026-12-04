package br.edu.srag.repository;

import br.edu.srag.entidade.UsuarioEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA para a tabela de usuários. */
public interface UsuarioJpaRepository extends JpaRepository<UsuarioEntity, Long> {
    Optional<UsuarioEntity> findByEmail(String email);

    List<UsuarioEntity> findAllByOrderByIdAsc();

    /** Gestores ativos com bloqueio de escrita: dois pedidos simultâneos não conseguem remover o último. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UsuarioEntity u where u.perfil = 'GESTOR' and u.ativo = true")
    List<UsuarioEntity> gestoresAtivosComBloqueio();

    /**
     * Trava, numa única consulta e em ordem de id, o usuário alvo e todos os gestores ativos. Assim duas
     * alterações simultâneas da mesma conta não se sobrescrevem e a ordem fixa das travas evita deadlock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UsuarioEntity u where u.id = :id or (u.perfil = 'GESTOR' and u.ativo = true) order by u.id")
    List<UsuarioEntity> alvoEGestoresAtivosComBloqueio(@Param("id") long id);
}
