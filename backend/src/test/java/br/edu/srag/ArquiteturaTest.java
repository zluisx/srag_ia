package br.edu.srag;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Garante as camadas: Controller só fala com Service, Service com Repository, e Repository não sobe de camada. */
class ArquiteturaTest {
    private static final Path RAIZ = Path.of("src/main/java/br/edu/srag");

    private static String codigo(String pacote) throws IOException {
        var sb = new StringBuilder();
        try (Stream<Path> arquivos = Files.list(RAIZ.resolve(pacote))) {
            for (var p : arquivos.filter(a -> a.toString().endsWith(".java")).toList()) sb.append(Files.readString(p));
        }
        return sb.toString();
    }

    @Test
    void controllerNaoUsaRepositoryNemJdbc() throws IOException {
        var c = codigo("controller");
        assertFalse(c.contains("br.edu.srag.repository"), "controller não deve importar repository");
        assertFalse(c.contains("JdbcClient"), "controller não deve acessar o banco");
        assertFalse(c.contains("BCryptPasswordEncoder"), "senha é assunto do service");
    }

    @Test
    void repositoryNaoDependeDeControllerNemService() throws IOException {
        var r = codigo("repository");
        assertFalse(r.contains("br.edu.srag.controller"), "repository não deve conhecer controller");
        assertFalse(r.contains("br.edu.srag.service"), "repository não deve conhecer service");
    }

    @Test
    void soORepositoryFalaComOBanco() throws IOException {
        for (var camada : new String[]{"controller", "service"}) {
            var c = codigo(camada);
            assertFalse(c.contains("JdbcClient"), camada + " não deve usar JDBC");
            assertFalse(c.contains("EntityManager"), camada + " não deve usar EntityManager");
        }
    }

    @Test
    void entidadesJpaEstaoNoPacoteEntidade() throws IOException {
        try (Stream<Path> a = Files.list(RAIZ.resolve("entidade"))) {
            var arquivos = a.toList();
            assertEquals(5, arquivos.size(), "uma entidade por tabela");
            arquivos.forEach(p -> assertTrue(read(p).contains("@Entity"), p + " sem @Entity"));
        }
    }

    @Test
    void modeloSoDependeDeUtilEExcecao() throws IOException {
        var m = codigo("modelo");
        for (var camada : new String[]{"controller", "service", "repository", "config"})
            assertFalse(m.contains("br.edu.srag." + camada), "modelo não deve conhecer " + camada);
    }

    @Test
    void serviceNaoDependeDeController() throws IOException {
        assertFalse(codigo("service").contains("br.edu.srag.controller"));
    }

    @Test
    void controllersSaoRestControllersEServicesRepositoriosTemEstereotipo() throws IOException {
        try (Stream<Path> a = Files.list(RAIZ.resolve("controller"))) {
            a.forEach(p -> assertTrue(read(p).contains("@RestController"), p + " sem @RestController"));
        }
        try (Stream<Path> a = Files.list(RAIZ.resolve("repository"))) {
            a.forEach(p -> assertTrue(read(p).contains("@Repository") || read(p).contains("extends JpaRepository<"), p + " não é repositório"));
        }
        try (Stream<Path> a = Files.list(RAIZ.resolve("service"))) {
            a.forEach(p -> assertTrue(read(p).contains("@Service"), p + " sem @Service"));
        }
    }

    private static String read(Path p) {
        try { return Files.readString(p); } catch (IOException e) { throw new IllegalStateException(e); }
    }
}
