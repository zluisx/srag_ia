package br.edu.srag.repository;

import br.edu.srag.entidade.RefreshTokenEntity;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Spring Data JPA para os refresh tokens (guardados só pelo hash). */
public interface RefreshTokenJpaRepository extends JpaRepository<RefreshTokenEntity, Long> {
    /** Busca com bloqueio de escrita, para que dois usos simultâneos do mesmo token não passem juntos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshTokenEntity t join fetch t.usuario where t.hash = :hash")
    Optional<RefreshTokenEntity> buscarComBloqueio(@Param("hash") String hash);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenEntity t set t.revogadoEm = :agora where t.usuario.id = :usuario and t.revogadoEm is null")
    int revogarAtivosDoUsuario(@Param("usuario") long usuario, @Param("agora") OffsetDateTime agora);

    @Transactional
    @Modifying
    @Query("delete from RefreshTokenEntity t where t.expiraEm < :limite")
    int apagarVencidosAntesDe(@Param("limite") OffsetDateTime limite);
}
