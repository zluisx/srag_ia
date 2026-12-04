package br.edu.srag.repository;

import br.edu.srag.entidade.PredicaoEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA para as predições. O histórico filtrado e paginado fica em {@link CasoRepository}. */
public interface PredicaoJpaRepository extends JpaRepository<PredicaoEntity, Long> {
    @Query("select p from PredicaoEntity p join fetch p.usuario join fetch p.caso where p.id = :id and p.usuario.id = :usuario")
    Optional<PredicaoEntity> doUsuario(@Param("id") long id, @Param("usuario") long usuario);
}
