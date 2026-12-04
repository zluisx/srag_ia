package br.edu.srag.repository;

import br.edu.srag.entidade.CasoEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA para os casos. Toda consulta filtra pelo dono, para um operador nunca ver caso alheio. */
public interface CasoJpaRepository extends JpaRepository<CasoEntity, Long> {
    @Query("select c from CasoEntity c where c.id = :id and c.usuario.id = :usuario and c.excluido = false")
    Optional<CasoEntity> ativoDoUsuario(@Param("id") long id, @Param("usuario") long usuario);

    /** Mesmo caso, com bloqueio de escrita: a predição lê e grava a ficha sem edição concorrente no meio. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CasoEntity c where c.id = :id and c.usuario.id = :usuario and c.excluido = false")
    Optional<CasoEntity> ativoDoUsuarioComBloqueio(@Param("id") long id, @Param("usuario") long usuario);

    @Query("select count(c) > 0 from CasoEntity c where c.id = :id and c.usuario.id = :usuario and c.excluido = true")
    boolean arquivadoDoUsuario(@Param("id") long id, @Param("usuario") long usuario);
}
